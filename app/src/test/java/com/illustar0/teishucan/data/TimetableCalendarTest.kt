package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.ScheduleDayPart
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.TimetableEntry
import java.util.TimeZone
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun buildCalendarEventSpec_anchorsTimestampsToCampusZoneEvenWhenDeviceIsInTokyo() {
        val previousDefault = TimeZone.getDefault()
        val extraUnits = listOf(
            ScheduleUnit(5, "+1", ScheduleDayPart.Noon, LocalTime(12, 0), LocalTime(12, 45)),
            ScheduleUnit(6, "+2", ScheduleDayPart.Noon, LocalTime(12, 55), LocalTime(13, 40)),
        )
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            val spec = buildCalendarEventSpec(
                termId = "194",
                units = extraUnits,
                entry = sampleEntry,
                formatPeriod = { start, last -> if (start == last) "$start 限" else "$start〜$last 限" },
            )

            // 郑州时间 12:00–13:40 固定对应 UTC 04:00–05:40，不受设备位于东京（UTC+9）影响。
            assertEquals(Instant.parse("2026-09-07T04:00:00Z").toEpochMilliseconds(), spec.startMillis)
            assertEquals(Instant.parse("2026-09-07T05:40:00Z").toEpochMilliseconds(), spec.endMillis)
            assertEquals("Asia/Shanghai", spec.timeZoneId)
            assertEquals("南核心_102", spec.location)
            assertEquals("+1〜+2 限\n张老师、李老师", spec.description)
        } finally {
            TimeZone.setDefault(previousDefault)
        }
    }

    @Test
    fun buildCalendarEventSpec_blankLocationAndTeacher_omitsBlankFields() {
        val bareEntry = sampleEntry.copy(teacher = "  ", location = "   ")
        val spec = buildCalendarEventSpec(
            termId = "194",
            units = emptyList(),
            entry = bareEntry,
            formatPeriod = { start, last -> "第 $start–$last 节" },
        )

        assertNull(spec.location)
        assertEquals("第 5–6 节", spec.description)
    }
}
