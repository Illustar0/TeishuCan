package com.illustar0.teishucan.reminder

import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getSystemResourceEnvironment

private const val HeadlessProperty = "java.awt.headless"
private const val ClassDurationMinutes = 100
private const val SampleClassId = 1L

@OptIn(ExperimentalCoroutinesApi::class)
class AppleNotificationCenterTest {
    @BeforeTest
    fun enableHeadlessAwt() {
        System.setProperty(HeadlessProperty, "true")
    }

    @Test
    fun systemResourceEnvironment_fromBackgroundDispatcher_evaluatesOnMainDispatcher() = runTest {
        val mainDispatches = AtomicInteger(0)
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "test-main") }
        val mainDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                mainDispatches.incrementAndGet()
                executor.execute(block)
            }
        }
        Dispatchers.setMain(mainDispatcher)
        try {
            withContext(Dispatchers.Default) {
                systemResourceEnvironment()
            }
            assertEquals(1, mainDispatches.get())
        } finally {
            Dispatchers.resetMain()
            executor.shutdownNow()
        }
    }

    @Test
    fun reminderBody_formatsLocalizedTimeAndOptionalLocation() = runTest {
        val originalLocale = Locale.getDefault()
        val timeFormatter = FixedTimeFormatter("08:00")
        try {
            Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
            val zhEnvironment = getSystemResourceEnvironment()
            assertEquals("08:00 上课", sampleOccurrence(location = null).reminderBody(zhEnvironment, timeFormatter))
            assertEquals("08:00 上课", sampleOccurrence(location = "   ").reminderBody(zhEnvironment, timeFormatter))
            assertEquals(
                "08:00 上课 · 南 101",
                sampleOccurrence(location = "南 101").reminderBody(zhEnvironment, timeFormatter),
            )

            Locale.setDefault(Locale.ENGLISH)
            val enEnvironment = getSystemResourceEnvironment()
            assertEquals(
                "Starts at 08:00 · Room 101",
                sampleOccurrence(location = "Room 101").reminderBody(enEnvironment, timeFormatter),
            )
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}

private class FixedTimeFormatter(private val formattedTime: String) : LocalizedFormatter {
    override fun format(date: LocalDate): String = date.toString()

    override fun format(time: LocalTime): String = formattedTime
}

private fun sampleOccurrence(location: String?): ClassOccurrence {
    val startsAt = Instant.parse("2026-11-25T08:00:00Z")
    val endsAt = startsAt + ClassDurationMinutes.minutes
    val start = startsAt.toLocalDateTime(TimeZone.UTC)
    val entry = TimetableEntry(
        classId = SampleClassId,
        day = start.dayOfWeek,
        date = start.date,
        startPeriod = 1,
        startTime = start.time,
        endTime = endsAt.toLocalDateTime(TimeZone.UTC).time,
        title = "Course",
        teacher = "",
        location = location,
    )
    return ClassOccurrence(entry, startsAt, endsAt)
}
