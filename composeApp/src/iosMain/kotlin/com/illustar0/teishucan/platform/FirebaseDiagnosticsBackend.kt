package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import platform.Foundation.NSBundle
import swiftPMImport.TeishuCan.composeApp.FIRAnalytics
import swiftPMImport.TeishuCan.composeApp.FIRApp
import swiftPMImport.TeishuCan.composeApp.FIRCrashlytics

private val log = Logger.withTag("TeishuCan.Diagnostics")

/**
 * 应用包内存在 `GoogleService-Info.plist` 时初始化 Firebase，返回是否已初始化。
 *
 * 须在启动时先于其他 Firebase 调用执行；若衍生构建未打包该配置文件，跳过初始化以避免 `FIRApp.configure()` 抛异常崩溃。
 */
internal fun configureFirebaseIfAvailable(): Boolean {
    if (NSBundle.mainBundle.pathForResource("GoogleService-Info", ofType = "plist") == null) {
        log.i { "Skipped Firebase setup: GoogleService-Info.plist is not bundled" }
        return false
    }
    FIRApp.configure()
    return true
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class FirebaseDiagnosticsBackend : DiagnosticsBackend {
    /** 只有打包了 Firebase 配置文件的构建才会初始化 Firebase。 */
    override val isSupported: Boolean
        get() = FIRApp.defaultApp() != null

    @OptIn(ExperimentalNativeApi::class)
    override val isDebugBuild: Boolean = Platform.isDebugBinary

    override fun setCollectionEnabled(isEnabled: Boolean) {
        if (!isSupported) return
        FIRAnalytics.setAnalyticsCollectionEnabled(isEnabled)
        val crashlytics = FIRCrashlytics.crashlytics()
        crashlytics.setCrashlyticsCollectionEnabled(isEnabled)
        if (!isEnabled) crashlytics.deleteUnsentReports()
    }
}
