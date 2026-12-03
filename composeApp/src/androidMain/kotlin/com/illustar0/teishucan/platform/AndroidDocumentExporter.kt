package com.illustar0.teishucan.platform

import android.content.Context
import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitShareSettings
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.dialogs.shareFile
import io.github.vinceglb.filekit.writeString
import okio.Path

private val log = Logger.withTag("TeishuCan.Export")
private const val FileProviderAuthoritySuffix = ".fileprovider"

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidDocumentExporter(private val context: Context) : DocumentExporter {
    override suspend fun saveTextDocument(
        suggestedName: String,
        extension: String,
        content: String,
    ): Boolean {
        val baseName = suggestedName.removeSuffix(".$extension")
        val target = FileKit.openFileSaver(
            suggestedName = baseName,
            defaultExtension = extension,
            allowedExtensions = setOf(extension),
        ) ?: return false
        target.writeString(content)
        log.i { "Saved exported text document ($extension)" }
        return true
    }

    override suspend fun shareFile(path: Path) {
        FileKit.shareFile(
            file = PlatformFile(path.toString()),
            shareSettings = FileKitShareSettings(
                authority = "${context.packageName}$FileProviderAuthoritySuffix",
            ),
        )
        log.i { "Opened share sheet for ${path.name}" }
    }
}
