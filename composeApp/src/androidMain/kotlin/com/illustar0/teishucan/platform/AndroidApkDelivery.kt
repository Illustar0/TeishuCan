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
import dev.zacsweers.metro.binding
import java.io.File
import okio.Path

private val log = Logger.withTag("TeishuCan.Update")

private const val ApkMimeType = "application/vnd.android.package-archive"
private const val FileProviderAuthoritySuffix = ".fileprovider"
private const val UniversalAbi = "universal"

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<UpdateDelivery>())
@Inject
class AndroidApkDelivery(private val context: Context) : UpdateDelivery.SelfInstall {
    /** 先按设备偏好选单一 ABI 的 APK，都没有时退回包含全部 ABI 的通用包。 */
    override val packageSuffixes: List<String> = (Build.SUPPORTED_ABIS.toList() + UniversalAbi).map { "$it.apk" }

    override fun verify(file: Path) {
        verifyUpdateApkArchive(context, file.toFile())
    }

    override fun install(file: Path): UpdateInstallResult = installUpdateApk(context, file.toFile())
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
