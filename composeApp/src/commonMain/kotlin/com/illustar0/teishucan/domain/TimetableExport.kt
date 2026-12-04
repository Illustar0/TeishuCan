package com.illustar0.teishucan.domain

import kotlinx.serialization.Serializable

/** 导入系统日历或导出 `.ics` 时的课前提醒提前时长。 */
@Serializable
enum class TimetableExportReminder(val minutes: Int?) {
    None(null),
    Minutes10(10),
    Minutes15(15),
    Minutes30(30),
}

/**
 * 课表日历同步与导出的本机偏好。
 *
 * [targetCalendarId] 为 null 时使用应用创建的独立本地日历（自定义日历）；
 * [customCalendarName] 为空白时回退为当前语言下的默认课表名称。
 */
@Serializable
data class TimetableExportSettings(
    val targetCalendarId: String? = null,
    val customCalendarName: String = "",
    val customCalendarColor: SeedColor = SeedColor.Blue,
    val reminder: TimetableExportReminder = TimetableExportReminder.Minutes15,
    val onlyPinned: Boolean = true,
) {
    fun resolvedCustomCalendarName(defaultName: String): String =
        customCalendarName.trim().ifEmpty { defaultName }
}

/** 设备上可供写入课程日程的系统日历账户条目。 */
data class DeviceCalendar(
    val id: String,
    val displayName: String,
    val accountName: String,
)

/** 当前学期在系统日历中已导入日程的状态快照。 */
data class SyncedCalendarStatus(
    val calendarId: String,
    val calendarName: String,
    val eventCount: Int,
)

/** 一次课表导入/更新系统日历所需的完整参数。 */
data class CalendarSyncRequest(
    val term: TimetableTerm,
    val lessons: List<TimetableEntry>,
    val targetCalendarId: String?,
    val customCalendarName: String,
    val customCalendarColor: SeedColor,
    val reminderMinutes: Int?,
    val formatPeriod: suspend (startLabel: String, lastLabel: String) -> String,
)
