package com.illustar0.teishucan.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class IosAppGroupTest {
    @Test
    fun defaultGroupAvailable_returnsImmediatelyWithoutReadingFallbacks() {
        val resolved = resolveAppGroupContainer(
            openContainer = { id -> if (id == DefaultWidgetAppGroupId) "/containers/$id" else null },
            altAppGroups = { error("ALTAppGroups should not be queried when default succeeds") },
            machOAppGroups = { error("Mach-O should not be parsed when default succeeds") },
        )

        assertEquals(
            ResolvedAppGroup(DefaultWidgetAppGroupId, "/containers/$DefaultWidgetAppGroupId"),
            resolved,
        )
    }

    @Test
    fun altStoreGroups_prefersMatchingAppGroupAndSkipsMachO() {
        val teamGroup = "group.com.illustar0.teishucan.TEAM123456"
        val resolved = resolveAppGroupContainer(
            openContainer = { id -> if (id == teamGroup) "/containers/$id" else null },
            altAppGroups = { listOf("group.com.other.shared", teamGroup) },
            machOAppGroups = { error("Mach-O should not be parsed when ALTAppGroups succeeds") },
        )

        assertEquals(ResolvedAppGroup(teamGroup, "/containers/$teamGroup"), resolved)
    }

    @Test
    fun machOFallback_usesCertificateGroupAndDeduplicatesTriedIds() {
        val tried = mutableListOf<String>()
        val certGroup = "group.com.certvendor.shared"
        val resolved = resolveAppGroupContainer(
            openContainer = { id ->
                tried += id
                if (id == certGroup) "/containers/$id" else null
            },
            altAppGroups = { listOf("  ", "group.unavailable.one") },
            machOAppGroups = { listOf("group.unavailable.one", DefaultWidgetAppGroupId, certGroup) },
        )

        assertEquals(ResolvedAppGroup(certGroup, "/containers/$certGroup"), resolved)
        assertEquals(
            listOf(DefaultWidgetAppGroupId, "group.unavailable.one", certGroup),
            tried,
        )
    }

    @Test
    fun extractMachOAppGroups_readsThinMachO64Entitlements() {
        val xml = entitlementsXml("group.com.illustar0.teishucan.ABC123", "group.backup")
        val binary = buildThinMachO64(cpuType = 0x0100000Cu, entitlementsPayload = xml.encodeToByteArray())

        assertEquals(
            listOf("group.com.illustar0.teishucan.ABC123", "group.backup"),
            extractMachOAppGroups(binary.asSliceReader()),
        )
    }

    @Test
    fun extractMachOAppGroups_selectsArm64SliceFromFatBinary() {
        val x86Slice = buildThinMachO64(
            cpuType = 0x01000007u,
            entitlementsPayload = entitlementsXml("group.wrong.x86").encodeToByteArray(),
        )
        val arm64Slice = buildThinMachO64(
            cpuType = 0x0100000Cu,
            entitlementsPayload = entitlementsXml("group.arm64.target").encodeToByteArray(),
        )
        val fatBinary = buildFatBinary(
            slices = listOf(0x01000007u to x86Slice, 0x0100000Cu to arm64Slice),
        )

        assertEquals(
            listOf("group.arm64.target"),
            extractMachOAppGroups(fatBinary.asSliceReader()),
        )
    }

    @Test
    fun extractMachOAppGroups_ignoresUnreferencedMagicInDataAndHandlesInvalidInputs() {
        val fakeEntitlements = buildEntitlementsBlob(entitlementsXml("group.fake").encodeToByteArray())
        val unsignedWithDecoyBytes = buildUnsignedMachO64WithTrailingBytes(fakeEntitlements)

        assertEquals(emptyList(), extractMachOAppGroups(unsignedWithDecoyBytes.asSliceReader()))
        assertEquals(emptyList(), extractMachOAppGroups(byteArrayOf(1, 2, 3).asSliceReader()))
        assertNull(
            resolveAppGroupContainer(
                openContainer = { null },
                altAppGroups = { emptyList() },
                machOAppGroups = { emptyList() },
            ),
        )
        assertFailsWith<IllegalStateException> {
            // 确认默认组失败时会真正调用下游回退源。
            resolveAppGroupContainer<String>(
                openContainer = { null },
                altAppGroups = { error("reached") },
                machOAppGroups = { emptyList() },
            )
        }
    }
}

private fun entitlementsXml(vararg groups: String): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
    append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" ")
    append("\"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">")
    append("<plist version=\"1.0\"><dict>")
    append("<key>com.apple.security.application-groups</key><array>")
    for (group in groups) {
        append("<string>").append(group).append("</string>")
    }
    append("</array></dict></plist>")
}

private fun ByteArray.asSliceReader(): (Long, Int) -> ByteArray? = { offset, size ->
    if (offset < 0L || size < 0 || offset + size > this.size) {
        null
    } else {
        copyOfRange(offset.toInt(), offset.toInt() + size)
    }
}

