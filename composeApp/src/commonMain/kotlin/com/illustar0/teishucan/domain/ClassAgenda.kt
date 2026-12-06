package com.illustar0.teishucan.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** 一节课在某一刻的进度。 */
enum class LessonProgress {
    Finished,
    Ongoing,
    Upcoming,
}

/** 一节课 [entry] 与它在某一刻的进度 [progress]。 */
data class AgendaLesson(val entry: TimetableEntry, val progress: LessonProgress)

/** 节次条上一节的样子。 */
enum class PeriodMark {
    /** 这一节没有课。 */
    Free,

    /** 这一节的课已经上完。 */
    Finished,

    /** 这一节属于当前突出显示的那节课。 */
    Focus,

    /** 这一节属于之后要上的其他课。 */
    Later,
}

/**
 * [date] 这一天的课 [lessons]，按开始时刻排列，同时开始的冲突课只留一门。
 * [units] 是这天所在学期的作息表，用来划分时段、取节次的短名。
 */
data class AgendaDay(
    val date: LocalDate,
    val lessons: List<AgendaLesson>,
    val units: List<ScheduleUnit>,
) {
    /** 还没上完的课，包括正在上的。时段重叠的冲突课可能先开始的后下课，所以不能只数前面几节。 */
    val unfinished: List<AgendaLesson>
        get() = lessons.filter { it.progress != LessonProgress.Finished }

    /** 正在上或接下来要上的第一节课；这天的课都上完了或者没有课时为 null。 */
    val focus: AgendaLesson?
        get() = unfinished.firstOrNull()

    /** 接下来还没开始的第一节课；这天剩下的课都已经开始或者没有课时为 null。 */
    val next: AgendaLesson?
        get() = lessons.firstOrNull { it.progress == LessonProgress.Upcoming }

    /** 节次条按时段分出的各段节次，有课排得比作息表更晚时，最后一段延伸到那一节。 */
    val dayParts: List<IntRange>
        get() = dayPartsThrough(lessons.maxOfOrNull { it.entry.lastPeriod } ?: 0, units)

    /**
     * 第 [period] 节在节次条上的样子，突出显示 [target] 这节课。
     * 几门课占了同一节时，先看 [target]，再看它之后要上的课，已经上完或已经开始的课排最后。
     */
    fun markOf(period: Int, target: AgendaLesson? = focus): PeriodMark {
        if (target != null && period in target.entry) return PeriodMark.Focus
        val includesOngoing = target?.progress == LessonProgress.Ongoing
        val isLater = lessons.any { lesson ->
            period in lesson.entry && (
                lesson.progress == LessonProgress.Upcoming ||
                    (includesOngoing && lesson.progress == LessonProgress.Ongoing)
                )
        }
        return when {
            isLater -> PeriodMark.Later
            lessons.any { period in it.entry } -> PeriodMark.Finished
            else -> PeriodMark.Free
        }
    }
}

/** 某一刻今天和明天的课，桌面小组件据此展示。 */
sealed interface ClassAgenda {
    /** 这一刻所在的日期，也就是今天。 */
    val date: LocalDate

    /** 时间往后走、内容会变的最早时刻：今天某节课开始或下课时；今天之后没有这样的时刻就是明天零点。 */
    val nextChangeAt: LocalDateTime

    /** 课程还没加载，不知道今明两天有没有课。 */
    data class NotFetched(override val date: LocalDate) : ClassAgenda {
        override val nextChangeAt: LocalDateTime
            get() = date.plus(1, DateTimeUnit.DAY).atTime(0, 0)
    }

