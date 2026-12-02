package com.illustar0.teishucan.platform

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import java.io.File
import java.io.IOException

private val log = Logger.withTag("TeishuCan.Update")

private const val ApkMimeType = "application/vnd.android.package-archive"
private const val FileProviderAuthoritySuffix = ".fileprovider"

/** 下载得到的 APK 无法解析、包名不匹配或 `versionCode` 倒退时抛出。 */
class InvalidUpdateApkException(message: String) : IOException(message)

/** 拉起更新安装包的结果。 */
enum class UpdateInstallResult {
    InstallerOpened,
    PermissionRequired,
}

/**
 * 校验下载的 [apk] 确为本应用的合法升级包：能被系统解析、包名一致（由系统安装器强制核验同证书签名）且 `versionCode` 不倒退。
 *
 * 第三方镜像或自定义代理可能同时替换清单与不同包名的伪装安装包，必须在交给安装器前核对包名与版本号。
 */
fun verifyUpdateApkArchive(context: Context, apk: File) {
    val packageManager = context.packageManager
    val archiveInfo = packageManager.archiveInfoOrNull(apk.path)
        ?: throw InvalidUpdateApkException("Cannot parse APK archive")
    if (archiveInfo.packageName != context.packageName) {
        throw InvalidUpdateApkException(
            "APK package mismatch: expected=${context.packageName}, actual=${archiveInfo.packageName}",
        )
    }
    val installedVersionCode = packageManager.installedInfo(context.packageName).longVersionCode
    if (archiveInfo.longVersionCode < installedVersionCode) {
        throw InvalidUpdateApkException(
            "APK versionCode downgrade: installed=$installedVersionCode, archive=${archiveInfo.longVersionCode}",
        )
    }
}

/**
 * 校验本机是否已允许本应用安装未知来源应用，已授权时先校验 [apk] 再通过 [FileProvider] 拉起系统安装器。
 *
 * 未授权时引导前往系统授权页并返回 [UpdateInstallResult.PermissionRequired]。
 */
fun installUpdateApk(context: Context, apk: File): UpdateInstallResult {
    verifyUpdateApkArchive(context, apk)
    if (!context.packageManager.canRequestPackageInstalls()) {
        log.i { "Install permission not granted, opening unknown app sources settings" }
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri(),
        ).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(settingsIntent)
        return UpdateInstallResult.PermissionRequired
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}$FileProviderAuthoritySuffix", apk)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, ApkMimeType)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    log.i { "Opened system installer for ${apk.name}" }
    context.startActivity(installIntent)
    return UpdateInstallResult.InstallerOpened
}

private fun PackageManager.archiveInfoOrNull(archivePath: String): PackageInfo? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getPackageArchiveInfo(archivePath, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        getPackageArchiveInfo(archivePath, 0)
    }

private fun PackageManager.installedInfo(packageName: String): PackageInfo =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        getPackageInfo(packageName, 0)
    }
