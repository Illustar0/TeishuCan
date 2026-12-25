package com.illustar0.teishucan.di

import com.illustar0.teishucan.data.GithubReleasePageEngine
import com.illustar0.teishucan.data.GithubReleaseSource
import com.illustar0.teishucan.data.SystemCalendarGateway
import com.illustar0.teishucan.platform.DiagnosticsBackend
import com.illustar0.teishucan.platform.EventKitCalendarGateway
import com.illustar0.teishucan.platform.FirebaseDiagnosticsBackend
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.PlatformFeature
import com.illustar0.teishucan.platform.SystemPasswordManager
import com.illustar0.teishucan.platform.UpdateEngine
import com.illustar0.teishucan.platform.isFirebaseConfigured
import com.illustar0.teishucan.reminder.ClassReminderEngine
import com.illustar0.teishucan.reminder.ClassReminderNotificationDelegate
import com.illustar0.teishucan.reminder.IosNotificationCenter
import com.illustar0.teishucan.reminder.LocalNotificationReminderEngine
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.widget.AppGroupWidgetSnapshotStorage
import com.illustar0.teishucan.widget.WidgetKitClassWidgets
import com.illustar0.teishucan.widget.WidgetSnapshotStorage
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

/** `NSURLSession` 单次请求在相邻数据包之间的最大空闲等待秒数（每次收到数据都会重置计时）。 */
private const val HttpIdleTimeoutSeconds = 30.0

@DependencyGraph(AppScope::class)
interface IosAppGraph : SharedAppGraph {
    val notificationDelegate: ClassReminderNotificationDelegate
    val classWidgets: WidgetKitClassWidgets

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClient(): HttpClient = HttpClient(Darwin) {
        followRedirects = true
        engine {
            configureSession { timeoutIntervalForRequest = HttpIdleTimeoutSeconds }
        }
    }

    /** iOS 不允许应用安装自己下载的安装包，发现新版本时只能引导用户前往 Release 页面。 */
    @Provides
    @SingleIn(AppScope::class)
    fun provideUpdateEngine(httpClient: HttpClient): PlatformFeature<UpdateEngine> =
        PlatformFeature.Available(GithubReleasePageEngine(GithubReleaseSource(httpClient)))

    @Provides
    fun provideWidgetSnapshotStorage(): WidgetSnapshotStorage = AppGroupWidgetSnapshotStorage()

    @Provides
    fun provideClassReminderEngine(): PlatformFeature<ClassReminderEngine> =
        PlatformFeature.Available(LocalNotificationReminderEngine(IosNotificationCenter()))

    /** 只有打包了 Firebase 配置文件的构建才会初始化 Firebase。 */
    @Provides
    fun provideDiagnosticsBackend(implementation: FirebaseDiagnosticsBackend): PlatformFeature<DiagnosticsBackend> =
        if (isFirebaseConfigured()) PlatformFeature.Available(implementation) else PlatformFeature.Unavailable

    @Provides
    fun provideHyperOsWidgetInstaller(): PlatformFeature<HyperOsWidgetInstaller> = PlatformFeature.Unavailable

    @Provides
    fun provideSystemCalendarGateway(
        implementation: EventKitCalendarGateway,
    ): PlatformFeature<SystemCalendarGateway> = PlatformFeature.Available(implementation)

    /** iOS 不允许应用主动拉起密码面板，存取密码都交给键盘上方的系统自动填充。 */
    @Provides
    fun provideSystemPasswordManager(): PlatformFeature<SystemPasswordManager> = PlatformFeature.Unavailable

    /** 构建时由 aboutlibraries 插件导出，作为 iosMain 的 Compose 资源打进框架。 */
    @Provides
    fun provideOpenSourceLibrariesJsonLoader(): OpenSourceLibrariesJsonLoader =
        OpenSourceLibrariesJsonLoader { Res.readBytes("files/aboutlibraries.json").decodeToString() }
}
