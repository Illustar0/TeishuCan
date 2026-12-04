package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableExportSettings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.IOException

private val log = Logger.withTag("TeishuCan.Calendar")

internal const val TimetableExportSettingsFileName = "timetable_export_settings.json"

@SingleIn(AppScope::class)
@Inject
class TimetableCalendarRepository(
    private val gateway: SystemCalendarGateway,
    stores: JsonDataStoreFactory,
    @ApplicationScope scope: CoroutineScope,
) {
    private val settingsStore = stores.create(
        name = TimetableExportSettingsFileName,
        defaultValue = TimetableExportSettings(),
        serializer = TimetableExportSettings.serializer(),
    )
    private val syncMutex = Mutex()

    val isSupported: Boolean
        get() = gateway.isSupported

    val settings: StateFlow<TimetableExportSettings> = settingsStore.data.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = TimetableExportSettings(),
    )

    suspend fun updateSettings(transform: (TimetableExportSettings) -> TimetableExportSettings) {
        try {
            settingsStore.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not save timetable export settings: $cause" }
        }
    }

    suspend fun checkAccess(): CalendarAccessState =
        if (!gateway.isSupported) CalendarAccessState.Unsupported else gateway.checkAccess()

    suspend fun requestAccess(): CalendarAccessState =
        if (!gateway.isSupported) CalendarAccessState.Unsupported else gateway.requestAccess()

    fun openAccessSettings() {
        gateway.openAccessSettings()
    }

    suspend fun listWritableCalendars(): List<DeviceCalendar> = gateway.listWritableCalendars()

    suspend fun queryTermSyncStatus(termId: String): SyncedCalendarStatus? = gateway.queryTermSyncStatus(termId)

    /** 将 [request] 中的学期课程幂等写入目标系统日历：若旧目标日历已不存在，自动切回应用自建课表日历。 */
    suspend fun syncTerm(request: CalendarSyncRequest): SyncedCalendarStatus = syncMutex.withLock {
        try {
            val status = gateway.syncTerm(request)
            if (request.targetCalendarId != null && request.targetCalendarId != status.calendarId) {
                updateSettings { it.copy(targetCalendarId = null) }
            }
            status
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            log.e(cause) { "Failed to sync timetable to calendar: $cause" }
            throw CalendarSyncException(cause)
        }
    }

    /** 仅删除本应用为 [termId] 学期写入的课程日程，不触碰其他学期或用户的个人日程。 */
    suspend fun removeTermEvents(termId: String): Int = syncMutex.withLock {
        try {
            gateway.removeTermEvents(termId)
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            log.e(cause) { "Failed to remove synced timetable events: $cause" }
            throw CalendarSyncException(cause)
        }
    }
}
