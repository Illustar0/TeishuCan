package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

class ClassAgendaTest {
    private val thursday = LocalDate(2026, 12, 3)
    private val friday = LocalDate(2026, 12, 4)

    private val linearAlgebra = lesson(classId = 1, thursday, start = LocalTime(8, 0), end = LocalTime(9, 40))
    private val dataStructures = lesson(classId = 2, thursday, start = LocalTime(10, 10), end = LocalTime(11, 50))
    private val physics = lesson(classId = 3, thursday, start = LocalTime(14, 0), end = LocalTime(15, 40))
    private val probability = lesson(classId = 4, friday, start = LocalTime(8, 0), end = LocalTime(9, 40))

    @Test
    fun classAgendaAt_withoutTerms_isNotFetched() {
        val agenda = emptyList<TimetableTerm>().classAgendaAt(thursday.atTime(13, 20), emptyList())

        assertEquals(ClassAgenda.NotFetched(thursday), agenda)
    }

    @Test
    fun classAgendaAt_tomorrowInUnloadedTerm_isNotFetched() {
        val nextTerm = termWith(weekNumber = 1, dates = listOf(friday)).copy(id = "2", isLoaded = false)
        val terms = listOf(termWith(linearAlgebra, dates = listOf(thursday)), nextTerm)

        val agenda = terms.classAgendaAt(thursday.atTime(13, 20), emptyList())

        assertIs<ClassAgenda.NotFetched>(agenda)
    }

    @Test
    fun classAgendaAt_betweenClasses_focusesNextClassUntilItStarts() {
        val agenda = knownAgendaAt(thursday.atTime(13, 20), termWith(linearAlgebra, dataStructures, physics))

        assertSame(agenda.today, agenda.shownDay)
        assertEquals(
            listOf(LessonProgress.Finished, LessonProgress.Finished, LessonProgress.Upcoming),
            agenda.today.lessons.map { it.progress },
        )
        assertEquals(physics, agenda.today.focus?.entry)
        assertEquals(physics.startsAt, agenda.nextChangeAt)
    }

    @Test
    fun classAgendaAt_duringClass_focusesOngoingClassUntilItEnds() {
        val agenda = knownAgendaAt(thursday.atTime(10, 32), termWith(linearAlgebra, dataStructures, physics))

        assertEquals(AgendaLesson(dataStructures, LessonProgress.Ongoing), agenda.today.focus)
        assertEquals(AgendaLesson(physics, LessonProgress.Upcoming), agenda.today.next)
        assertSame(agenda.today, agenda.nextDay)
        assertEquals(listOf(dataStructures, physics), agenda.today.unfinished.map { it.entry })
        assertEquals(dataStructures.endsAt, agenda.nextChangeAt)
    }

    @Test
    fun classAgendaAt_duringTodaysLastClass_nextDayMovesOnToTomorrowWhileShownDayStaysToday() {
        val agenda = knownAgendaAt(thursday.atTime(14, 20), termWith(linearAlgebra, physics, probability))

        assertSame(agenda.today, agenda.shownDay)
        assertNull(agenda.today.next)
        assertSame(agenda.tomorrow, agenda.nextDay)
        assertEquals(AgendaLesson(probability, LessonProgress.Upcoming), agenda.tomorrow.next)
    }

    @Test
    fun markOf_targetingNextDuringClass_treatsOngoingClassAsFinished() {
        val evening = lesson(classId = 8, thursday, start = LocalTime(19, 0), end = LocalTime(20, 40), startPeriod = 9)
        val term = termWith(
            dataStructures.copy(startPeriod = 3),
            physics.copy(startPeriod = 5),
            evening,
        )

        val today = knownAgendaAt(thursday.atTime(10, 32), term).today

        assertEquals(
            listOf(
                PeriodMark.Free, PeriodMark.Free,
                PeriodMark.Finished, PeriodMark.Finished,
                PeriodMark.Focus, PeriodMark.Focus,
                PeriodMark.Free, PeriodMark.Free,
                PeriodMark.Later, PeriodMark.Later,
            ),
            (1..10).map { today.markOf(it, today.next) },
        )
    }

