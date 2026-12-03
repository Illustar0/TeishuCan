package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.labelOf
import kotlinx.datetime.toInstant

enum class CalendarAccessState {
    Granted,
    Promptable,
    DeniedInSettings,
    Unsupported,
}

class CalendarSyncException(cause: Throwable) : Exception(cause)

/**
 * 系统原生生日历读写接缝：统一封装权限探测、授权弹窗、设置页跳转、可写日历枚举与按学期幂等同步。
 */
interface SystemCalendarGateway {
    val isSupported: Boolean

    suspend fun checkAccess(): CalendarAccessState

    suspend fun requestAccess(): CalendarAccessState

    fun openAccessSettings()

    suspend fun listWritableCalendars(): List<DeviceCalendar>

    suspend fun queryTermSyncStatus(termId: String): SyncedCalendarStatus?

    suspend fun syncTerm(request: CalendarSyncRequest): SyncedCalendarStatus

    suspend fun removeTermEvents(termId: String): Int
}

internal data class CalendarEventSpec(
    val title: String,
    val location: String?,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val timeZoneId: String,
    val customAppUri: String,
)

/** 以斜杠结尾固定学期边界，避免学期 `"19"` 的前缀误匹配 `"194"`。 */
internal fun termEventUriPrefix(termId: String): String = "teishucan://timetable/term/$termId/"

internal fun buildTermEventUri(termId: String, entry: TimetableEntry): String =
    "${termEventUriPrefix(termId)}class/${entry.classId}/start/${entry.startsAt}"

internal suspend fun buildCalendarEventSpec(
    termId: String,
    units: List<ScheduleUnit>,
    entry: TimetableEntry,
    formatPeriod: suspend (startLabel: String, lastLabel: String) -> String,
): CalendarEventSpec {
    val startLabel = units.labelOf(entry.startPeriod)
    val lastLabel = units.labelOf(entry.lastPeriod)
    val periodLine = formatPeriod(startLabel, lastLabel)
    val description = if (entry.teacher.isNotBlank()) {
        "$periodLine\n${entry.teacher}"
    } else {
        periodLine
    }
    return CalendarEventSpec(
        title = entry.title,
        location = entry.location?.trim()?.takeIf(String::isNotEmpty),
        description = description,
        startMillis = entry.startsAt.toInstant(CampusZone).toEpochMilliseconds(),
        endMillis = entry.endsAt.toInstant(CampusZone).toEpochMilliseconds(),
        timeZoneId = CampusZone.id,
        customAppUri = buildTermEventUri(termId, entry),
    )
}
