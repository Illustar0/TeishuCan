package com.illustar0.teishucan.platform

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import co.touchlab.kermit.Logger
import java.io.File

private val log = Logger.withTag("TeishuCan.Logs")

private const val PlainTextMimeType = "text/plain"
private const val FileProviderAuthoritySuffix = ".fileprovider"

/** 通过 [FileProvider] 生成临时只读 URI 并拉起系统分享面板导出 [logFile]。 */
fun shareLogFile(context: Context, logFile: File, chooserTitle: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}$FileProviderAuthoritySuffix", logFile)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = PlainTextMimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(logFile.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooserIntent = Intent.createChooser(sendIntent, chooserTitle).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    log.i { "Opened share sheet for ${logFile.name}" }
    context.startActivity(chooserIntent)
}
