package com.illustar0.teishucan.platform

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import java.io.File

private val log = Logger.withTag("TeishuCan.Update")

private const val ApkMimeType = "application/vnd.android.package-archive"
private const val FileProviderAuthoritySuffix = ".fileprovider"

/** 拉起更新安装包的结果。 */
enum class UpdateInstallResult {
    InstallerOpened,
    PermissionRequired,
}

/**
 * 校验本机是否已允许本应用安装未知来源应用，已授权时通过 [FileProvider] 拉起系统安装器。
 *
 * 未授权时引导前往系统授权页并返回 [UpdateInstallResult.PermissionRequired]。
 */
fun installUpdateApk(context: Context, apk: File): UpdateInstallResult {
    if (!context.packageManager.canRequestPackageInstalls()) {
        log.i { "Install permission not granted; opening unknown app sources settings" }
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri(),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(settingsIntent)
        return UpdateInstallResult.PermissionRequired
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}$FileProviderAuthoritySuffix", apk)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, ApkMimeType)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    log.i { "Opening system installer for ${apk.name}" }
    context.startActivity(installIntent)
    return UpdateInstallResult.InstallerOpened
}
