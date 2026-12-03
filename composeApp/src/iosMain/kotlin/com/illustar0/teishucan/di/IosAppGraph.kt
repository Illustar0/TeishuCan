package com.illustar0.teishucan.di

import com.illustar0.teishucan.reminder.ClassReminderNotificationDelegate
import com.illustar0.teishucan.resources.Res
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

/** 与 Android 的 socketTimeout 对应：NSURLSession 在两次收到数据之间最多等这么久。 */
private const val HttpIdleTimeoutSeconds = 30.0

@DependencyGraph(AppScope::class)
interface IosAppGraph : SharedAppGraph {
    val notificationDelegate: ClassReminderNotificationDelegate

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClient(): HttpClient = HttpClient(Darwin) {
        followRedirects = true
        engine {
            configureSession { timeoutIntervalForRequest = HttpIdleTimeoutSeconds }
        }
    }

    /** 构建时由 aboutlibraries 插件导出，作为 iosMain 的 Compose 资源打进框架。 */
    @Provides
    fun provideOpenSourceLibrariesJsonLoader(): OpenSourceLibrariesJsonLoader =
        OpenSourceLibrariesJsonLoader { Res.readBytes("files/aboutlibraries.json").decodeToString() }
}
