package com.illustar0.teishucan.reminder

import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.TimetableEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val OtherNotification = "app_update"

class LocalNotificationReminderEngineTest {
    private val center = FakeNotificationCenter()
    private val engine = LocalNotificationReminderEngine(center)
    private val lead = ClassReminderLeadTime.Minutes30

    private val morning = occurrence(classId = 1, startsAt = Instant.parse("2026-11-25T08:00:00Z"))
    private val afternoon = occurrence(classId = 2, startsAt = Instant.parse("2026-11-25T14:00:00Z"))

    @Test
    fun syncSchedule_schedulesEachClassAtItsLeadTime() = runTest {
        engine.syncSchedule(lead, listOf(afternoon, morning), now = Instant.parse("2026-11-25T07:00:00Z"))

        val expected = mapOf(
            morning.id.notificationIdentifier to Instant.parse("2026-11-25T07:30:00Z"),
            afternoon.id.notificationIdentifier to Instant.parse("2026-11-25T13:30:00Z"),
        )
        assertEquals(expected, center.pending)
        assertEquals(1, center.addRemindersCalls)
    }

    @Test
    fun syncSchedule_reminderTimePassed_skipsClass() = runTest {
        engine.syncSchedule(lead, listOf(morning, afternoon), now = Instant.parse("2026-11-25T07:45:00Z"))

        assertEquals(setOf(afternoon.id.notificationIdentifier), center.pending.keys)
    }

    @Test
    fun syncSchedule_replacesEarlierRemindersAndKeepsOtherNotifications() = runTest {
        val updateAt = Instant.parse("2026-11-26T00:00:00Z")
        center.pending[morning.id.notificationIdentifier] = Instant.parse("2026-11-25T07:00:00Z")
        center.pending[OtherNotification] = updateAt

        engine.syncSchedule(lead, listOf(afternoon), now = Instant.parse("2026-11-25T06:00:00Z"))

        val expected = mapOf(
            afternoon.id.notificationIdentifier to Instant.parse("2026-11-25T13:30:00Z"),
            OtherNotification to updateAt,
        )
        assertEquals(expected, center.pending)
        assertEquals(1, center.addRemindersCalls)
    }

    @Test
    fun syncSchedule_keepsOnlyTheEarliest60Classes() = runTest {
        val firstStart = Instant.parse("2026-11-25T08:00:00Z")
        val classes = (0L..60L).map { occurrence(classId = it, startsAt = firstStart + (it * 2).hours) }

        engine.syncSchedule(lead, classes.reversed(), now = Instant.parse("2026-11-25T06:00:00Z"))

        assertEquals(classes.take(60).map { it.id.notificationIdentifier }.toSet(), center.pending.keys)
    }

    @Test
    fun syncSchedule_withdrawsDeliveredRemindersOfEndedOrRemovedClasses() = runTest {
        val ended = occurrence(classId = 3, startsAt = Instant.parse("2026-11-25T06:00:00Z"))
        center.delivered += listOf(
            morning.id.notificationIdentifier,
            ended.id.notificationIdentifier,
            afternoon.id.notificationIdentifier,
            OtherNotification,
        )

        engine.syncSchedule(lead, listOf(morning, ended), now = Instant.parse("2026-11-25T07:50:00Z"))

        assertEquals(setOf(morning.id.notificationIdentifier, OtherNotification), center.delivered)
    }

    @Test
    fun syncSchedule_noClasses_clearsAllReminders() = runTest {
        center.pending[afternoon.id.notificationIdentifier] = Instant.parse("2026-11-25T13:30:00Z")
        center.delivered += morning.id.notificationIdentifier

        engine.syncSchedule(lead, emptyList(), now = Instant.parse("2026-11-25T08:10:00Z"))

        assertTrue(center.pending.isEmpty())
        assertTrue(center.delivered.isEmpty())
        assertEquals(0, center.addRemindersCalls)
    }

    @Test
    fun syncSchedule_reminderIdentifierLeadsBackToItsClass() = runTest {
        engine.syncSchedule(lead, listOf(morning), now = Instant.parse("2026-11-25T07:00:00Z"))

        assertEquals(morning.id, classOccurrenceIdOf(center.pending.keys.single()))
    }

    @Test
    fun classOccurrenceIdOf_otherNotification_returnsNull() {
        assertNull(classOccurrenceIdOf(OtherNotification))
    }

    @Test
    fun checkMissingAccess_alertsNotAllowed_reportsNotifications() = runTest {
        center.allowsAlerts = false

        assertEquals(listOf(ClassReminderAccess.Notifications), engine.checkMissingAccess())
    }
}

/** 课长 100 分钟，课表按 UTC 排，好让本地时刻和 [startsAt] 一一对应。 */
private fun occurrence(classId: Long, startsAt: Instant): ClassOccurrence {
    val endsAt = startsAt + 100.minutes
    val start = startsAt.toLocalDateTime(TimeZone.UTC)
    val entry = TimetableEntry(
        classId = classId,
        day = start.dayOfWeek,
        date = start.date,
        startPeriod = 1,
        startTime = start.time,
        endTime = endsAt.toLocalDateTime(TimeZone.UTC).time,
        title = "Course $classId",
        teacher = "",
    )
    return ClassOccurrence(entry, startsAt, endsAt)
}

/** 只记下排着的和已经弹出的通知。 */
private class FakeNotificationCenter : AppleNotificationCenter {
    var allowsAlerts = true
    var addRemindersCalls = 0
    val pending = mutableMapOf<String, Instant>()
    val delivered = mutableSetOf<String>()

    override suspend fun isAlertAllowed(): Boolean = allowsAlerts

    override suspend fun requestAuthorization(): Boolean = allowsAlerts

    override fun openSettings() = Unit

    override suspend fun pendingIdentifiers(): List<String> = pending.keys.toList()

    override suspend fun deliveredIdentifiers(): List<String> = delivered.toList()

    override fun removePending(identifiers: List<String>) {
        pending.keys.removeAll(identifiers.toSet())
    }

    override fun removeDelivered(identifiers: List<String>) {
        delivered.removeAll(identifiers.toSet())
    }

    override suspend fun addReminders(reminders: List<ScheduledClassReminder>) {
        addRemindersCalls++
        for ((occurrence, remindAt) in reminders) {
            pending[occurrence.id.notificationIdentifier] = remindAt
        }
    }
}
