package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.reminderWindow
import kotlin.time.Instant

private val log = Logger.withTag("TeishuCan.ClassReminder")

/** 系统最多为每个应用保留 64 条待发通知，留出余量给以后可能的其他通知。 */
private const val MaxPendingReminders = 60

/**
 * 苹果系统上的上课提醒：系统不允许应用在任意时刻被唤醒，所以向通知中心滚动预排最近 [MaxPendingReminders] 节课的本地通知，
 * 每节课在提前量到达时提醒一次。
 *
 * 每次同步都整体重排：开关、提前量、语言或课表变了，待发通知的时刻与文案随之更新；已经下课或被划掉的通知从通知中心撤下。
 */
internal class LocalNotificationReminderEngine(private val center: AppleNotificationCenter) : ClassReminderEngine {
    override suspend fun checkMissingAccess(): List<ClassReminderAccess> =
        if (center.isAlertAllowed()) emptyList() else listOf(ClassReminderAccess.Notifications)

    override suspend fun requestNotificationPermission(): Boolean = center.requestAuthorization()

    /** 苹果系统上只涉及通知权限，直接打开本应用的系统通知设置页。 */
    override fun openAccessSettings(access: ClassReminderAccess) = center.openSettings()

    override suspend fun syncSchedule(
        leadTime: ClassReminderLeadTime,
        occurrences: List<ClassOccurrence>,
        now: Instant,
    ) {
        center.removePending(center.pendingIdentifiers().filter(::isReminderIdentifier))
        withdrawStaleDelivered(leadTime, occurrences, now)
        val upcoming = occurrences
            .map { ScheduledClassReminder(it, remindAt = it.reminderWindow(leadTime.duration).start) }
            .filter { it.remindAt > now }
            .sortedBy { it.occurrence.startsAt }
            .take(MaxPendingReminders)
        if (upcoming.isNotEmpty()) center.addReminders(upcoming)
        log.i { "Scheduled ${upcoming.size} class reminders, next at ${upcoming.firstOrNull()?.occurrence?.startsAt}" }
    }

    /** 本地通知不会到点自动撤下，每次同步时主动从通知中心清理已下课、被划掉或关闭提醒后的残留通知。 */
    private suspend fun withdrawStaleDelivered(
        leadTime: ClassReminderLeadTime,
        occurrences: List<ClassOccurrence>,
        now: Instant,
    ) {
        val stillRelevant = occurrences
            .filter { now < it.reminderWindow(leadTime.duration).endExclusive }
            .mapTo(HashSet()) { it.id.notificationIdentifier }
        val stale = center.deliveredIdentifiers().filter { isReminderIdentifier(it) && it !in stillRelevant }
        if (stale.isNotEmpty()) center.removeDelivered(stale)
    }
}
