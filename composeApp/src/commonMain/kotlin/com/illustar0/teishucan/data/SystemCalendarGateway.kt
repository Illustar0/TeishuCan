package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.CalendarEventFormatting
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.labelOf
import kotlinx.datetime.toInstant

enum class CalendarAccessState {
    Granted,
    Promptable,
    DeniedInSettings,
}

class CalendarSyncException(cause: Throwable) : Exception(cause)

/** 访问系统日历的平台接口，提供日历权限管理与按学期的课程日程幂等同步。 */
interface SystemCalendarGateway {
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

/** 为单节课程组装写入系统日历的结构化字段，包含节次、教师、周次、学期与来源。 */
internal suspend fun buildCalendarEventSpec(
    termId: String,
    units: List<ScheduleUnit>,
    entry: TimetableEntry,
    formatting: CalendarEventFormatting,
    weekNumber: Int? = null,
): CalendarEventSpec {
    val startLabel = units.labelOf(entry.startPeriod)
    val lastLabel = units.labelOf(entry.lastPeriod)
    val periodText = formatting.formatPeriod(startLabel, lastLabel)
    val lines = buildList {
        add(formatting.formatPeriodLine(periodText))
        entry.teacher.trim().takeIf(String::isNotEmpty)?.let { add(formatting.formatTeacherLine(it)) }
        if (weekNumber != null) {
            formatting.formatWeekLine?.invoke(weekNumber)?.takeIf(String::isNotBlank)?.let(::add)
        }
        formatting.termLine?.takeIf(String::isNotBlank)?.let(::add)
        formatting.sourceLine?.takeIf(String::isNotBlank)?.let(::add)
    }
    return CalendarEventSpec(
        title = entry.title,
        location = entry.location?.trim()?.takeIf(String::isNotEmpty),
        description = lines.joinToString("\n"),
        startMillis = entry.startsAt.toInstant(CampusZone).toEpochMilliseconds(),
        endMillis = entry.endsAt.toInstant(CampusZone).toEpochMilliseconds(),
        timeZoneId = CampusZone.id,
        customAppUri = buildTermEventUri(termId, entry),
    )
}

/** 预先按日期建立周次索引，避免批量导入整学期课程时重复扫描所有周。 */
internal fun TimetableTerm.weekNumberByDate(): Map<kotlinx.datetime.LocalDate, Int> = buildMap {
    for (week in weeks) {
        for (date in week.dates) {
            put(date, week.number)
        }
    }
}
