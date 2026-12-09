package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.CalendarEventFormatting
import com.illustar0.teishucan.domain.ScheduleDayPart
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.calendarSyncFingerprint
import com.illustar0.teishucan.domain.isCalendarSyncOutdated
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class TimetableCalendarTest {
    private val sampleEntry = TimetableEntry(
        classId = 1001L,
        day = DayOfWeek.MONDAY,
        date = LocalDate(2026, 9, 7),
        startPeriod = 5,
        startTime = LocalTime(12, 0),
        endTime = LocalTime(13, 40),
        title = "医学导论",
        teacher = "张老师、李老师",
        location = " 南核心_102 ",
        periodSpan = 2,
    )

    @Test
    fun termEventUriPrefix_terminatesWithSlashSoPrefixDoesNotCrossMatchLongerTermId() {
        val term19Prefix = termEventUriPrefix("19")
        val term19Uri = buildTermEventUri("19", sampleEntry)
        val term194Uri = buildTermEventUri("194", sampleEntry)

        assertTrue(term19Uri.startsWith(term19Prefix))
        assertFalse(term194Uri.startsWith(term19Prefix))
    }

    @Test
    fun buildCalendarEventSpec_anchorsTimestampsAndIncludesStructuredFields() = runTest {
        val extraUnits = listOf(
            ScheduleUnit(5, "+1", ScheduleDayPart.Noon, LocalTime(12, 0), LocalTime(12, 45)),
            ScheduleUnit(6, "+2", ScheduleDayPart.Noon, LocalTime(12, 55), LocalTime(13, 40)),
        )
        val spec = buildCalendarEventSpec(
            termId = "194",
            units = extraUnits,
            entry = sampleEntry,
            formatting = CalendarEventFormatting(
                formatPeriod = { start, last -> if (start == last) "第 $start 节" else "第 $start–$last 节" },
                formatPeriodLine = { "节次：$it" },
                formatTeacherLine = { "教师：$it" },
                formatWeekLine = { "周次：第 $it 周" },
                termLine = "学期：2026–2027 学年第 1 学期",
                sourceLine = "来源：再见郑大",
            ),
            weekNumber = 3,
        )

        // 郑州时间 12:00–13:40 固定对应 UTC 04:00–05:40，不受设备本机时区影响。
        assertEquals(Instant.parse("2026-09-07T04:00:00Z").toEpochMilliseconds(), spec.startMillis)
        assertEquals(Instant.parse("2026-09-07T05:40:00Z").toEpochMilliseconds(), spec.endMillis)
        assertEquals("Asia/Shanghai", spec.timeZoneId)
        assertEquals("南核心_102", spec.location)
        assertEquals(
            """
            节次：第 +1–+2 节
            教师：张老师、李老师
            周次：第 3 周
            学期：2026–2027 学年第 1 学期
            来源：再见郑大
            """.trimIndent(),
            spec.description,
        )
    }

    @Test
    fun buildCalendarEventSpec_blankLocationAndTeacher_omitsBlankFields() = runTest {
        val bareEntry = sampleEntry.copy(teacher = "  ", location = "   ")
        val spec = buildCalendarEventSpec(
            termId = "194",
            units = emptyList(),
            entry = bareEntry,
            formatting = CalendarEventFormatting(
                formatPeriod = { start, last -> "第 $start–$last 节" },
            ),
        )

        assertNull(spec.location)
        assertEquals("第 5–6 节", spec.description)
    }

    @Test
    fun calendarSyncFingerprint_changesWhenLessonOrReminderChanges() {
        val base = calendarSyncFingerprint("194", listOf(sampleEntry), reminderMinutes = 15)
        val same = calendarSyncFingerprint("194", listOf(sampleEntry), reminderMinutes = 15)
        val movedRoom = calendarSyncFingerprint(
            "194",
            listOf(sampleEntry.copy(location = "南核心_205")),
            reminderMinutes = 15,
        )
        val changedReminder = calendarSyncFingerprint("194", listOf(sampleEntry), reminderMinutes = 30)

        assertEquals(base, same)
        assertNotEquals(base, movedRoom)
        assertNotEquals(base, changedReminder)
    }

    @Test
    fun isCalendarSyncOutdated_tracksRecordedFingerprintAndFallsBackToCountForLegacySyncs() {
        val synced = SyncedCalendarStatus(calendarId = "1", calendarName = "课表", eventCount = 2)
        assertFalse(isCalendarSyncOutdated(null, "a", "b", currentLessonCount = 2))
        assertFalse(isCalendarSyncOutdated(synced, "abc", "abc", currentLessonCount = 2))
        assertTrue(isCalendarSyncOutdated(synced, "abc", "def", currentLessonCount = 2))
        assertFalse(isCalendarSyncOutdated(synced, recordedFingerprint = null, "def", currentLessonCount = 2))
        assertTrue(isCalendarSyncOutdated(synced, recordedFingerprint = null, "def", currentLessonCount = 3))
    }
}
