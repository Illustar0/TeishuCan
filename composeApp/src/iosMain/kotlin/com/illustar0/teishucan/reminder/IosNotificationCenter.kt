package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.platform.platformClassTimeFormatter
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSURL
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

internal class IosNotificationCenter : AppleNotificationCenter {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    override suspend fun isAlertAllowed(): Boolean = suspendCancellableCoroutine { continuation ->
        center.getNotificationSettingsWithCompletionHandler { settings ->
            continuation.resume(checkNotNull(settings).isAlertAllowed())
        }
    }

    override suspend fun requestAuthorization(): Boolean = suspendCancellableCoroutine { continuation ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
            continuation.resume(granted)
        }
    }

    override fun openSettings() {
        val settingsUrl = NSURL(string = UIApplicationOpenNotificationSettingsURLString)
        UIApplication.sharedApplication.openURL(settingsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    override suspend fun pendingIdentifiers(): List<String> = suspendCancellableCoroutine { continuation ->
        center.getPendingNotificationRequestsWithCompletionHandler { requests ->
            continuation.resume(requests.orEmpty().filterIsInstance<UNNotificationRequest>().map { it.identifier })
        }
    }

    override suspend fun deliveredIdentifiers(): List<String> = suspendCancellableCoroutine { continuation ->
        center.getDeliveredNotificationsWithCompletionHandler { notifications ->
            val delivered = notifications.orEmpty().filterIsInstance<UNNotification>()
            continuation.resume(delivered.map { it.request.identifier })
        }
    }

    override fun removePending(identifiers: List<String>) {
        center.removePendingNotificationRequestsWithIdentifiers(identifiers)
    }

    override fun removeDelivered(identifiers: List<String>) {
        center.removeDeliveredNotificationsWithIdentifiers(identifiers)
    }

    override suspend fun addReminders(reminders: List<ScheduledClassReminder>) {
        if (reminders.isEmpty()) return
        val environment = systemResourceEnvironment()
        val timeFormatter = platformClassTimeFormatter()
        for ((occurrence, remindAt) in reminders) {
            val content = UNMutableNotificationContent().apply {
                setTitle(occurrence.entry.title)
                setBody(occurrence.reminderBody(environment, timeFormatter))
                setSound(UNNotificationSound.defaultSound)
                setThreadIdentifier(ClassReminderThreadId)
                setCategoryIdentifier(ClassReminderCategoryId)
            }
            // 排程时取的“现在”比这里早一点，提醒时刻可能刚好过去。系统遇到 0 或负的间隔会抛异常，应用随之崩溃，所以过了的就马上提醒。
            val delay = (remindAt - Clock.System.now()).coerceAtLeast(1.seconds)
            val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(
                delay.toDouble(DurationUnit.SECONDS),
                repeats = false,
            )
            val identifier = occurrence.id.notificationIdentifier
            val request = UNNotificationRequest.requestWithIdentifier(identifier, content, trigger)
            center.addNotificationRequest(request) { error ->
                if (error != null) log.w { "Could not schedule class reminder: ${error.localizedDescription}" }
            }
        }
    }
}

private fun UNNotificationSettings.isAlertAllowed(): Boolean =
    authorizationStatus == UNAuthorizationStatusAuthorized ||
        authorizationStatus == UNAuthorizationStatusProvisional ||
        authorizationStatus == UNAuthorizationStatusEphemeral
