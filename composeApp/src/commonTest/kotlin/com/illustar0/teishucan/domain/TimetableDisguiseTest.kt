package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

class TimetableDisguiseTest {
    private val week1Start = LocalDate(2026, 9, 7)
    private val week2Start = LocalDate(2026, 9, 14)

    private val loadedEmptyTerm = TimetableTerm(
        id = "2026-2027-1",
        schoolYear = "2026-2027",
        number = "1",
        startDate = week1Start,
        endDate = LocalDate(2026, 9, 20),
        weeks = listOf(
            TimetableWeek(
                number = 1,
                dates = (0 until 7).map { offset -> week1Start.plus(offset, DateTimeUnit.DAY) },
            ),
            TimetableWeek(
                number = 2,
                dates = (0 until 7).map { offset -> week2Start.plus(offset, DateTimeUnit.DAY) },
            ),
        ),
        units = DefaultScheduleUnits,
        isLoaded = true,
    )

    @Test
    fun randomized_disabledOrUnloaded_returnsOriginalTerm() {
        val unloadedTerm = loadedEmptyTerm.copy(isLoaded = false)

        assertSame(
            loadedEmptyTerm,
            loadedEmptyTerm.randomized(TimetableDisguise(PrivacyMask.None, seed = 7L), isChinese = true),
        )
        assertSame(
            unloadedTerm,
            unloadedTerm.randomized(TimetableDisguise(PrivacyMask.Rover, seed = 7L), isChinese = true),
        )
    }

    @Test
    fun randomized_sameSeedAndMask_isDeterministicWhileDifferentSeedVaries() {
        val disguiseA = TimetableDisguise(mask = PrivacyMask.Rover, seed = 1024L)
        val disguiseB = TimetableDisguise(mask = PrivacyMask.Rover, seed = 2048L)

        val first = loadedEmptyTerm.randomized(disguiseA, isChinese = true)
        val second = loadedEmptyTerm.randomized(disguiseA, isChinese = true)
        val varied = loadedEmptyTerm.randomized(disguiseB, isChinese = true)

        assertEquals(first, second)
        assertNotEquals(first, varied)
    }

    @Test
    fun randomized_allActivePresets_generateNonOverlappingValidEntriesInBothLanguages() {
        val activeMasks = PrivacyMask.entries.filter(PrivacyMask::isEnabled)

        for (mask in activeMasks) {
            for (isChinese in listOf(true, false)) {
                val term = loadedEmptyTerm.randomized(
                    disguise = TimetableDisguise(mask = mask, seed = 20261212L),
                    isChinese = isChinese,
                )
                assertValidDisguisedTerm(term, mask)
            }
        }
    }

    private fun assertValidDisguisedTerm(term: TimetableTerm, mask: PrivacyMask) {
        val unitByIndex = DefaultScheduleUnits.associateBy(ScheduleUnit::index)
        for (week in term.weeks) {
            assertTrue(week.entries.isNotEmpty(), "Expected lessons in week ${week.number} for $mask")
            val weekDates = week.dates.toSet()
            for (entry in week.entries) {
                assertTrue(entry.date in weekDates)
                assertEquals(entry.date.dayOfWeek, entry.day)
                assertEquals(unitByIndex.getValue(entry.startPeriod).startTime, entry.startTime)
                assertEquals(unitByIndex.getValue(entry.lastPeriod).endTime, entry.endTime)
                assertTrue(entry.title.isNotBlank())
                assertTrue(entry.teacher.isNotBlank())
                assertTrue(!entry.location.isNullOrBlank())
            }
            assertNoOverlappingPeriods(week.entries, mask)
        }
    }

    private fun assertNoOverlappingPeriods(entries: List<TimetableEntry>, mask: PrivacyMask) {
        entries.groupBy(TimetableEntry::date).values.forEach { dayEntries ->
            val occupiedPeriods = mutableSetOf<Int>()
            for (entry in dayEntries) {
                for (period in entry.startPeriod..entry.lastPeriod) {
                    assertTrue(
                        occupiedPeriods.add(period),
                        "Overlapping period $period on ${entry.date} for $mask",
                    )
                }
            }
        }
    }

    @Test
    fun randomizedClassAgendaAt_matchesRandomizedTermOnSameDays() {
        val realEntry = TimetableEntry(
            classId = 1L,
            day = DayOfWeek.MONDAY,
            date = week1Start,
            startPeriod = 1,
            startTime = LocalTime(8, 0),
            endTime = LocalTime(9, 40),
            title = "高等数学",
            teacher = "张教授",
            location = "北一 101",
            periodSpan = 2,
        )
        val realTerm = loadedEmptyTerm.copy(
            weeks = listOf(
                loadedEmptyTerm.weeks[0].copy(entries = listOf(realEntry)),
                loadedEmptyTerm.weeks[1],
            ),
        )
        val disguise = TimetableDisguise(mask = PrivacyMask.Captain, seed = 777L)
        val now = LocalDateTime(2026, 9, 7, 7, 30)

        val agenda = listOf(realTerm).randomizedClassAgendaAt(now = now, disguise = disguise, isChinese = true)
        val expectedAgenda = listOf(realTerm.randomized(disguise, isChinese = true))
            .classAgendaAt(now, conflictChoices = emptyList())

        val known = assertIs<ClassAgenda.Known>(agenda)
        assertEquals(expectedAgenda, known)
        assertTrue(known.today.lessons.none { it.entry.title == "高等数学" })
    }
}
