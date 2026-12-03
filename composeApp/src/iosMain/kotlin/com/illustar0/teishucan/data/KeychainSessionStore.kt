package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.platform.toByteArray
import com.illustar0.teishucan.platform.toNSData
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.cinterop.CValuesRef
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSUserDefaults
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.darwin.OSStatus

private val log = Logger.withTag("TeishuCan.Session")

private const val KeychainService = "com.illustar0.teishucan.session"
private const val KeychainAccount = "zzu_session"

/** 标记本次安装已清理过钥匙串：钥匙串条目在卸载后仍会保留，不能让重装后的应用静默恢复旧登录。 */
private const val InstallMarkerKey = "teishucan.session.keychainInitialized"

class KeychainException(val status: OSStatus) : Exception("Keychain operation failed with OSStatus $status")

/**
 * iOS 端的 [SessionStore] 实现：会话以 JSON 存进钥匙串的通用密码条目。
 *
 * 可访问性为「首次解锁后、仅限本设备」：后台刷新也能静默读取，条目不随 iCloud 钥匙串或备份迁移到别的设备。
 * 与 Android 卸载即清空数据一致，重装后首次读取会先删掉上一次安装留下的条目。
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class KeychainSessionStore(@IoDispatcher private val ioDispatcher: CoroutineDispatcher) : SessionStore {
    override suspend fun read(): StoredSession? = withContext(ioDispatcher) {
        discardPreviousInstallItem()
        val data = copyItemData() ?: return@withContext null
        try {
            StoreJson.decodeFromString(StoredSession.serializer(), data.toByteArray().decodeToString())
        } catch (cause: SerializationException) {
            log.w(cause) { "Discarded unreadable stored session: $cause" }
            deleteItem()
            null
        } catch (cause: IllegalArgumentException) {
            log.w(cause) { "Discarded unreadable stored session: $cause" }
            deleteItem()
            null
        }
    }

    override suspend fun write(session: StoredSession) = withContext(ioDispatcher) {
        val data = StoreJson.encodeToString(StoredSession.serializer(), session).encodeToByteArray().toNSData()
        val updateStatus = withQuery(itemQuery()) { query ->
            withQuery(listOf(kSecValueData to data)) { changes -> SecItemUpdate(query, changes) }
        }
        when (updateStatus) {
            errSecSuccess -> Unit
            errSecItemNotFound -> {
                val addStatus = withQuery(
                    itemQuery(
                        kSecValueData to data,
                        kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
                    ),
                ) { SecItemAdd(it, null) }
                if (addStatus != errSecSuccess) throw KeychainException(addStatus)
            }
            else -> throw KeychainException(updateStatus)
        }
    }

    override suspend fun clear() = withContext(ioDispatcher) { deleteItem() }

    private fun discardPreviousInstallItem() {
        val defaults = NSUserDefaults.standardUserDefaults
        if (defaults.boolForKey(InstallMarkerKey)) return
        deleteItem()
        defaults.setBool(true, InstallMarkerKey)
    }

    private fun copyItemData(): NSData? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val query = itemQuery(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne)
        val status = withQuery(query) { SecItemCopyMatching(it, result.ptr) }
        when (status) {
            errSecSuccess -> CFBridgingRelease(result.value) as? NSData
            errSecItemNotFound -> null
            // 例如设备重启后尚未解锁时会拒绝读取，这不是损坏，保留条目留待下次。
            else -> throw KeychainException(status)
        }
    }

    private fun deleteItem() {
        val status = withQuery(itemQuery()) { SecItemDelete(it) }
        if (status != errSecSuccess && status != errSecItemNotFound) throw KeychainException(status)
    }
}

/** 定位本应用会话条目的查询，再附加 [extra] 中的属性。 */
private fun itemQuery(vararg extra: Pair<CFStringRef?, Any?>): List<Pair<CFStringRef?, Any?>> = listOf(
    kSecClass to kSecClassGenericPassword,
    kSecAttrService to KeychainService,
    kSecAttrAccount to KeychainAccount,
) + extra

/**
 * 把 [items] 组装成 Security 框架要的 `CFDictionary` 交给 [block]，用完即释放。
 *
 * 值可以是 CoreFoundation 常量，也可以是 Kotlin / Foundation 对象；后者桥接成 CF 对象后由字典持有。
 */
private inline fun <T> withQuery(items: List<Pair<CFStringRef?, Any?>>, block: (CFDictionaryRef?) -> T): T {
    val dictionary = CFDictionaryCreateMutable(
        null,
        items.size.convert(),
        kCFTypeDictionaryKeyCallBacks.ptr,
        kCFTypeDictionaryValueCallBacks.ptr,
    )
    try {
        for ((key, value) in items) {
            if (value is CValuesRef<*>) {
                CFDictionaryAddValue(dictionary, key, value as CFTypeRef?)
            } else {
                val bridged = CFBridgingRetain(value)
                CFDictionaryAddValue(dictionary, key, bridged)
                CFRelease(bridged)
            }
        }
        return block(dictionary)
    } finally {
        CFRelease(dictionary)
    }
}
