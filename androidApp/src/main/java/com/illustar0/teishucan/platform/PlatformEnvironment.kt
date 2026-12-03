package com.illustar0.teishucan.platform

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.illustar0.teishucan.BuildConfig
import com.illustar0.teishucan.data.DataStoreSubdirName
import com.illustar0.teishucan.data.DiagnosticHeader
import com.illustar0.teishucan.data.casDeviceId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

data class AppBuildInfo(
    val versionName: String,
    val versionCode: Int,
)

data class StoragePaths(
    val datastoreDir: Path,
    val cacheDir: Path,
)

/** 隔离宿主系统的目录规范、版本元信息、设备指纹、更新架构与未捕获崩溃挂钩。 */
interface PlatformEnvironment {
    val buildInfo: AppBuildInfo
    val storagePaths: StoragePaths
    val fileSystem: FileSystem

    /** 统一身份认证信任设备所用的稳定设备标识。 */
    fun casDeviceId(): String

    /** 导出日志头部所需的系统与硬件摘要，不含账号数据。 */
    fun diagnosticHeader(): DiagnosticHeader

    /** 当前平台支持应用内下载安装的二进制架构列表；不支持应用内自更新时返回空列表。 */
    fun supportedUpdateAbis(): List<String>

    /** 在系统终止崩溃进程前挂载同步回调，并始终转交原有全局崩溃处理器。 */
    fun installFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit)
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidPlatformEnvironment(private val context: Context) : PlatformEnvironment {
    override val buildInfo: AppBuildInfo = AppBuildInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
    )

    override val storagePaths: StoragePaths = StoragePaths(
        datastoreDir = context.filesDir.absolutePath.toPath() / DataStoreSubdirName,
        cacheDir = context.cacheDir.absolutePath.toPath(),
    )

    override val fileSystem: FileSystem = FileSystem.SYSTEM

    override fun casDeviceId(): String {
        @SuppressLint("HardwareIds") // 只用来派生登录设备标识，见 casDeviceId。
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        return casDeviceId(checkNotNull(androidId) { "Missing ANDROID_ID" })
    }

    override fun diagnosticHeader(): DiagnosticHeader = DiagnosticHeader(
        versionName = buildInfo.versionName,
        versionCode = buildInfo.versionCode,
        osSummary = "Android ${Build.VERSION.RELEASE.orEmpty()} (SDK ${Build.VERSION.SDK_INT})",
        device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        supportedAbis = Build.SUPPORTED_ABIS.toList(),
    )

    override fun supportedUpdateAbis(): List<String> = Build.SUPPORTED_ABIS.toList()

    override fun installFatalCrashHook(onFatalCrash: (contextLabel: String, throwable: Throwable) -> Unit) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                onFatalCrash(thread.name, throwable)
            } catch (_: Throwable) {
                // 崩溃路径不能掩盖原异常或阻碍系统终止进程，始终转交给下游处理器。
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }
}
