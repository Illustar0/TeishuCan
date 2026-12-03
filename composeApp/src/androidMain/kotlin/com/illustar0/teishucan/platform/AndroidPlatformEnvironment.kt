package com.illustar0.teishucan.platform

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.illustar0.teishucan.data.DataStoreSubdirName
import com.illustar0.teishucan.data.DiagnosticHeader
import com.illustar0.teishucan.data.casDeviceId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import okio.FileSystem
import okio.Path.Companion.toPath

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidPlatformEnvironment(private val context: Context) : PlatformEnvironment {
    override val buildInfo: AppBuildInfo = AppBuildInfo(
        versionName = GeneratedAppBuildInfo.VERSION_NAME,
        versionCode = GeneratedAppBuildInfo.VERSION_CODE,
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