    /** [today] 和 [tomorrow] 两天的课；[weekNumber] 是今天所在的教学周，假期里为 null。 */
    data class Known(
        val today: AgendaDay,
        val tomorrow: AgendaDay,
        val weekNumber: Int?,
    ) : ClassAgenda {
        override val date: LocalDate
            get() = today.date

        override val nextChangeAt: LocalDateTime
            get() = today.lessons
                .mapNotNull { lesson ->
                    when (lesson.progress) {
                        LessonProgress.Upcoming -> lesson.entry.startsAt
                        LessonProgress.Ongoing -> lesson.entry.endsAt
                        LessonProgress.Finished -> null
                    }
                }
                .minOrNull() ?: tomorrow.date.atTime(0, 0)

        /** 要展示的那一天：今天还有没上完的课时是今天，否则是明天；明天也没有课时为 null。 */
        val shownDay: AgendaDay?
            get() = listOf(today, tomorrow).firstOrNull { it.focus != null }

        /** 下一节还没开始的课所在的那一天：今天还有没开始的课时是今天，否则是明天；都没有时为 null。 */
        val nextDay: AgendaDay?
            get() = listOf(today, tomorrow).firstOrNull { it.next != null }
    }
}

/**
 * 已知课表里 [date] 这一天的安排：[entries] 按开始时刻排列，同时开始的冲突课只留一门；
 * [weekNumber] 是这天所在的教学周，假期里为 `null`。所在学期尚未加载时返回 `null`。
 */
internal data class ScheduledDay(
    val date: LocalDate,
    val weekNumber: Int?,
    val entries: List<TimetableEntry>,
    val units: List<ScheduleUnit>,
) {
    val dayParts: List<IntRange>
        get() = dayPartsThrough(entries.maxOfOrNull(TimetableEntry::lastPeriod) ?: 0, units)

    fun toAgendaDayAt(now: LocalDateTime): AgendaDay = AgendaDay(
        date = date,
        lessons = entries.map { AgendaLesson(it, it.progressAt(now)) },
        units = units,
    )
}

internal fun List<TimetableTerm>.scheduledDayOn(
    date: LocalDate,
    conflictChoices: List<ConflictChoice>,
): ScheduledDay? {
    val loaded = loadedTermsCovering(setOf(date)) ?: return null
    return loaded.loadedDayOn(date, conflictChoices)
}

/**
 * 这些学期在 [now] 这一刻今天和明天的课，几门课同时开始时只留一门：
 * 用户在 [conflictChoices] 里置顶的那门，没有置顶就取教务数据里排在前面的那门。
 */
fun List<TimetableTerm>.classAgendaAt(now: LocalDateTime, conflictChoices: List<ConflictChoice>): ClassAgenda {
    val today = now.date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    val terms = loadedTermsCovering(setOf(today, tomorrow)) ?: return ClassAgenda.NotFetched(today)
    val todaySchedule = terms.loadedDayOn(today, conflictChoices)
    val tomorrowSchedule = terms.loadedDayOn(tomorrow, conflictChoices)
    return ClassAgenda.Known(
        today = todaySchedule.toAgendaDayAt(now),
        tomorrow = tomorrowSchedule.toAgendaDayAt(now),
        weekNumber = todaySchedule.weekNumber,
    )
}

private fun List<TimetableTerm>.loadedDayOn(
    date: LocalDate,
    conflictChoices: List<ConflictChoice>,
): ScheduledDay {
    val entries = flatMap { term -> term.weeks.flatMap { it.entries } }
        .filter { it.date == date }
        .frontOfEachStart(conflictChoices)
        .sortedBy { it.startsAt }
    val units = find { term -> term.weeks.any { date in it.dates } }?.units.orEmpty()
    val weekNumber = firstNotNullOfOrNull { term -> term.weeks.find { date in it.dates }?.number }
    return ScheduledDay(date = date, weekNumber = weekNumber, entries = entries, units = units)
}

private operator fun TimetableEntry.contains(period: Int): Boolean = period in startPeriod..lastPeriod

private fun TimetableEntry.progressAt(now: LocalDateTime): LessonProgress = when {
    now >= endsAt -> LessonProgress.Finished
    now >= startsAt -> LessonProgress.Ongoing
    else -> LessonProgress.Upcoming
}
