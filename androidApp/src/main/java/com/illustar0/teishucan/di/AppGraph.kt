package com.illustar0.teishucan.di

import android.content.Context
import androidx.lifecycle.ViewModel
import com.illustar0.teishucan.data.AppLogRepository
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.CampusRefresher
import com.illustar0.teishucan.data.DiagnosticsController
import com.illustar0.teishucan.data.FileLogWriter
import com.illustar0.teishucan.reminder.ClassReminders
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow

private const val HttpConnectTimeoutMs = 15_000
private const val HttpSocketTimeoutMs = 30_000

/** 与应用进程同寿命的协程作用域，用于不应随页面取消的工作。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** 按当前平台产物读取编译期生成的开源许可证 JSON 清单。 */
fun interface OpenSourceLibrariesJsonLoader {
    suspend fun load(): String
}

/** 汇总进程常驻后台协调器的启动入口，使各平台宿主共用同一套启动顺序。 */
@SingleIn(AppScope::class)
@Inject
class AppBootstrap(
    private val appLogs: AppLogRepository,
    private val diagnostics: DiagnosticsController,
    private val classReminders: ClassReminders,
    private val refresher: CampusRefresher,
    private val updates: AppUpdateRepository,
) {
    fun start(fileLogWriter: FileLogWriter, isForeground: Flow<Boolean>) {
        appLogs.start(fileLogWriter)
        appLogs.installCrashHandler()
        diagnostics.syncOnChanges()
        classReminders.syncOnChanges()
        refresher.refreshOnForeground(isForeground)
        updates.checkOnForeground(isForeground)
    }
}

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class AppViewModelFactory(
    override val viewModelProviders: Map<KClass<out ViewModel>, () -> ViewModel>,
    override val assistedFactoryProviders: Map<KClass<out ViewModel>, () -> ViewModelAssistedFactory>,
    override val manualAssistedFactoryProviders:
        Map<KClass<out ManualViewModelAssistedFactory>, () -> ManualViewModelAssistedFactory>,
) : MetroViewModelFactory()

@DependencyGraph(AppScope::class)
interface AppGraph : ViewModelGraph {
    val bootstrap: AppBootstrap
    val classReminders: ClassReminders

    @ApplicationScope
    val applicationScope: CoroutineScope

    @Provides
    @SingleIn(AppScope::class)
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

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
        ): AppGraph
    }
}
