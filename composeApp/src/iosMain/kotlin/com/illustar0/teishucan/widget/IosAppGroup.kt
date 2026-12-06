package com.illustar0.teishucan.widget

import com.illustar0.teishucan.platform.toNSData
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSPropertyListImmutable
import platform.Foundation.NSPropertyListSerialization
import platform.Foundation.NSURL
import platform.posix.O_RDONLY
import platform.posix.close
import platform.posix.open
import platform.posix.pread

/** 官方与巨魔构建使用的默认 App Group 标识，须与两侧 entitlements 保持一致。 */
internal const val DefaultWidgetAppGroupId = "group.com.illustar0.teishucan"

/** AltStore 与 SideStore 重签时写入 `Info.plist` 的 App Group 列表键名。 */
private const val AltStoreAppGroupsInfoKey = "ALTAppGroups"

/** iOS 代码签名 entitlements 中声明 App Group 列表的键名。 */
private const val AppGroupsEntitlementKey = "com.apple.security.application-groups"

/** 多个组名并存时优先匹配包含应用标识的那一个，避免误选证书附带的其他组。 */
private const val PreferredGroupMarker = "com.illustar0.teishucan"

private const val MachHeader64Magic = 0xFEEDFACFu
private const val MachHeader64Size = 32
private const val MachHeaderCmdCountOffset = 16
private const val MachHeaderCmdSizeOffset = 20

private const val FatHeaderMagic = 0xCAFEBABEu
private const val FatHeaderMagic64 = 0xCAFEBABFu
private const val FatHeaderSize = 8
private const val FatArchEntrySize = 20
private const val FatArch64EntrySize = 32
private const val FatArchOffsetField = 8
private const val MaxFatArchCount = 16u
private const val CpuTypeArm64 = 0x0100000Cu

private const val LoadCommandHeaderSize = 8
private const val LoadCommandCodeSignature = 0x1Du
private const val CodeSignatureCmdMinSize = 16
private const val CodeSignatureDataOffField = 8
private const val CodeSignatureDataSizeField = 12
private const val MaxLoadCommandsBytes = 262_144u

private const val SuperBlobMagic = 0xFADE0CC0u
private const val SuperBlobHeaderSize = 12
private const val BlobIndexEntrySize = 8
private const val MaxSuperBlobEntries = 64u
private const val EntitlementsSlotType = 5u
private const val EntitlementsBlobMagic = 0xFADE7171u
private const val GenericBlobHeaderSize = 8
private const val MaxEntitlementsBytes = 262_144u

private const val ByteOffset1 = 1
private const val ByteOffset2 = 2
private const val ByteOffset3 = 3
private const val UInt32ByteSize = 4
private const val UInt64ByteSize = 8
private const val ByteMask = 0xFFu
private const val Shift8 = 8
private const val Shift16 = 16
private const val Shift24 = 24
private const val Shift32 = 32

internal data class ResolvedAppGroup<T : Any>(
    val groupId: String,
    val containerUrl: T,
)

/**
 * 解析当前进程可访问的 App Group 共享容器：
 * 1. 直接尝试默认的 [DefaultWidgetAppGroupId]（覆盖官方构建与巨魔安装，零额外解析）；
 * 2. 读取 AltStore / SideStore 重签注入的 `Info.plist` `ALTAppGroups`；
 * 3. 按 Mach-O 结构偏移读取自身可执行文件 `LC_CODE_SIGNATURE` 内的 entitlements（覆盖 Feather、轻松签等证书重签）。
 */
internal fun resolveSystemAppGroupContainer(
    bundle: NSBundle = NSBundle.mainBundle,
    fileManager: NSFileManager = NSFileManager.defaultManager,
): ResolvedAppGroup<NSURL>? = resolveAppGroupContainer(
    openContainer = fileManager::containerURLForSecurityApplicationGroupIdentifier,
    altAppGroups = { readInfoPlistAppGroups(bundle) },
    machOAppGroups = { bundle.executablePath?.let(::readExecutableAppGroups).orEmpty() },
)

