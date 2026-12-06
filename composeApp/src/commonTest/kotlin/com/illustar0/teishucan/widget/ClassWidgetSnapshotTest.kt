package com.illustar0.teishucan.widget

import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.TimetableWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant

private const val CustomPrimaryLight = 0xFF7C4DFFL
private const val CustomPrimaryDark = 0xFFB388FFL

class ClassWidgetSnapshotTest {
    private val thursday = LocalDate(2026, 12, 3)
    private val friday = LocalDate(2026, 12, 4)

    @Test
    fun buildWidgetDays_withoutTerms_returnsEmptyListForNotFetchedState() {
        val days = buildWidgetDays(
            terms = emptyList(),
            conflictChoices = emptyList(),
            today = thursday,
            horizonDays = 3,
        )

        assertTrue(days.isEmpty())
    }

    @Test
    fun buildWidgetDays_resolvesConflictsSortsLessonsAndPreservesCampusTimestamps() {
        val unpinned = entry(1, thursday, LocalTime(14, 0), LocalTime(15, 40), startPeriod = 5, title = "大学物理B")
        val pinned = entry(
            classId = 2,
            date = thursday,
            start = LocalTime(14, 0),
            end = LocalTime(15, 40),
            startPeriod = 5,
            title = "数据结构实验",
            location = "  ",
        )
        val morning = entry(3, thursday, LocalTime(8, 0), LocalTime(9, 40), startPeriod = 1, title = "线性代数")
        val term = loadedTerm(
            weekNumber = 13,
            dates = listOf(thursday, friday),
            entries = listOf(unpinned, pinned, morning),
        )
        val conflicts = listOf(ConflictChoice(classIds = setOf(1, 2), frontClassId = 2))

        val days = buildWidgetDays(
            terms = listOf(term),
            conflictChoices = conflicts,
            today = thursday,
            horizonDays = 3,
        )

        assertEquals(listOf("2026-12-03", "2026-12-04", "2026-12-05"), days.map(WidgetDay::date))

        val day = days.first()
        assertEquals(13, day.weekNumber)
        assertEquals(
            listOf(WidgetPeriodRange(1, 4), WidgetPeriodRange(5, 8), WidgetPeriodRange(9, 10)),
            day.dayParts,
        )
        assertEquals(listOf("线性代数", "数据结构实验"), day.lessons.map(WidgetLesson::title))
        assertEquals("北1_302", day.lessons[0].location)
        assertNull(day.lessons[1].location)
        assertEquals(thursday.atTime(8, 0).toInstant(CampusZone).epochSeconds, day.lessons[0].startsAtEpochSeconds)
        assertEquals(thursday.atTime(9, 40).toInstant(CampusZone).epochSeconds, day.lessons[0].endsAtEpochSeconds)
        assertEquals("1", day.lessons[0].startPeriodLabel)
        assertEquals("2", day.lessons[0].endPeriodLabel)

        val breakDay = days[2]
        assertNull(breakDay.weekNumber)
        assertTrue(breakDay.lessons.isEmpty())
    }

    @Test
    fun buildWidgetDays_skipsDatesCoveredByUnloadedTerm() {
        val loaded = loadedTerm(id = "1", dates = listOf(thursday), entries = emptyList())
        val unloaded = loadedTerm(id = "2", dates = listOf(friday), entries = emptyList(), isLoaded = false)

        val days = buildWidgetDays(
            terms = listOf(loaded, unloaded),
            conflictChoices = emptyList(),
            today = thursday,
            horizonDays = 2,
        )

        assertEquals(listOf("2026-12-03"), days.map(WidgetDay::date))
    }

    @Test
    fun defaultWidgetPalette_respectsThemeModes() {
        val system = defaultWidgetPalette(ThemeMode.System)
        val forcedDark = defaultWidgetPalette(ThemeMode.Dark)
        val forcedLight = defaultWidgetPalette(ThemeMode.Light)

        assertNotEquals(system.surface.light, system.surface.dark)
        assertEquals(forcedDark.surface.light, forcedDark.surface.dark)
        assertEquals(system.surface.dark, forcedDark.surface.light)
        assertEquals(forcedLight.surface.light, forcedLight.surface.dark)
        assertEquals(system.surface.light, forcedLight.surface.dark)
    }

    @Test
    fun resolveWidgetPalette_preservesCachedMonetPaletteBeforeUiComposes() {
        val defaultSystem = defaultWidgetPalette(ThemeMode.System)
        val cachedMonet = defaultSystem.copy(
            primary = WidgetDynamicColor(light = CustomPrimaryLight, dark = CustomPrimaryDark),
        )
        val updatedMonet = defaultSystem.copy(
            primary = WidgetDynamicColor(light = CustomPrimaryDark, dark = CustomPrimaryLight),
        )
        val monetSettings = ThemeSettings(mode = ThemeMode.System, isMonetEnabled = true)
        val staticSettings = ThemeSettings(mode = ThemeMode.System, isMonetEnabled = false)

        assertEquals(
            cachedMonet,
            resolveWidgetPalette(monetSettings, customPalette = null, cachedPalette = cachedMonet),
        )
        assertEquals(
            updatedMonet,
            resolveWidgetPalette(monetSettings, customPalette = updatedMonet, cachedPalette = cachedMonet),
        )
        assertEquals(
            defaultSystem,
            resolveWidgetPalette(monetSettings, customPalette = null, cachedPalette = null),
        )
        assertEquals(
            defaultSystem,
            resolveWidgetPalette(staticSettings, customPalette = updatedMonet, cachedPalette = cachedMonet),
        )
    }

    @Test
    fun snapshotJson_roundTripsAndRejectsIncompatibleOrMalformedPayload() {
        val term = loadedTerm(
            dates = listOf(thursday),
            entries = listOf(entry(classId = 1, date = thursday, start = LocalTime(10, 10), end = LocalTime(11, 50))),
        )
        val original = ClassWidgetSnapshot(
            isSignedOut = false,
            languageTag = "zh-Hans",
            colors = defaultWidgetPalette(ThemeMode.System),
            days = buildWidgetDays(listOf(term), emptyList(), thursday, horizonDays = 2),
        )

        val encoded = WidgetSnapshotJson.encodeToString(original)
        assertEquals(original, decodeWidgetSnapshotOrNull(encoded))
        assertNull(decodeWidgetSnapshotOrNull(encoded.replace("\"version\":1", "\"version\":99")))
        assertNull(decodeWidgetSnapshotOrNull("not-json"))
    }

    private fun loadedTerm(
        id: String = "1",
        weekNumber: Int = 13,
        dates: List<LocalDate>,
        entries: List<TimetableEntry>,
        isLoaded: Boolean = true,
    ) = TimetableTerm(
        id = id,
        schoolYear = "2026-2027",
        number = "1",
        startDate = dates.first(),
        endDate = dates.last(),
        weeks = listOf(TimetableWeek(number = weekNumber, dates = dates, entries = entries)),
        units = DefaultScheduleUnits,
        isLoaded = isLoaded,
    )

    private fun entry(
        classId: Long,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        startPeriod: Int = 3,
        periodSpan: Int = 2,
        title: String = "数据结构",
        location: String? = "北1_302",
    ) = TimetableEntry(
        classId = classId,
        day = date.dayOfWeek,
        date = date,
        startPeriod = startPeriod,
        startTime = start,
        endTime = end,
        title = title,
        teacher = "",
        location = location,
        periodSpan = periodSpan,
    )
}
