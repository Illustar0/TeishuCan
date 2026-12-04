package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassOccurrenceId
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.platform.platformClassTimeFormatter
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.class_reminder_status_at
import com.illustar0.teishucan.resources.class_reminder_upcoming
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.coroutines.resume
import kotlin.time.Instant
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.toNSDate
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSURL
import platform.Foundation.timeIntervalSinceNow
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSettings
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter

private val log = Logger.withTag("TeishuCan.ClassReminder")

/** 系统最多为每个应用保留 64 条待发通知，留出余量给以后可能的其他通知。 */
private const val MaxPendingReminders = 60

/**
 * iOS 端的上课提醒：系统不允许应用在任意时刻被唤醒，所以向通知中心滚动预排最近 [MaxPendingReminders] 节课的本地通知，
 * 每节课在提前量到达时提醒一次。
 *
 * 每次对齐都整体重排：开关、提前量、语言或课表变了，待发通知的时刻与文案随之更新；已经下课或被划掉的通知从通知中心撤下。
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class LocalNotificationReminderEngine : ClassReminderEngine {
    override val isSupported: Boolean = true

    private val center = UNUserNotificationCenter.currentNotificationCenter()

    override suspend fun checkMissingAccess(): List<ClassReminderAccess> =
        if (notificationSettings().isAlertAllowed()) emptyList() else listOf(ClassReminderAccess.Notifications)

    override suspend fun requestNotificationPermission(): Boolean = suspendCancellableCoroutine { continuation ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
            continuation.resume(granted)
        }
    }

    /** iOS 端仅涉及通知权限，直接打开本应用的系统通知设置页。 */
    override fun openAccessSettings(access: ClassReminderAccess) {
        val settingsUrl = NSURL(string = UIApplicationOpenNotificationSettingsURLString)
        UIApplication.sharedApplication.openURL(settingsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    override suspend fun syncSchedule(
        isEnabled: Boolean,
        leadTime: ClassReminderLeadTime,
        occurrences: List<ClassOccurrence>,
        dismissed: Set<ClassOccurrenceId>,
        now: Instant,
    ) {
        val pendingIds = pendingReminderIds()
        center.removePendingNotificationRequestsWithIdentifiers(pendingIds)
        withdrawStaleDelivered(isEnabled, occurrences, dismissed, now)
        if (!isEnabled) {
            log.i { "Cleared ${pendingIds.size} pending class reminders: reminders disabled" }
            return
        }
        val upcoming = occurrences
            .filter { it.id !in dismissed && it.startsAt - leadTime.duration > now }
            .sortedBy { it.startsAt }
            .take(MaxPendingReminders)
        for (occurrence in upcoming) {
            val request = reminderRequest(occurrence, remindAt = occurrence.startsAt - leadTime.duration)
            center.addNotificationRequest(request) { error ->
                if (error != null) log.w { "Could not schedule class reminder: ${error.localizedDescription}" }
            }
        }
        log.i { "Scheduled ${upcoming.size} class reminders, next at ${upcoming.firstOrNull()?.startsAt}" }
    }

    private suspend fun reminderRequest(occurrence: ClassOccurrence, remindAt: Instant): UNNotificationRequest {
        val entry = occurrence.entry
        val startTime = platformClassTimeFormatter().format(entry.startTime)
        val status = getString(Res.string.class_reminder_upcoming, startTime)
        val location = entry.location?.takeIf(String::isNotBlank)
        val content = UNMutableNotificationContent().apply {
            setTitle(entry.title)
            setBody(location?.let { getString(Res.string.class_reminder_status_at, status, it) } ?: status)
            setSound(UNNotificationSound.defaultSound)
            setThreadIdentifier(ClassReminderThreadId)
            setCategoryIdentifier(ClassReminderCategoryId)
            setUserInfo(occurrence.id.toUserInfo())
        }
        val delaySeconds = remindAt.toNSDate().timeIntervalSinceNow
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(delaySeconds, repeats = false)
        return UNNotificationRequest.requestWithIdentifier(occurrence.id.notificationIdentifier, content, trigger)
    }

    /** iOS 本地通知不支持到点自动过期撤下，对齐时主动从通知中心清理已下课、被划掉或关闭提醒后的残留通知。 */
    private suspend fun withdrawStaleDelivered(
        isEnabled: Boolean,
        occurrences: List<ClassOccurrence>,
        dismissed: Set<ClassOccurrenceId>,
        now: Instant,
    ) {
        val stillRelevant = if (isEnabled) {
            occurrences
                .filter { it.id !in dismissed && it.endsAt > now }
                .mapTo(HashSet()) { it.id.notificationIdentifier }
        } else {
            emptySet()
        }
        val stale = deliveredReminderIds().filterNot { it in stillRelevant }
        if (stale.isNotEmpty()) center.removeDeliveredNotificationsWithIdentifiers(stale)
    }

    private suspend fun notificationSettings(): UNNotificationSettings = suspendCancellableCoroutine { continuation ->
        center.getNotificationSettingsWithCompletionHandler { settings -> continuation.resume(checkNotNull(settings)) }
    }

    private suspend fun pendingReminderIds(): List<String> = suspendCancellableCoroutine { continuation ->
        center.getPendingNotificationRequestsWithCompletionHandler { requests ->
            val ids = requests.orEmpty().filterIsInstance<UNNotificationRequest>().map { it.identifier }
            continuation.resume(ids.filter(::isReminderIdentifier))
        }
    }

    private suspend fun deliveredReminderIds(): List<String> = suspendCancellableCoroutine { continuation ->
        center.getDeliveredNotificationsWithCompletionHandler { notifications ->
            val ids = notifications.orEmpty().filterIsInstance<UNNotification>().map { it.request.identifier }
            continuation.resume(ids.filter(::isReminderIdentifier))
        }
    }
}

private fun UNNotificationSettings.isAlertAllowed(): Boolean =
    authorizationStatus == UNAuthorizationStatusAuthorized ||
        authorizationStatus == UNAuthorizationStatusProvisional ||
        authorizationStatus == UNAuthorizationStatusEphemeral