internal fun <T : Any> resolveAppGroupContainer(
    openContainer: (String) -> T?,
    altAppGroups: () -> List<String>,
    machOAppGroups: () -> List<String>,
): ResolvedAppGroup<T>? = sequence {
    yield(DefaultWidgetAppGroupId)
    yieldAll(prioritizeAppGroupIds(altAppGroups()))
    yieldAll(prioritizeAppGroupIds(machOAppGroups()))
}
    .distinct()
    .firstNotNullOfOrNull { groupId ->
        openContainer(groupId)?.let { url -> ResolvedAppGroup(groupId, url) }
    }

/** 去重并过滤空白组名，包含 [PreferredGroupMarker] 的组名排在前面。 */
internal fun prioritizeAppGroupIds(rawIds: List<String>): List<String> {
    val unique = rawIds.map(String::trim).filter(String::isNotEmpty).distinct()
    val (preferred, others) = unique.partition { it.contains(PreferredGroupMarker) }
    return preferred + others
}

/** 按偏移读取 Mach-O 可执行文件的 `LC_CODE_SIGNATURE` 段，提取内嵌 plist 里的 App Group 列表。 */
internal fun extractMachOAppGroups(readSlice: (offset: Long, size: Int) -> ByteArray?): List<String> {
    val plistBytes = resolveMachOSliceOffset(readSlice)
        ?.let { sliceOffset -> findCodeSignatureRange(sliceOffset, readSlice) }
        ?.let { signatureRange -> extractEntitlementsPayload(signatureRange, readSlice) }
        ?: return emptyList()
    return decodeEntitlementAppGroups(plistBytes)
}

internal fun decodeEntitlementAppGroups(plistBytes: ByteArray): List<String> {
    if (plistBytes.isEmpty()) return emptyList()
    val plist = memScoped {
        val errorPtr = alloc<ObjCObjectVar<NSError?>>()
        NSPropertyListSerialization.propertyListWithData(
            data = plistBytes.toNSData(),
            options = NSPropertyListImmutable,
            format = null,
            error = errorPtr.ptr,
        )
    } as? Map<*, *>
    val groups = plist?.get(AppGroupsEntitlementKey) as? List<*>
    return groups?.filterIsInstance<String>().orEmpty()
}

private fun readInfoPlistAppGroups(bundle: NSBundle): List<String> {
    val values = bundle.objectForInfoDictionaryKey(AltStoreAppGroupsInfoKey) as? List<*>
    return values?.filterIsInstance<String>().orEmpty()
}

private fun readExecutableAppGroups(path: String): List<String> {
    val fd = open(path, O_RDONLY)
    if (fd < 0) return emptyList()
    return try {
        extractMachOAppGroups { offset, size -> readFileBytes(fd, offset, size) }
    } finally {
        close(fd)
    }
}

private fun readFileBytes(fd: Int, offset: Long, size: Int): ByteArray? {
    if (offset < 0L || size < 0) return null
    if (size == 0) return ByteArray(0)
    val buffer = ByteArray(size)
    val bytesRead = buffer.usePinned { pinned ->
        pread(fd, pinned.addressOf(0), size.convert(), offset)
    }
    return if (bytesRead == size.toLong()) buffer else null
}

private data class CodeSignatureRange(val offset: Long, val size: UInt)

private fun resolveMachOSliceOffset(readSlice: (offset: Long, size: Int) -> ByteArray?): Long? {
    val prefix = readSlice(0L, FatHeaderSize) ?: return null
    return if (prefix.uInt32LE(0) == MachHeader64Magic) {
        0L
    } else {
        findFatSliceOffset(prefix, readSlice)
    }
}

