package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import dev.nucleusframework.share.ShareSheet
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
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

    override suspend fun shareFile(path: Path) {
        ShareSheet.share { file(path.toString()) }
        log.i { "Opened share sheet for ${path.name}" }
    }
}
