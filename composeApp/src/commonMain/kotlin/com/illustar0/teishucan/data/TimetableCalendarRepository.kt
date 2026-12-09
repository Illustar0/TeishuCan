package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.calendarSyncFingerprint
import com.illustar0.teishucan.platform.PlatformFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val log = Logger.withTag("TeishuCan.Calendar")

/** 把学期课程同步到系统日历，同一时间只执行一次同步或删除。 */
@SingleIn(AppScope::class)
@Inject
class TimetableCalendarRepository(
    gateway: PlatformFeature<SystemCalendarGateway>,
    private val exportSettings: TimetableExportSettingsRepository,
) {
    private val gateway = (gateway as? PlatformFeature.Available)?.api
    private val syncMutex = Mutex()

    /** 当前平台有没有系统日历。没有时，其余方法都不能调用。 */
    val isSupported: Boolean = this.gateway != null

    suspend fun checkAccess(): CalendarAccessState = requireGateway().checkAccess()

    suspend fun requestAccess(): CalendarAccessState = requireGateway().requestAccess()

    fun openAccessSettings() {
        requireGateway().openAccessSettings()
    }

    suspend fun listWritableCalendars(): List<DeviceCalendar> = requireGateway().listWritableCalendars()

    suspend fun queryTermSyncStatus(termId: String): SyncedCalendarStatus? =
        requireGateway().queryTermSyncStatus(termId)

    /** 将 [request] 中的学期课程幂等写入目标系统日历：若旧目标日历已不存在，自动切回应用自建课表日历。 */
    suspend fun syncTerm(request: CalendarSyncRequest): SyncedCalendarStatus = syncMutex.withLock {
        val gateway = requireGateway()
        try {
            val status = gateway.syncTerm(request)
            val fingerprint = calendarSyncFingerprint(
                termId = request.term.id,
                lessons = request.lessons,
                reminderMinutes = request.reminderMinutes,
            )
            exportSettings.update { settings ->
                settings.copy(
                    targetCalendarId = if (request.targetCalendarId != null &&
                        request.targetCalendarId != status.calendarId
                    ) {
                        null
                    } else {
                        settings.targetCalendarId
                    },
                    syncedTermFingerprints = settings.syncedTermFingerprints + (request.term.id to fingerprint),
                )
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
        val gateway = requireGateway()
        try {
            val deleted = gateway.removeTermEvents(termId)
            exportSettings.update { settings ->
                settings.copy(syncedTermFingerprints = settings.syncedTermFingerprints - termId)
            }
            deleted
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            log.e(cause) { "Failed to remove synced timetable events: $cause" }
            throw CalendarSyncException(cause)
        }
    }

    private fun requireGateway(): SystemCalendarGateway =
        checkNotNull(gateway) { "This platform has no system calendar" }
}
