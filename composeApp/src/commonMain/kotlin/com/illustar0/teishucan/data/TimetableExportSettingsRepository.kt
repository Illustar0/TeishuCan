package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.TimetableExportSettings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import okio.IOException

private val log = Logger.withTag("TeishuCan.Calendar")

internal const val TimetableExportSettingsFileName = "timetable_export_settings.json"

/** 课表导出偏好，写入系统日历和导出 `.ics` 文件都会用到。 */
@SingleIn(AppScope::class)
@Inject
class TimetableExportSettingsRepository(
    stores: JsonDataStoreFactory,
    @ApplicationScope scope: CoroutineScope,
) {
    private val store = stores.create(
        name = TimetableExportSettingsFileName,
        defaultValue = TimetableExportSettings(),
        serializer = TimetableExportSettings.serializer(),
    )

    val settings: StateFlow<TimetableExportSettings> = store.data.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = TimetableExportSettings(),
    )

    /** 写入失败时保持原样，导出偏好不值得让应用崩溃。 */
    suspend fun update(transform: (TimetableExportSettings) -> TimetableExportSettings) {
        try {
            store.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not save timetable export settings: $cause" }
        }
    }
}
