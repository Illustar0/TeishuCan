package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.writeString
import okio.Path

private val log = Logger.withTag("TeishuCan.Export")

/** 调用系统面板保存文本文件或分享本地文件的平台接口。 */
interface DocumentExporter {
    /** 拉起系统保存面板将 [content] 存为指定扩展名的文件；用户取消选择时返回 `false`。 */
    suspend fun saveTextDocument(
        suggestedName: String,
        extension: String,
        content: String,
    ): Boolean

    /** 拉起系统分享面板分享已写入本地的 [path] 文件。 */
    suspend fun shareFile(path: Path)
}

/** 各平台的 [DocumentExporter.saveTextDocument] 都用 FileKit 拉起系统保存面板。 */
internal suspend fun saveTextDocumentWithFileKit(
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