    @Test
    fun classAgendaAt_atStartTime_classIsOngoing() {
        val agenda = knownAgendaAt(dataStructures.startsAt, termWith(dataStructures))

        assertEquals(LessonProgress.Ongoing, agenda.today.focus?.progress)
    }

    @Test
    fun classAgendaAt_overlappingClassesWhereLaterOneEndsFirst_keepsEarlierOneUnfinished() {
        val longLab = lesson(classId = 5, thursday, start = LocalTime(8, 0), end = LocalTime(11, 50))
        val shortTalk = lesson(classId = 6, thursday, start = LocalTime(8, 55), end = LocalTime(9, 40))

        val agenda = knownAgendaAt(thursday.atTime(10, 0), termWith(longLab, shortTalk))

        assertEquals(listOf(longLab), agenda.today.unfinished.map { it.entry })
        assertEquals(longLab, agenda.today.focus?.entry)
    }

    @Test
    fun classAgendaAt_afterTodaysClasses_showsTomorrowUntilMidnight() {
        val agenda = knownAgendaAt(thursday.atTime(21, 10), termWith(linearAlgebra, physics, probability))

        assertSame(agenda.tomorrow, agenda.shownDay)
        assertEquals(AgendaLesson(probability, LessonProgress.Upcoming), agenda.tomorrow.focus)
        assertEquals(friday.atTime(0, 0), agenda.nextChangeAt)
    }

    @Test
    fun classAgendaAt_afterTodaysClassesWithNoneTomorrow_showsNoDay() {
        val agenda = knownAgendaAt(thursday.atTime(21, 10), termWith(linearAlgebra, physics))

        assertNull(agenda.shownDay)
        assertEquals(2, agenda.today.lessons.size)
    }

    @Test
    fun classAgendaAt_simultaneousClasses_keepsChosenClassAndMarksOnlyItsPeriods() {
        val longUnpinned = physics.copy(startPeriod = 5, periodSpan = 3)
        val shortPinned = lesson(
            classId = 7,
            thursday,
            start = LocalTime(14, 0),
            end = LocalTime(15, 40),
            startPeriod = 5,
            periodSpan = 2,
        )
        val choices = listOf(ConflictChoice(classIds = setOf(3, 7), frontClassId = 7))

        val agenda = listOf(termWith(longUnpinned, shortPinned)).classAgendaAt(thursday.atTime(13, 20), choices)
        val today = assertIs<ClassAgenda.Known>(agenda).today

        assertEquals(listOf(shortPinned), today.lessons.map { it.entry })
        assertEquals(
            listOf(PeriodMark.Focus, PeriodMark.Focus, PeriodMark.Free),
            (5..7).map { today.markOf(it, today.next) },
        )
    }

    @Test
    fun classAgendaAt_dayInTermWeek_reportsWeekNumber() {
        val agenda = knownAgendaAt(thursday.atTime(13, 20), termWith(physics, weekNumber = 13))

        assertEquals(13, agenda.weekNumber)
    }

    @Test
    fun classAgendaAt_dayOutsideEveryTerm_hasNoWeekAndNoClasses() {
        val winterBreak = LocalDate(2027, 1, 28)

        val agenda = knownAgendaAt(winterBreak.atTime(10, 0), termWith(physics))

        assertNull(agenda.weekNumber)
        assertNull(agenda.shownDay)
    }

    @Test
    fun markOf_betweenClasses_marksEachPeriodByItsClass() {
        val evening = lesson(classId = 8, thursday, start = LocalTime(19, 0), end = LocalTime(20, 40), startPeriod = 9)
        val term = termWith(linearAlgebra, physics.copy(startPeriod = 5), evening)

        val today = knownAgendaAt(thursday.atTime(13, 20), term).today

        assertEquals(
            listOf(
                PeriodMark.Finished, PeriodMark.Finished,
                PeriodMark.Free, PeriodMark.Free,
                PeriodMark.Focus, PeriodMark.Focus,
                PeriodMark.Free, PeriodMark.Free,
                PeriodMark.Later, PeriodMark.Later,
            ),
            (1..10).map(today::markOf),
        )
    }

