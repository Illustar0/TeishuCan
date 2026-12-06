package com.illustar0.teishucan.di

import com.illustar0.teishucan.platform.UpdateDelivery
import com.illustar0.teishucan.reminder.ClassReminderNotificationDelegate
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.widget.IosClassWidgets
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
    val classWidgets: IosClassWidgets

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClient(): HttpClient = HttpClient(Darwin) {
        followRedirects = true
        engine {
            configureSession { timeoutIntervalForRequest = HttpIdleTimeoutSeconds }
        }
    }

    /** iOS 不允许应用安装自己下载的安装包，发现新版本时只能引导用户去 Release 页面。 */
    @Provides
    fun provideUpdateDelivery(): UpdateDelivery = UpdateDelivery.ReleasePage

    /** 构建时由 aboutlibraries 插件导出，作为 iosMain 的 Compose 资源打进框架。 */
    @Provides
    fun provideOpenSourceLibrariesJsonLoader(): OpenSourceLibrariesJsonLoader =
        OpenSourceLibrariesJsonLoader { Res.readBytes("files/aboutlibraries.json").decodeToString() }
}
