package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.shareFile
import okio.Path

private val log = Logger.withTag("TeishuCan.Export")

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class IosDocumentExporter : DocumentExporter {
    override suspend fun saveTextDocument(
        suggestedName: String,
        extension: String,
        content: String,
    ): Boolean = saveTextDocumentWithFileKit(suggestedName, extension, content)

    override suspend fun shareFile(path: Path) {
        FileKit.shareFile(PlatformFile(path.toString()))
        log.i { "Opened share sheet for ${path.name}" }
    }
}