    @Test
    fun markOf_tomorrow_marksItsFirstClassAsFocus() {
        val early = lesson(classId = 4, friday, start = LocalTime(8, 0), end = LocalTime(9, 40), startPeriod = 1)
        val late = lesson(classId = 9, friday, start = LocalTime(10, 10), end = LocalTime(11, 50), startPeriod = 3)

        val tomorrow = knownAgendaAt(thursday.atTime(21, 10), termWith(early, late)).tomorrow

        assertEquals(listOf(PeriodMark.Focus, PeriodMark.Later), listOf(tomorrow.markOf(1), tomorrow.markOf(3)))
    }

    @Test
    fun markOf_periodSharedByOverlappingClasses_followsEarlierClass() {
        val longLab = lesson(classId = 5, thursday, start = LocalTime(8, 0), end = LocalTime(11, 50), startPeriod = 1)
        val shortTalk = lesson(classId = 6, thursday, start = LocalTime(8, 55), end = LocalTime(9, 40), startPeriod = 2)

        val today = knownAgendaAt(thursday.atTime(10, 0), termWith(longLab, shortTalk)).today

        assertEquals(PeriodMark.Focus, today.markOf(2))
    }

    @Test
    fun markOf_afterEarlierOverlappingClassEnds_marksFocusedAndLaterClasses() {
        val finishedEarly = lesson(
            classId = 5,
            thursday,
            start = LocalTime(8, 0),
            end = LocalTime(9, 40),
            startPeriod = 1,
            periodSpan = 3,
        )
        val ongoingFocus = lesson(
            classId = 6,
            thursday,
            start = LocalTime(8, 55),
            end = LocalTime(10, 55),
            startPeriod = 2,
            periodSpan = 1,
        )
        val upcomingLater = lesson(
            classId = 7,
            thursday,
            start = LocalTime(10, 10),
            end = LocalTime(11, 50),
            startPeriod = 3,
            periodSpan = 2,
        )

        val today = knownAgendaAt(
            thursday.atTime(10, 0),
            termWith(finishedEarly, ongoingFocus, upcomingLater),
        ).today

        assertEquals(
            listOf(PeriodMark.Finished, PeriodMark.Focus, PeriodMark.Later, PeriodMark.Later),
            (1..4).map(today::markOf),
        )
    }

    @Test
    fun scheduledDayOn_returnsNullWhenTermUnloadedAndResolvesLoadedDay() {
        val unloaded = termWith(dates = listOf(friday)).copy(id = "2", isLoaded = false)
        val terms = listOf(termWith(physics, linearAlgebra, weekNumber = 13, dates = listOf(thursday)), unloaded)

        val resolved = checkNotNull(terms.scheduledDayOn(thursday, emptyList()))
        assertEquals(13, resolved.weekNumber)
        assertEquals(listOf(linearAlgebra, physics), resolved.entries)
        assertNull(terms.scheduledDayOn(friday, emptyList()))
    }

    private fun knownAgendaAt(now: LocalDateTime, term: TimetableTerm): ClassAgenda.Known =
        assertIs<ClassAgenda.Known>(listOf(term).classAgendaAt(now, emptyList()))

    private fun lesson(
        classId: Long,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        startPeriod: Int = 1,
        periodSpan: Int = 2,
    ) = TimetableEntry(
        classId = classId,
        day = date.dayOfWeek,
        date = date,
        startPeriod = startPeriod,
        startTime = start,
        endTime = end,
        title = "Course $classId",
        teacher = "",
        periodSpan = periodSpan,
    )

    private fun termWith(
        vararg entries: TimetableEntry,
        weekNumber: Int = 13,
        dates: List<LocalDate> = listOf(thursday, friday),
    ) = TimetableTerm(
        id = "1",
        schoolYear = "2026-2027",
        number = "1",
        startDate = dates.first(),
        endDate = dates.last(),
        weeks = listOf(TimetableWeek(number = weekNumber, dates = dates, entries = entries.toList())),
        isLoaded = true,
    )
}