private fun buildEntitlementsBlob(payload: ByteArray): ByteArray = ByteWriter().apply {
    writeUInt32BE(0xFADE7171u)
    writeUInt32BE((8 + payload.size).toUInt())
    writeBytes(payload)
}.toByteArray()

private fun buildThinMachO64(cpuType: UInt, entitlementsPayload: ByteArray): ByteArray {
    val dummyCmdSize = 24
    val codeSigCmdSize = 16
    val totalCmdsSize = dummyCmdSize + codeSigCmdSize
    val sigOffset = 32 + totalCmdsSize + 16 // 留出一段正文空隙模拟代码段

    val entBlob = buildEntitlementsBlob(entitlementsPayload)
    val superBlobSize = 12 + 16 + 8 + entBlob.size
    val superBlob = ByteWriter().apply {
        writeUInt32BE(0xFADE0CC0u)
        writeUInt32BE(superBlobSize.toUInt())
        writeUInt32BE(2u)
        // Slot 0: 占位的 CodeDirectory
        writeUInt32BE(0u)
        writeUInt32BE(28u)
        // Slot 5: CSSLOT_ENTITLEMENTS
        writeUInt32BE(5u)
        writeUInt32BE(36u)
        // 8 字节占位 blob
        writeUInt32BE(0xFADE0C02u)
        writeUInt32BE(8u)
        writeBytes(entBlob)
    }.toByteArray()

    return ByteWriter().apply {
        // mach_header_64 (32 bytes, little-endian)
        writeUInt32LE(0xFEEDFACFu)
        writeUInt32LE(cpuType)
        writeUInt32LE(0u)
        writeUInt32LE(2u) // MH_EXECUTE
        writeUInt32LE(2u) // ncmds
        writeUInt32LE(totalCmdsSize.toUInt())
        writeUInt32LE(0u)
        writeUInt32LE(0u)
        // 第 1 条无关的 load command (LC_UUID = 0x1b, 24 bytes)
        writeUInt32LE(0x1Bu)
        writeUInt32LE(dummyCmdSize.toUInt())
        writeBytes(ByteArray(dummyCmdSize - 8))
        // 第 2 条 LC_CODE_SIGNATURE (0x1d, 16 bytes)
        writeUInt32LE(0x1Du)
        writeUInt32LE(codeSigCmdSize.toUInt())
        writeUInt32LE(sigOffset.toUInt())
        writeUInt32LE(superBlob.size.toUInt())
        // 正文填充
        writeBytes(ByteArray(16))
        writeBytes(superBlob)
    }.toByteArray()
}

private fun buildUnsignedMachO64WithTrailingBytes(trailing: ByteArray): ByteArray = ByteWriter().apply {
    writeUInt32LE(0xFEEDFACFu)
    writeUInt32LE(0x0100000Cu)
    writeUInt32LE(0u)
    writeUInt32LE(2u)
    writeUInt32LE(1u)
    writeUInt32LE(24u)
    writeUInt32LE(0u)
    writeUInt32LE(0u)
    writeUInt32LE(0x1Bu)
    writeUInt32LE(24u)
    writeBytes(ByteArray(16))
    writeBytes(trailing)
}.toByteArray()

private fun buildFatBinary(slices: List<Pair<UInt, ByteArray>>): ByteArray {
    val headerAndTableSize = 8 + slices.size * 20
    var nextOffset = ((headerAndTableSize + 63) / 64) * 64
    val offsets = slices.map { (_, bytes) ->
        val start = nextOffset
        nextOffset = ((start + bytes.size + 63) / 64) * 64
        start
    }
    return ByteWriter().apply {
        writeUInt32BE(0xCAFEBABEu)
        writeUInt32BE(slices.size.toUInt())
        slices.forEachIndexed { index, (cpuType, bytes) ->
            writeUInt32BE(cpuType)
            writeUInt32BE(0u)
            writeUInt32BE(offsets[index].toUInt())
            writeUInt32BE(bytes.size.toUInt())
            writeUInt32BE(6u)
        }
        slices.forEachIndexed { index, (_, bytes) ->
            val pad = offsets[index] - size
            if (pad > 0) writeBytes(ByteArray(pad))
            writeBytes(bytes)
        }
    }.toByteArray()
}

private class ByteWriter {
    private val bytes = ArrayList<Byte>()
    val size: Int get() = bytes.size

    fun writeBytes(chunk: ByteArray) {
        for (b in chunk) bytes.add(b)
    }

    fun writeUInt32LE(value: UInt) {
        bytes.add((value and 0xFFu).toByte())
        bytes.add(((value shr 8) and 0xFFu).toByte())
        bytes.add(((value shr 16) and 0xFFu).toByte())
        bytes.add(((value shr 24) and 0xFFu).toByte())
    }

    fun writeUInt32BE(value: UInt) {
        bytes.add(((value shr 24) and 0xFFu).toByte())
        bytes.add(((value shr 16) and 0xFFu).toByte())
        bytes.add(((value shr 8) and 0xFFu).toByte())
        bytes.add((value and 0xFFu).toByte())
    }

    fun toByteArray(): ByteArray = bytes.toByteArray()
}
