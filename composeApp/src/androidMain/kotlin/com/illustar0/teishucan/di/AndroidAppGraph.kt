package com.illustar0.teishucan.di

import android.content.Context
import com.illustar0.teishucan.widget.ClassWidgets
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android

private const val HttpConnectTimeoutMs = 15_000
private const val HttpSocketTimeoutMs = 30_000

/** 供后台系统回调（如广播接收器）从 Android `Application` 取出应用级依赖图。 */
interface AndroidAppGraphOwner {
    val appGraph: AndroidAppGraph
}

@DependencyGraph(AppScope::class)
interface AndroidAppGraph : SharedAppGraph {
    val classWidgets: ClassWidgets

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClient(): HttpClient = HttpClient(Android) {
        followRedirects = true
        engine {
            connectTimeout = HttpConnectTimeoutMs
            socketTimeout = HttpSocketTimeoutMs
        }
    }

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @Provides context: Context,
            @Provides openSourceLibrariesJsonLoader: OpenSourceLibrariesJsonLoader,
        ): AndroidAppGraph
    }
}

fun createAndroidAppGraph(
    context: Context,
    openSourceLibrariesJsonLoader: OpenSourceLibrariesJsonLoader,
): AndroidAppGraph = createGraphFactory<AndroidAppGraph.Factory>().create(context, openSourceLibrariesJsonLoader)
