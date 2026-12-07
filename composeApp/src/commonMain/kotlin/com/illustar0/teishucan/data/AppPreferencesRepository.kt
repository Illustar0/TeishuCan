package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.platform.DiagnosticsBackend
import com.illustar0.teishucan.platform.GeneratedAppBuildInfo
import com.illustar0.teishucan.platform.PlatformFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.IOException

private val log = Logger.withTag("TeishuCan.Preferences")

@SingleIn(AppScope::class)
@Inject
class AppPreferencesRepository(stores: JsonDataStoreFactory) {
    private val store = stores.create(
        name = "app_preferences.json",
        defaultValue = AppPreferences(),
        serializer = AppPreferences.serializer(),
    )

    val preferences: Flow<AppPreferences> = store.data

    /** 写入失败时保持原样，偏好设置不值得让应用崩溃。 */
    suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        try {
            store.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not save app preferences: $cause" }
        }
    }
}

/** 把用户的诊断上报偏好同步给平台遥测与崩溃收集后端。 */
@SingleIn(AppScope::class)
@Inject
class DiagnosticsController(
    private val backend: PlatformFeature<DiagnosticsBackend>,
    private val preferences: AppPreferencesRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** 当前平台能否上报诊断数据。 */
    val isSupported: Boolean = backend is PlatformFeature.Available

    fun syncOnChanges() {
        if (backend !is PlatformFeature.Available) return
        // Firebase 会跨启动保留运行时设置的开关，必须显式关闭才能覆盖先前运行留下的开启状态。
        if (!GeneratedAppBuildInfo.IS_OFFICIAL_BUILD) {
            backend.api.applyCollectionEnabled(false)
            return
        }
        scope.launch {
            preferences.preferences
                .map { it.isDiagnosticsEnabled }
                .distinctUntilChanged()
                .collect { backend.api.applyCollectionEnabled(it) }
        }
    }

    private fun DiagnosticsBackend.applyCollectionEnabled(isEnabled: Boolean) {
        log.i { "Turned diagnostics collection ${if (isEnabled) "on" else "off"}" }
        setCollectionEnabled(isEnabled)
    }
}
