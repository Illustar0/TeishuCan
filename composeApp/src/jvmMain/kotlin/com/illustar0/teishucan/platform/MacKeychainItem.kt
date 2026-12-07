package com.illustar0.teishucan.platform

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle

private const val ErrSecSuccess = 0
private const val ErrSecItemNotFound = -25300
private const val CFStringEncodingUtf8 = 0x08000100

/** Security 框架返回的错误码（`OSStatus`），含义见 `SecBase.h`。 */
class KeychainException(val status: Int) : Exception("Keychain operation failed with OSStatus $status")

/**
 * 登录钥匙串里由 [service] 和 [account] 确定的一条通用密码，内容是任意字节。只能在 macOS 上使用。
 *
 * 通过 FFM 直接调用 Security 框架，不经过 JNA；以后改用 GraalVM native-image 打包时，只需登记用到的函数签名。
 * 条目放在文件式的登录钥匙串里，不随 iCloud 同步。没有放进数据保护钥匙串，因为它要求钥匙串访问组权限，
 * ad-hoc 签名的应用申请不到。系统只让创建条目的应用静默读取：应用签名变了（ad-hoc 签名每次构建都会变），
 * 读取时 macOS 会先弹窗请用户允许。
 */
internal class MacKeychainItem(private val service: String, private val account: String) {
    /** 条目不存在时返回 null。其他失败（例如用户在弹窗里拒绝）抛出 [KeychainException]，条目原样保留。 */
    fun read(): ByteArray? = Arena.ofConfined().use { arena ->
        val result = arena.allocate(ADDRESS)
        val status = withItemQuery(
            Frameworks.kSecReturnData to Frameworks.kCFBooleanTrue,
            Frameworks.kSecMatchLimit to Frameworks.kSecMatchLimitOne,
        ) { query -> Frameworks.secItemCopyMatching(query, result) }
        when (status) {
            ErrSecSuccess -> {
                val data = result.get(ADDRESS, 0)
                try {
                    Frameworks.dataBytes(data)
                } finally {
                    Frameworks.release(data)
                }
            }
            ErrSecItemNotFound -> null
            else -> throw KeychainException(status)
        }
    }

    /** 有条目就更新内容，没有就新建。 */
    fun write(value: ByteArray) {
        val data = Frameworks.createData(value)
        try {
            val updateStatus = withItemQuery { query ->
                withDictionary(Frameworks.kSecValueData to data) { changes -> Frameworks.secItemUpdate(query, changes) }
            }
            when (updateStatus) {
                ErrSecSuccess -> Unit
                ErrSecItemNotFound -> {
                    val addStatus = withItemQuery(Frameworks.kSecValueData to data) { Frameworks.secItemAdd(it) }
                    if (addStatus != ErrSecSuccess) throw KeychainException(addStatus)
                }
                else -> throw KeychainException(updateStatus)
            }
        } finally {
            Frameworks.release(data)
        }
    }

    /** 条目本来就不存在也算成功。 */
    fun delete() {
        val status = withItemQuery { Frameworks.secItemDelete(it) }
        if (status != ErrSecSuccess && status != ErrSecItemNotFound) throw KeychainException(status)
    }

    private inline fun <T> withItemQuery(
        vararg extra: Pair<MemorySegment, MemorySegment>,
        block: (MemorySegment) -> T,
    ): T {
        val serviceString = Frameworks.createString(service)
        val accountString = Frameworks.createString(account)
        try {
            return withDictionary(
                Frameworks.kSecClass to Frameworks.kSecClassGenericPassword,
                Frameworks.kSecAttrService to serviceString,
                Frameworks.kSecAttrAccount to accountString,
                *extra,
                block = block,
            )
        } finally {
            Frameworks.release(serviceString)
            Frameworks.release(accountString)
        }
    }
}

/** 把 [entries] 组装成 `CFDictionary` 交给 [block]，用完即释放。字典自己持有放进去的键和值。 */
private inline fun <T> withDictionary(
    vararg entries: Pair<MemorySegment, MemorySegment>,
    block: (MemorySegment) -> T,
): T {
    val dictionary = Frameworks.createDictionary()
    try {
        for ((key, value) in entries) Frameworks.addValue(dictionary, key, value)
        return block(dictionary)
    } finally {
        Frameworks.release(dictionary)
    }
}

/** 用到的 CoreFoundation 和 Security 函数与常量。第一次访问时才加载框架，其他系统上不会碰到。 */
private object Frameworks {
    private val linker = Linker.nativeLinker()

    // 系统框架在 dyld 共享缓存里，磁盘上没有对应文件，只能按名字交给 dlopen 加载。
    private val coreFoundation =
        SymbolLookup.libraryLookup("/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation", Arena.global())
    private val security =
        SymbolLookup.libraryLookup("/System/Library/Frameworks/Security.framework/Security", Arena.global())

