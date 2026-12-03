package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.dialogs.shareFile
import io.github.vinceglb.filekit.writeString
import okio.Path

private val log = Logger.withTag("TeishuCan.Export")

/** 保存走「存储到文件」导出面板，分享走系统分享表单；iOS 无需 Android 的 FileProvider 授权。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosDocumentExporter : DocumentExporter {
    override suspend fun saveTextDocument(
        suggestedName: String,
        extension: String,
        content: String,
    ): Boolean {
        val target = FileKit.openFileSaver(
            suggestedName = suggestedName.removeSuffix(".$extension"),
            defaultExtension = extension,
            allowedExtensions = setOf(extension),
        ) ?: return false
        target.writeString(content)
        log.i { "Saved exported text document ($extension)" }
        return true
    }

    override suspend fun shareFile(path: Path) {
        FileKit.shareFile(PlatformFile(path.toString()))
        log.i { "Opened share sheet for ${path.name}" }
    }
}
