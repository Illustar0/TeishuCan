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

    /** 这一节属于 [AgendaDay.focus] 那节课。 */
    Focus,

    /** 这一节的课还没上完，但不是 [AgendaDay.focus]。 */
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

    /** 节次条按时段分出的各段节次，有课排得比作息表更晚时，最后一段延伸到那一节。 */
    val dayParts: List<IntRange>
        get() = dayPartsThrough(lessons.maxOfOrNull { it.entry.lastPeriod } ?: 0, units)

    /** 第 [period] 节在节次条上的样子。几门课占了同一节时，先看 [focus]，再看其他还没上完的课。 */
    fun markOf(period: Int): PeriodMark = when {
        focus?.let { period in it.entry } == true -> PeriodMark.Focus
        unfinished.any { period in it.entry } -> PeriodMark.Later
        lessons.any { period in it.entry } -> PeriodMark.Finished
        else -> PeriodMark.Free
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
            get() = when {
                today.focus != null -> today
                tomorrow.lessons.isNotEmpty() -> tomorrow
                else -> null
            }
    }
}

/**
 * 这些学期在 [now] 这一刻今天和明天的课，几门课同时开始时只留一门：
 * 用户在 [conflictChoices] 里置顶的那门，没有置顶就取教务数据里排在前面的那门。
 */
fun List<TimetableTerm>.classAgendaAt(now: LocalDateTime, conflictChoices: List<ConflictChoice>): ClassAgenda {
    val today = now.date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    val terms = loadedTermsCovering(setOf(today, tomorrow)) ?: return ClassAgenda.NotFetched(today)

    fun dayOf(date: LocalDate): AgendaDay {
        val lessons = terms
            .flatMap { term -> term.weeks.flatMap { it.entries } }
            .filter { it.date == date }
            .frontOfEachStart(conflictChoices)
            .sortedBy { it.startsAt }
            .map { AgendaLesson(it, it.progressAt(now)) }
        val units = terms.find { term -> term.weeks.any { date in it.dates } }?.units.orEmpty()
        return AgendaDay(date, lessons, units)
    }

    return ClassAgenda.Known(
        today = dayOf(today),
        tomorrow = dayOf(tomorrow),
        weekNumber = terms.firstNotNullOfOrNull { term -> term.weeks.find { today in it.dates }?.number },
    )
}

private operator fun TimetableEntry.contains(period: Int): Boolean = period in startPeriod..lastPeriod

private fun TimetableEntry.progressAt(now: LocalDateTime): LessonProgress = when {
    now >= endsAt -> LessonProgress.Finished
    now >= startsAt -> LessonProgress.Ongoing
    else -> LessonProgress.Upcoming
}
