package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.awt.Desktop
import okio.Path

private val log = Logger.withTag("TeishuCan.Export")

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class JvmDocumentExporter : DocumentExporter {
    override suspend fun saveTextDocument(
        suggestedName: String,
        extension: String,
        content: String,
    ): Boolean = saveTextDocumentWithFileKit(suggestedName, extension, content)

    /** 桌面系统没有统一的分享面板，改为在文件管理器里显示这个文件，由用户自己发送。 */
    override suspend fun shareFile(path: Path) {
        val file = path.toFile()
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
            desktop.browseFileDirectory(file)
        } else {
            desktop.open(file.parentFile)
        }
        log.i { "Revealed ${path.name} in the file manager" }
    }
}
