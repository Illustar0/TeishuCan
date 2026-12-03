package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import platform.Foundation.NSBundle
import swiftPMImport.TeishuCan.composeApp.FIRAnalytics
import swiftPMImport.TeishuCan.composeApp.FIRApp
import swiftPMImport.TeishuCan.composeApp.FIRCrashlytics

private val log = Logger.withTag("TeishuCan.Diagnostics")

/**
 * 应用包里有 `GoogleService-Info.plist` 时初始化 Firebase，返回是否已初始化。
 *
 * 须在应用启动时、其他 Firebase 调用之前执行，对应 Android 由 Firebase 的 ContentProvider 自动初始化；
 * 没有配置文件的构建（如本地开发、CI）照常运行，只是不收集遥测。
 */
internal fun configureFirebaseIfAvailable(): Boolean {
    if (FIRApp.defaultApp() != null) return true
    if (NSBundle.mainBundle.pathForResource("GoogleService-Info", ofType = "plist") == null) {
        log.i { "Skipped Firebase setup: GoogleService-Info.plist is not bundled" }
        return false
    }
    FIRApp.configure()
    return true
}

/** 按用户的诊断上报开关启停 Firebase Analytics 与 Crashlytics；关闭时一并删掉尚未发送的崩溃报告。 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class FirebaseDiagnosticsBackend : DiagnosticsBackend {
    override val isSupported: Boolean
        get() = PlatformCapabilities.isDiagnosticsSupported

    override fun setCollectionEnabled(isEnabled: Boolean) {
        if (!isSupported) return
        FIRAnalytics.setAnalyticsCollectionEnabled(isEnabled)
        val crashlytics = FIRCrashlytics.crashlytics()
        crashlytics.setCrashlyticsCollectionEnabled(isEnabled)
        if (!isEnabled) crashlytics.deleteUnsentReports()
    }
}
