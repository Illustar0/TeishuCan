package com.illustar0.teishucan.di

import android.content.Context
import android.os.Build
import com.illustar0.teishucan.data.ElectricityRepository
import com.illustar0.teishucan.data.ElectricityWidgetBindings
import com.illustar0.teishucan.data.SystemCalendarGateway
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.data.createGithubPackageUpdateEngine
import com.illustar0.teishucan.platform.AndroidApkInstaller
import com.illustar0.teishucan.platform.AndroidAppShortcuts
import com.illustar0.teishucan.platform.AndroidDiagnosticsBackend
import com.illustar0.teishucan.platform.AndroidHyperOsWidgetInstaller
import com.illustar0.teishucan.platform.AndroidSystemCalendarGateway
import com.illustar0.teishucan.platform.AndroidSystemPasswordManager
import com.illustar0.teishucan.platform.DiagnosticsBackend
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.PlatformEnvironment
import com.illustar0.teishucan.platform.PlatformFeature
import com.illustar0.teishucan.platform.SystemPasswordManager
import com.illustar0.teishucan.platform.UpdateEngine
import com.illustar0.teishucan.reminder.AndroidClassReminderEngine
import com.illustar0.teishucan.reminder.ClassReminderEngine
import com.illustar0.teishucan.widget.CampusCardWidgets
import com.illustar0.teishucan.widget.ClassWidgets
import com.illustar0.teishucan.widget.ElectricityWidgets
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.CoroutineDispatcher

private const val HttpConnectTimeoutMs = 15_000
private const val HttpSocketTimeoutMs = 30_000

/** 供后台系统回调（如广播接收器）从 Android `Application` 取出应用级依赖图。 */
interface AndroidAppGraphOwner {
    val appGraph: AndroidAppGraph
}

@DependencyGraph(AppScope::class)
interface AndroidAppGraph : SharedAppGraph {
    val classWidgets: ClassWidgets
    val electricityWidgets: ElectricityWidgets
    val campusCardWidgets: CampusCardWidgets
    val electricityWidgetBindings: ElectricityWidgetBindings
    val electricityRepository: ElectricityRepository
    val themeRepository: ThemeRepository
    val zzuSession: ZzuSession
    val appShortcuts: AndroidAppShortcuts

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClient(): HttpClient = HttpClient(Android) {
        followRedirects = true
        engine {
            connectTimeout = HttpConnectTimeoutMs
            socketTimeout = HttpSocketTimeoutMs
        }
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideUpdateEngine(
        environment: PlatformEnvironment,
        httpClient: HttpClient,
        installer: AndroidApkInstaller,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): PlatformFeature<UpdateEngine> = PlatformFeature.Available(
        createGithubPackageUpdateEngine(
            environment = environment,
            httpClient = httpClient,
            installer = installer,
            ioDispatcher = ioDispatcher,
        ),
    )

    @Provides
    fun provideClassReminderEngine(implementation: AndroidClassReminderEngine): PlatformFeature<ClassReminderEngine> =
        PlatformFeature.Available(implementation)

    @Provides
    fun provideDiagnosticsBackend(implementation: AndroidDiagnosticsBackend): PlatformFeature<DiagnosticsBackend> =
        PlatformFeature.Available(implementation)

    @Provides
    fun provideHyperOsWidgetInstaller(
        implementation: AndroidHyperOsWidgetInstaller,
    ): PlatformFeature<HyperOsWidgetInstaller> = PlatformFeature.Available(implementation)

    @Provides
    fun provideSystemCalendarGateway(
        implementation: AndroidSystemCalendarGateway,
    ): PlatformFeature<SystemCalendarGateway> = PlatformFeature.Available(implementation)

    /** Android 14 起系统密码管理器才能主动拉起选择面板保存和填入密码。 */
    @Provides
    fun provideSystemPasswordManager(
        implementation: AndroidSystemPasswordManager,
    ): PlatformFeature<SystemPasswordManager> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            PlatformFeature.Available(implementation)
        } else {
            PlatformFeature.Unavailable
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