    private val cfDictionaryCreateMutable = coreFoundation.function(
        "CFDictionaryCreateMutable",
        FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS),
    )
    private val cfDictionaryAddValue =
        coreFoundation.function("CFDictionaryAddValue", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS))
    private val cfStringCreateWithCString = coreFoundation.function(
        "CFStringCreateWithCString",
        FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, JAVA_INT),
    )
    private val cfDataCreate =
        coreFoundation.function("CFDataCreate", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, JAVA_LONG))
    private val cfDataGetLength = coreFoundation.function("CFDataGetLength", FunctionDescriptor.of(JAVA_LONG, ADDRESS))
    private val cfDataGetBytePtr = coreFoundation.function("CFDataGetBytePtr", FunctionDescriptor.of(ADDRESS, ADDRESS))
    private val cfRelease = coreFoundation.function("CFRelease", FunctionDescriptor.ofVoid(ADDRESS))
    private val secItemAdd = security.function("SecItemAdd", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS))
    private val secItemCopyMatching =
        security.function("SecItemCopyMatching", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS))
    private val secItemUpdate = security.function("SecItemUpdate", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS))
    private val secItemDelete = security.function("SecItemDelete", FunctionDescriptor.of(JAVA_INT, ADDRESS))

    // 这两个回调表是结构体本身，传它们的地址；下面的 CF 常量则是指针变量，要读出里面的值。
    private val typeDictionaryKeyCallBacks = coreFoundation.symbol("kCFTypeDictionaryKeyCallBacks")
    private val typeDictionaryValueCallBacks = coreFoundation.symbol("kCFTypeDictionaryValueCallBacks")

    val kCFBooleanTrue = coreFoundation.constant("kCFBooleanTrue")
    val kSecClass = security.constant("kSecClass")
    val kSecClassGenericPassword = security.constant("kSecClassGenericPassword")
    val kSecAttrService = security.constant("kSecAttrService")
    val kSecAttrAccount = security.constant("kSecAttrAccount")
    val kSecValueData = security.constant("kSecValueData")
    val kSecReturnData = security.constant("kSecReturnData")
    val kSecMatchLimit = security.constant("kSecMatchLimit")
    val kSecMatchLimitOne = security.constant("kSecMatchLimitOne")

    fun createDictionary(): MemorySegment = cfDictionaryCreateMutable.invoke(
        MemorySegment.NULL,
        0L,
        typeDictionaryKeyCallBacks,
        typeDictionaryValueCallBacks,
    ) as MemorySegment

    fun addValue(dictionary: MemorySegment, key: MemorySegment, value: MemorySegment) {
        cfDictionaryAddValue.invoke(dictionary, key, value)
    }

    fun createString(value: String): MemorySegment = Arena.ofConfined().use { arena ->
        cfStringCreateWithCString.invoke(MemorySegment.NULL, arena.allocateFrom(value), CFStringEncodingUtf8)
            as MemorySegment
    }

    fun createData(bytes: ByteArray): MemorySegment = Arena.ofConfined().use { arena ->
        cfDataCreate.invoke(MemorySegment.NULL, arena.allocateFrom(JAVA_BYTE, *bytes), bytes.size.toLong())
            as MemorySegment
    }

    fun dataBytes(data: MemorySegment): ByteArray {
        val length = cfDataGetLength.invoke(data) as Long
        val bytes = cfDataGetBytePtr.invoke(data) as MemorySegment
        return bytes.reinterpret(length).toArray(JAVA_BYTE)
    }

    fun release(reference: MemorySegment) {
        cfRelease.invoke(reference)
    }

    fun secItemAdd(attributes: MemorySegment): Int = secItemAdd.invoke(attributes, MemorySegment.NULL) as Int

    fun secItemCopyMatching(query: MemorySegment, result: MemorySegment): Int =
        secItemCopyMatching.invoke(query, result) as Int

    fun secItemUpdate(query: MemorySegment, changes: MemorySegment): Int =
        secItemUpdate.invoke(query, changes) as Int

    fun secItemDelete(query: MemorySegment): Int = secItemDelete.invoke(query) as Int

    private fun SymbolLookup.symbol(name: String): MemorySegment =
        find(name).orElseThrow { UnsatisfiedLinkError("Missing symbol $name") }

    private fun SymbolLookup.function(name: String, descriptor: FunctionDescriptor): MethodHandle =
        linker.downcallHandle(symbol(name), descriptor)

    private fun SymbolLookup.constant(name: String): MemorySegment =
        symbol(name).reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0)
}