private fun findFatSliceOffset(
    prefix: ByteArray,
    readSlice: (offset: Long, size: Int) -> ByteArray?,
): Long? {
    val fatMagic = prefix.uInt32BE(0)
    val archCount = prefix.uInt32BE(UInt32ByteSize)
    val isFatHeader = (fatMagic == FatHeaderMagic || fatMagic == FatHeaderMagic64) &&
        archCount in 1u..MaxFatArchCount
    if (!isFatHeader) return null

    val is64 = fatMagic == FatHeaderMagic64
    val entrySize = if (is64) FatArch64EntrySize else FatArchEntrySize
    val table = readSlice(FatHeaderSize.toLong(), archCount.toInt() * entrySize) ?: return null
    return selectFatArchOffset(table, archCount.toInt(), entrySize, is64)
}

private fun selectFatArchOffset(table: ByteArray, archCount: Int, entrySize: Int, is64: Boolean): Long? {
    val slices = (0 until archCount).mapNotNull { index ->
        val base = index * entrySize
        val cpuType = table.uInt32BE(base)
        val sliceOffset = if (is64) {
            table.uInt64BE(base + FatArchOffsetField).toLong()
        } else {
            table.uInt32BE(base + FatArchOffsetField).toLong()
        }
        sliceOffset.takeIf { it >= 0L }?.let { cpuType to it }
    }
    return slices.firstOrNull { (cpuType, _) -> cpuType == CpuTypeArm64 }?.second
        ?: slices.firstOrNull()?.second
}

private fun findCodeSignatureRange(
    sliceOffset: Long,
    readSlice: (offset: Long, size: Int) -> ByteArray?,
): CodeSignatureRange? {
    val header = readSlice(sliceOffset, MachHeader64Size)
    val cmdCount = header?.uInt32LE(MachHeaderCmdCountOffset) ?: 0u
    val cmdsByteSize = header?.uInt32LE(MachHeaderCmdSizeOffset) ?: 0u
    val isValidHeader = header != null &&
        header.uInt32LE(0) == MachHeader64Magic &&
        cmdCount > 0u &&
        cmdsByteSize in LoadCommandHeaderSize.toUInt()..MaxLoadCommandsBytes
    if (!isValidHeader) return null

    val cmds = readSlice(sliceOffset + MachHeader64Size, cmdsByteSize.toInt()) ?: return null
    return scanCodeSignatureCommand(cmds, cmdCount.toInt(), sliceOffset)
}

private fun scanCodeSignatureCommand(cmds: ByteArray, cmdCount: Int, sliceOffset: Long): CodeSignatureRange? {
    var cursor = 0
    var remaining = cmdCount
    while (remaining > 0 && cursor <= cmds.size - LoadCommandHeaderSize) {
        val cmd = cmds.uInt32LE(cursor)
        val rawCmdSize = cmds.uInt32LE(cursor + UInt32ByteSize)
        val isSizeValid = rawCmdSize >= LoadCommandHeaderSize.toUInt() &&
            rawCmdSize <= (cmds.size - cursor).toUInt()
        if (!isSizeValid || cmd == LoadCommandCodeSignature) {
            return if (isSizeValid && rawCmdSize >= CodeSignatureCmdMinSize.toUInt()) {
                val dataOff = cmds.uInt32LE(cursor + CodeSignatureDataOffField).toLong()
                val dataSize = cmds.uInt32LE(cursor + CodeSignatureDataSizeField)
                CodeSignatureRange(offset = sliceOffset + dataOff, size = dataSize)
            } else {
                null
            }
        }
        cursor += rawCmdSize.toInt()
        remaining--
    }
    return null
}

private fun extractEntitlementsPayload(
    signature: CodeSignatureRange,
    readSlice: (offset: Long, size: Int) -> ByteArray?,
): ByteArray? {
    val (relOffset, totalLength) = findEntitlementsSlotOffset(signature, readSlice) ?: return null
    return readEntitlementsBlob(signature.offset, relOffset, totalLength, readSlice)
}

