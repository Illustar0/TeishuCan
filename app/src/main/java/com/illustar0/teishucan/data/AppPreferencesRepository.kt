package com.illustar0.teishucan.data

import android.content.Context
import co.touchlab.kermit.Logger
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.AppPreferences
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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

/** 把用户的诊断上报偏好同步给 Firebase Analytics 与 Crashlytics；关闭时一并删掉尚未发出的崩溃报告。 */
@SingleIn(AppScope::class)
@Inject
class DiagnosticsController(
    private val context: Context,
    private val preferences: AppPreferencesRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun syncOnChanges() {
        scope.launch {
            preferences.preferences
                .map { it.isDiagnosticsEnabled }
                .distinctUntilChanged()
                .collect(::applyCollectionEnabled)
        }
    }

    private fun applyCollectionEnabled(isEnabled: Boolean) {
        log.i { "Turned diagnostics collection ${if (isEnabled) "on" else "off"}" }
        FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(isEnabled)
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.isCrashlyticsCollectionEnabled = isEnabled
        if (!isEnabled) {
            crashlytics.deleteUnsentReports()
        }
    }
}
