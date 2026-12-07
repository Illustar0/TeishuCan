package com.illustar0.teishucan.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable

/** 上课提醒的默认提前时长。 */
val ClassReminderLead: Duration = 30.minutes

/** 上课前多久进入在路上、即将上课的阶段：这时学生多半已经出发去教室。 */
val ClassImminentLead: Duration = 15.minutes

/** 用户可选的上课提醒提前时长。 */
enum class ClassReminderLeadTime(val minutes: Int) {
    Minutes15(15),
    Minutes30(30),
    Minutes45(45),
    Minutes60(60);

    val duration: Duration
        get() = minutes.minutes
}

/** 教学班 [classId] 在 [startsAt]（校园时区）开始的那一次课。 */
@Serializable
data class ClassOccurrenceId(val classId: Long, val startsAt: LocalDateTime) {
    /** 这次课在持久集合与平台系统提醒里的稳定标识。 */
    val tag: String
        get() = "$classId@$startsAt"

    companion object {
        /** 由 [tag] 还原出是哪次课；不是这种格式时返回 null。 */
        fun fromTagOrNull(tag: String): ClassOccurrenceId? {
            val classId = tag.substringBefore('@').toLongOrNull() ?: return null
            val startsAt = LocalDateTime.Formats.ISO.parseOrNull(tag.substringAfter('@', "")) ?: return null
            return ClassOccurrenceId(classId, startsAt)
        }
    }
}

/** [entry] 这一次课实际的开始时刻 [startsAt] 与结束时刻 [endsAt]。 */
data class ClassOccurrence(val entry: TimetableEntry, val startsAt: Instant, val endsAt: Instant) {
    val id: ClassOccurrenceId
        get() = ClassOccurrenceId(entry.classId, entry.startsAt)
}

/** 这次课的提醒从上课前 [lead] 开始，到下课为止。 */
fun ClassOccurrence.reminderWindow(lead: Duration): OpenEndRange<Instant> = (startsAt - lead)..<endsAt

/** 一次课的提醒所处的阶段，按时间先后排列。 */
enum class ClassReminderStage {
    /** 上课前提前时长（大于 [ClassImminentLead] 时）至上课前 15 分钟：准备出发。 */
    Upcoming,

    /** 上课前 15 分钟内：即将上课。 */
    Imminent,

    /** 上课后至下课前：正在上课。 */
    Started,
}

data class ClassReminder(val occurrence: ClassOccurrence, val stage: ClassReminderStage)

/**
 * 某一时刻要显示的 [reminders]，以及之后最早有提醒出现、换阶段或消失的时刻 [nextChangeAt]。
 * 之后再也没有课时 [nextChangeAt] 为 null。
 */
data class ClassReminderSchedule(val reminders: List<ClassReminder>, val nextChangeAt: Instant?)

/**
 * 这些学期里每一次已知的课，课程时刻按 [zone] 换算。
 *
 * 几门课同时开始时只留一门：用户在 [conflictChoices] 里置顶的那门，没有置顶就取教务数据里排在前面的那门，
 * 与首页的下一节课一致。开始时刻不同的冲突课程各自保留。
 */
fun List<TimetableTerm>.classOccurrences(
    conflictChoices: List<ConflictChoice>,
    zone: TimeZone,
): List<ClassOccurrence> =
    flatMap { term -> term.weeks.flatMap { it.entries } }
        .frontOfEachStart(conflictChoices)
        .map { ClassOccurrence(it, it.startsAt.toInstant(zone), it.endsAt.toInstant(zone)) }

/** 这些课在 [now] 要显示的提醒。一次课从上课前 [lead] 起提醒到下课，几次课的提醒可以同时显示。 */
fun List<ClassOccurrence>.remindersAt(
    now: Instant,
    lead: Duration = ClassReminderLead,
): ClassReminderSchedule {
    require(lead >= ClassImminentLead) { "Reminder lead ($lead) must be at least $ClassImminentLead" }
    val reminders = mapNotNull { occurrence ->
        occurrence.stageAt(now, lead)?.let { stage -> ClassReminder(occurrence, stage) }
    }
    val nextChangeAt = asSequence()
        .flatMap { it.stageBoundaries(lead) }
        .filter { it > now }
        .minOrNull()
    return ClassReminderSchedule(reminders, nextChangeAt)
}

private fun ClassOccurrence.stageAt(now: Instant, lead: Duration): ClassReminderStage? = when {
    now !in reminderWindow(lead) -> null
    now < startsAt - ClassImminentLead -> ClassReminderStage.Upcoming
    now < startsAt -> ClassReminderStage.Imminent
    else -> ClassReminderStage.Started
}

/** 提醒出现、每次换阶段和消失的时刻，与 [stageAt] 的分界一一对应。 */
private fun ClassOccurrence.stageBoundaries(lead: Duration): Sequence<Instant> {
    val window = reminderWindow(lead)
    return sequenceOf(window.start, startsAt - ClassImminentLead, startsAt, window.endExclusive).distinct()
}