private fun findEntitlementsSlotOffset(
    signature: CodeSignatureRange,
    readSlice: (offset: Long, size: Int) -> ByteArray?,
): Pair<ULong, ULong>? {
    val superHeader = if (signature.size >= SuperBlobHeaderSize.toUInt()) {
        readSlice(signature.offset, SuperBlobHeaderSize)
    } else {
        null
    }
    val totalLength = superHeader?.uInt32BE(UInt32ByteSize)?.toULong() ?: 0uL
    val blobCount = superHeader?.uInt32BE(UInt64ByteSize) ?: 0u
    val indexTableSize = blobCount.toInt() * BlobIndexEntrySize
    val minBlobOffset = SuperBlobHeaderSize.toULong() + indexTableSize.toULong()
    val isValidSuperBlob = superHeader != null &&
        superHeader.uInt32BE(0) == SuperBlobMagic &&
        totalLength in SuperBlobHeaderSize.toULong()..signature.size.toULong() &&
        blobCount in 1u..MaxSuperBlobEntries &&
        minBlobOffset <= totalLength
    if (!isValidSuperBlob) return null

    val indexTable = readSlice(signature.offset + SuperBlobHeaderSize, indexTableSize) ?: return null
    return scanEntitlementsSlot(indexTable, blobCount.toInt(), minBlobOffset, totalLength)
}

private fun scanEntitlementsSlot(
    indexTable: ByteArray,
    blobCount: Int,
    minBlobOffset: ULong,
    totalLength: ULong,
): Pair<ULong, ULong>? {
    var slotOffset: ULong? = null
    for (index in 0 until blobCount) {
        val pos = index * BlobIndexEntrySize
        if (indexTable.uInt32BE(pos) == EntitlementsSlotType) {
            val candidate = indexTable.uInt32BE(pos + UInt32ByteSize).toULong()
            if (candidate >= minBlobOffset && candidate + GenericBlobHeaderSize.toULong() <= totalLength) {
                slotOffset = candidate
            }
            break
        }
    }
    return slotOffset?.let { it to totalLength }
}

private fun readEntitlementsBlob(
    signatureOffset: Long,
    relOffset: ULong,
    totalLength: ULong,
    readSlice: (offset: Long, size: Int) -> ByteArray?,
): ByteArray? {
    val blobHeaderOffset = signatureOffset + relOffset.toLong()
    val blobHeader = readSlice(blobHeaderOffset, GenericBlobHeaderSize)
    val blobLength = blobHeader?.uInt32BE(UInt32ByteSize)?.toULong() ?: 0uL
    val isValidBlob = blobHeader != null &&
        blobHeader.uInt32BE(0) == EntitlementsBlobMagic &&
        blobLength in (GenericBlobHeaderSize.toULong() + 1uL)..MaxEntitlementsBytes.toULong() &&
        relOffset + blobLength <= totalLength
    if (!isValidBlob) return null

    val payloadSize = (blobLength - GenericBlobHeaderSize.toULong()).toInt()
    return readSlice(blobHeaderOffset + GenericBlobHeaderSize, payloadSize)
}

private fun ByteArray.uInt32LE(offset: Int): UInt =
    (this[offset].toUInt() and ByteMask) or
        ((this[offset + ByteOffset1].toUInt() and ByteMask) shl Shift8) or
        ((this[offset + ByteOffset2].toUInt() and ByteMask) shl Shift16) or
        ((this[offset + ByteOffset3].toUInt() and ByteMask) shl Shift24)

private fun ByteArray.uInt32BE(offset: Int): UInt =
    ((this[offset].toUInt() and ByteMask) shl Shift24) or
        ((this[offset + ByteOffset1].toUInt() and ByteMask) shl Shift16) or
        ((this[offset + ByteOffset2].toUInt() and ByteMask) shl Shift8) or
        (this[offset + ByteOffset3].toUInt() and ByteMask)

private fun ByteArray.uInt64BE(offset: Int): ULong =
    (uInt32BE(offset).toULong() shl Shift32) or uInt32BE(offset + UInt32ByteSize).toULong()
