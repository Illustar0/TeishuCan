package com.illustar0.teishucan.widget

import co.touchlab.kermit.Logger
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath

private val log = Logger.withTag("TeishuCan.MacClassWidget")

/**
 * 快照写在 `~/Library/Application Support/TeishuCan/Widgets/`。小组件扩展跑在沙盒里，只凭 entitlements 的只读例外读这个目录，
 * 路径要和 `desktopApp/packaging/macos/widgets/ClassWidgets.entitlements` 保持一致。
 */
internal class MacWidgetSnapshotStorage : WidgetSnapshotStorage {
    private val fileSystem = FileSystem.SYSTEM
    private val snapshotFile: Path = System.getProperty("user.home").toPath() /
        "Library" / "Application Support" / "TeishuCan" / "Widgets" / WidgetSnapshotFileName

    override fun read(): String? = try {
        fileSystem.read(snapshotFile) { readUtf8() }
    } catch (_: IOException) {
        null
    }

    /** 先写临时文件再整体换上，扩展不会读到写了一半的快照。 */
    override fun write(payload: String): Boolean = try {
        val directory = checkNotNull(snapshotFile.parent)
        val tempFile = directory / "$WidgetSnapshotFileName.tmp"
        fileSystem.createDirectories(directory)
        fileSystem.write(tempFile) { writeUtf8(payload) }
        fileSystem.atomicMove(tempFile, snapshotFile)
        true
    } catch (e: IOException) {
        log.w(e) { "Failed to write widget snapshot" }
        false
    }
}
