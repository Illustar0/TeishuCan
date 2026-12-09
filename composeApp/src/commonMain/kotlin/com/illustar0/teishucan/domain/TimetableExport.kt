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
    val syncedTermFingerprints: Map<String, String> = emptyMap(),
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

/** 系统日历日程描述中各字段的本地化格式，兼顾人眼阅读与系统助手解析。 */
data class CalendarEventFormatting(
    val formatPeriod: suspend (startLabel: String, lastLabel: String) -> String,
    val formatPeriodLine: (String) -> String = { it },
    val formatTeacherLine: (String) -> String = { it },
    val formatWeekLine: (suspend (weekNumber: Int) -> String)? = null,
    val termLine: String? = null,
    val sourceLine: String? = null,
)

data class CalendarSyncRequest(
    val term: TimetableTerm,
    val lessons: List<TimetableEntry>,
    val targetCalendarId: String?,
    val customCalendarName: String,
    val customCalendarColor: SeedColor,
    val reminderMinutes: Int?,
    val formatting: CalendarEventFormatting,
)

private const val FnvOffsetBasis64 = -3750763034362895579L // 0xcbf29ce484222325
private const val FnvPrime64 = 1099511628211L
private const val HexWidth64 = 16
private const val HexRadix = 16

/**
 * 为一次系统日历同步计算稳定的内容指纹，用于识别课表变更、冲突置顶调整或提醒设置变动。
 */
fun calendarSyncFingerprint(
    termId: String,
    lessons: List<TimetableEntry>,
    reminderMinutes: Int?,
): String {
    var hash = FnvOffsetBasis64
    fun mix(text: String) {
        for (ch in text) {
            hash = hash xor ch.code.toLong()
            hash *= FnvPrime64
        }
        hash = hash xor '\u001F'.code.toLong()
        hash *= FnvPrime64
    }
    mix(termId)
    mix(reminderMinutes?.toString().orEmpty())
    for (lesson in lessons) {
        mix(lesson.classId.toString())
        mix(lesson.date.toString())
        mix(lesson.startTime.toString())
        mix(lesson.endTime.toString())
        mix(lesson.startPeriod.toString())
        mix(lesson.periodSpan.toString())
        mix(lesson.title)
        mix(lesson.teacher.trim())
        mix(lesson.location?.trim().orEmpty())
    }
    return hash.toULong().toString(HexRadix).padStart(HexWidth64, '0')
}

/**
 * 判断已同步到系统日历的学期日程是否已落后于当前课表或导出设置。
 *
 * 兼容旧版本升级：尚未记录过指纹时，仅在日程节数与当前待导出节数不一致时提示更新。
 */
fun isCalendarSyncOutdated(
    syncedStatus: SyncedCalendarStatus?,
    recordedFingerprint: String?,
    currentFingerprint: String?,
    currentLessonCount: Int,
): Boolean {
    if (syncedStatus == null || currentFingerprint == null) return false
    return if (recordedFingerprint != null) {
        recordedFingerprint != currentFingerprint
    } else {
        syncedStatus.eventCount != currentLessonCount
    }
}
