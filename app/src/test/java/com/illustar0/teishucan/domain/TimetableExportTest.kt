package com.illustar0.teishucan.domain

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetableExportTest {
    private val wednesday = LocalDate(2026, 11, 25)
    private val thursday = LocalDate(2026, 11, 26)

    private fun entry(
        classId: Long,
        title: String,
        startPeriod: Int,
        periodSpan: Int,
        date: LocalDate = wednesday,
    ) = TimetableEntry(
        classId = classId,
        day = date.dayOfWeek,
        date = date,
        startPeriod = startPeriod,
        startTime = LocalTime(8 + startPeriod - 1, 0),
        endTime = LocalTime(8 + startPeriod + periodSpan - 1, 45),
        title = title,
        teacher = "Teacher",
        location = "R101",
        periodSpan = periodSpan,
    )

    private fun termOf(vararg entries: TimetableEntry) = TimetableTerm(
        id = "194",
        schoolYear = "2026-2027",
        number = "1",
        startDate = wednesday,
        endDate = thursday,
        weeks = listOf(
            TimetableWeek(
                number = 1,
                dates = listOf(wednesday, thursday),
                entries = entries.toList(),
            ),
        ),
        isLoaded = true,
    )

    @Test
    fun lessonsForExport_exactOverlap_keepsPinnedOrDefaultFirstAndRespectsToggle() {
        val first = entry(classId = 1, title = "Data Structures", startPeriod = 3, periodSpan = 2)
        val second = entry(classId = 2, title = "Computer Networks", startPeriod = 3, periodSpan = 2)
        val term = termOf(first, second)

        assertEquals(
            listOf(first),
            term.lessonsForExport(conflictChoices = emptyList(), onlyPinned = true),
        )
        assertEquals(
            listOf(second),
            term.lessonsForExport(
                conflictChoices = listOf(ConflictChoice(setOf(1L, 2L), frontClassId = 2L)),
                onlyPinned = true,
            ),
        )
        assertEquals(
            listOf(first, second),
            term.lessonsForExport(conflictChoices = emptyList(), onlyPinned = false),
        )
    }

    @Test
    fun lessonsForExport_partialOverlap_matchesGridCascadeDefaultAndPinnedOverride() {
        val longLab = entry(classId = 10, title = "Physics Lab", startPeriod = 1, periodSpan = 4)
        val shortElective = entry(classId = 11, title = "Policy Lecture", startPeriod = 3, periodSpan = 2)
        val term = termOf(shortElective, longLab)

        // 课表阶梯叠放默认把短课叠在前层；手动置顶长实验后则导出长实验。
        assertEquals(
            listOf(shortElective),
            term.lessonsForExport(conflictChoices = emptyList(), onlyPinned = true),
        )
        assertEquals(
            listOf(longLab),
            term.lessonsForExport(
                conflictChoices = listOf(ConflictChoice(setOf(10L, 11L), frontClassId = 10L)),
                onlyPinned = true,
            ),
        )
    }

    @Test
    fun lessonsForExport_bridgeConflictWhenShortCourseWins_retainsNonOverlappingMorningCourse() {
        val longLab = entry(classId = 20, title = "Full Morning Lab", startPeriod = 1, periodSpan = 4)
        val earlyLecture = entry(classId = 21, title = "Calculus", startPeriod = 1, periodSpan = 2)
        val lateLecture = entry(classId = 22, title = "Linear Algebra", startPeriod = 3, periodSpan = 2)
        val nextDayLecture = entry(classId = 23, title = "English", startPeriod = 1, periodSpan = 2, date = thursday)
        val term = termOf(longLab, earlyLecture, lateLecture, nextDayLecture)

        // 3–4 节短课胜出时只淘汰与它重叠的 1–4 节长实验，1–2 节高数与之不重叠应当保留。
        assertEquals(
            listOf(earlyLecture, lateLecture, nextDayLecture),
            term.lessonsForExport(conflictChoices = emptyList(), onlyPinned = true),
        )
        // 手动置顶 1–4 节长实验时，1–2 节与 3–4 节都与它重叠，全上午只留长实验。
        assertEquals(
            listOf(longLab, nextDayLecture),
            term.lessonsForExport(
                conflictChoices = listOf(ConflictChoice(setOf(20L, 21L, 22L), frontClassId = 20L)),
                onlyPinned = true,
            ),
        )
    }

    @Test
    fun resolvedCustomCalendarName_trimsAndFallsBackToDefaultWhenBlank() {
        assertEquals("時間割", TimetableExportSettings(customCalendarName = "   ").resolvedCustomCalendarName("時間割"))
        assertEquals("大三课表", TimetableExportSettings(customCalendarName = " 大三课表 ").resolvedCustomCalendarName("课表"))
    }
}
