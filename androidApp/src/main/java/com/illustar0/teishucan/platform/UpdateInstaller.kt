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
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.File
import okio.IOException
import okio.Path

private val log = Logger.withTag("TeishuCan.Update")

private const val ApkMimeType = "application/vnd.android.package-archive"
private const val FileProviderAuthoritySuffix = ".fileprovider"

/** 下载得到的安装包无法解析、包名不匹配或版本号倒退时抛出。 */
class InvalidUpdateApkException(message: String) : IOException(message)

/** 拉起系统安装器失败时抛出。 */
class UpdateInstallException(cause: Throwable) : IOException(cause)

/** 拉起更新安装包的结果。 */
enum class UpdateInstallResult {
    InstallerOpened,
    PermissionRequired,
}

/** 校验并拉起已下载应用安装包的平台出口；不支持应用内自更新的平台将 [isSelfInstallSupported] 置为 `false`。 */
interface UpdateInstaller {
    val isSelfInstallSupported: Boolean

    fun verifyArchive(archive: Path)

    fun install(archive: Path): UpdateInstallResult
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidUpdateInstaller(private val context: Context) : UpdateInstaller {
    override val isSelfInstallSupported: Boolean = true

    override fun verifyArchive(archive: Path) {
        verifyUpdateApkArchive(context, archive.toFile())
    }

    override fun install(archive: Path): UpdateInstallResult = installUpdateApk(context, archive.toFile())
}

/**
 * 校验下载的 [apk] 确为本应用的合法升级包：能由系统解析、包名一致（同证书签名由安装器强制核验）且 `versionCode` 不倒退。
 *
 * 第三方镜像或自定义代理可能同时替换清单与伪装包，必须在交给安装器前核对包名与版本号。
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
    val launchContext = AndroidActivityHolder.activity ?: context
    if (!context.packageManager.canRequestPackageInstalls()) {
        log.i { "Install permission not granted, opening unknown app sources settings" }
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri(),
        ).apply {
            if (launchContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchContext.startActivity(settingsIntent)
        return UpdateInstallResult.PermissionRequired
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}$FileProviderAuthoritySuffix", apk)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, ApkMimeType)
        if (launchContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    log.i { "Opened system installer for ${apk.name}" }
    launchContext.startActivity(installIntent)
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
