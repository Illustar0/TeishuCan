package com.illustar0.teishucan.di

import com.illustar0.teishucan.data.GithubReleasePageEngine
import com.illustar0.teishucan.data.GithubReleaseSource
import com.illustar0.teishucan.data.InMemorySessionStore
import com.illustar0.teishucan.data.MacKeychainSessionStore
import com.illustar0.teishucan.data.SessionStore
import com.illustar0.teishucan.data.SystemCalendarGateway
import com.illustar0.teishucan.platform.ChanneledGitHubProvider
import com.illustar0.teishucan.platform.DiagnosticsBackend
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.NucleusUpdateEngine
import com.illustar0.teishucan.platform.PlatformFeature
import com.illustar0.teishucan.platform.SentryDiagnosticsBackend
import com.illustar0.teishucan.platform.SystemPasswordManager
import com.illustar0.teishucan.platform.UpdateEngine
import com.illustar0.teishucan.platform.createDesktopNucleusUpdater
import com.illustar0.teishucan.reminder.ClassReminderEngine
import com.illustar0.teishucan.reminder.LocalNotificationReminderEngine
import com.illustar0.teishucan.reminder.MacNotificationCenter
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.widget.MacWidgetSnapshotStorage
import com.illustar0.teishucan.widget.WidgetKitClassWidgets
import com.illustar0.teishucan.widget.WidgetSnapshotStorage
import dev.nucleusframework.core.runtime.ExecutableRuntime
import dev.nucleusframework.core.runtime.ExecutableType
import dev.nucleusframework.core.runtime.Platform
import dev.nucleusframework.nativehttp.okhttp.NativeOkHttpClient.withNativeSsl
import dev.nucleusframework.nativeproxy.NativeProxy
import dev.nucleusframework.notification.NotificationCenter
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineDispatcher

private const val HttpConnectTimeoutMs = 15_000L
private const val HttpSocketTimeoutMs = 30_000L

/** 由外部应用商店或系统包管理器接管更新的桌面打包形态。 */
private val ExternallyManagedTypes = setOf(
    ExecutableType.FLATPAK,
    ExecutableType.SNAP,
    ExecutableType.APPX,
    ExecutableType.PACMAN,
)

/** 桌面端的依赖图。系统日历和系统密码管理器还没有桌面实现，一律不可用。 */
@DependencyGraph(AppScope::class)
interface JvmAppGraph : SharedAppGraph {
    val classWidgets: WidgetKitClassWidgets

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClient(): HttpClient {
        // 接入系统代理并监听变更，OkHttp 默认沿用 JVM 全局 ProxySelector。
        NativeProxy.install()
        return HttpClient(OkHttp) {
            engine {
                config {
                    // 合并系统根证书库，避免 GraalVM 镜像只认内置 cacerts。
                    withNativeSsl()
                }
            }
            followRedirects = true
            install(HttpTimeout) {
                connectTimeoutMillis = HttpConnectTimeoutMs
                socketTimeoutMillis = HttpSocketTimeoutMs
            }
        }
    }

    /** macOS 把登录会话存进钥匙串；其他桌面系统还没有安全存储，会话只留在内存里。 */
    @Provides
    @SingleIn(AppScope::class)
    fun provideSessionStore(@IoDispatcher ioDispatcher: CoroutineDispatcher): SessionStore =
        if (Platform.Current == Platform.MacOS) MacKeychainSessionStore(ioDispatcher) else InMemorySessionStore()

    /**
     * 自更新打包形态或启用模拟源时交由 Nucleus 接管；商店沙盒形态由外部接管并返回不可用；
     * 未打包开发态退回仅检查并跳转发布页。
     */
    @Provides
    @SingleIn(AppScope::class)
    fun provideUpdateEngine(httpClient: HttpClient): PlatformFeature<UpdateEngine> {
        val releaseSource = GithubReleaseSource(httpClient)
        val provider = ChanneledGitHubProvider()
        val updater = createDesktopNucleusUpdater(provider)
        return when {
            updater.isUpdateSupported() -> PlatformFeature.Available(
                NucleusUpdateEngine(
                    updater = updater,
                    provider = provider,
                    fetchGithubRelease = releaseSource::latest,
                ),
            )

            ExecutableRuntime.isSandboxed() || ExecutableRuntime.type() in ExternallyManagedTypes ->
                PlatformFeature.Unavailable

            else -> PlatformFeature.Available(GithubReleasePageEngine(releaseSource))
        }
    }

    /** macOS 用系统通知提醒上课，只在打包好的 .app 里可用；`./gradlew run` 起的进程没有 bundle id，系统不给它发通知。 */
    @Provides
    fun provideClassReminderEngine(): PlatformFeature<ClassReminderEngine> =
        if (NotificationCenter.isAvailable) {
            PlatformFeature.Available(LocalNotificationReminderEngine(MacNotificationCenter()))
        } else {
            PlatformFeature.Unavailable
        }

    @Provides
    fun provideWidgetSnapshotStorage(): WidgetSnapshotStorage = MacWidgetSnapshotStorage()

    @Provides
    fun provideDiagnosticsBackend(
        implementation: SentryDiagnosticsBackend,
    ): PlatformFeature<DiagnosticsBackend> = PlatformFeature.Available(implementation)

    @Provides
    fun provideHyperOsWidgetInstaller(): PlatformFeature<HyperOsWidgetInstaller> = PlatformFeature.Unavailable

    @Provides
    fun provideSystemCalendarGateway(): PlatformFeature<SystemCalendarGateway> = PlatformFeature.Unavailable

    @Provides
    fun provideSystemPasswordManager(): PlatformFeature<SystemPasswordManager> = PlatformFeature.Unavailable

    /** 构建时由 aboutlibraries 插件导出，作为 jvmMain 的 Compose 资源打进 jar。 */
    @Provides
    fun provideOpenSourceLibrariesJsonLoader(): OpenSourceLibrariesJsonLoader =
        OpenSourceLibrariesJsonLoader { Res.readBytes("files/aboutlibraries.json").decodeToString() }
}
