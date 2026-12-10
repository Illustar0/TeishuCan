package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.platform.platformClassTimeFormatter
import dev.nucleusframework.notification.AuthorizationOption
import dev.nucleusframework.notification.AuthorizationStatus
import dev.nucleusframework.notification.NotificationCenter
import dev.nucleusframework.notification.NotificationContent
import dev.nucleusframework.notification.NotificationRequest
import dev.nucleusframework.notification.NotificationSound
import dev.nucleusframework.notification.NotificationTrigger
import java.awt.Desktop
import java.net.URI
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.suspendCancellableCoroutine

private val log = Logger.withTag("TeishuCan.ClassReminder")

/** 系统设置里本应用的通知页，`id` 和 desktopApp 打包配置里的 bundleID 一致；系统不认这个参数时停在通知总页。 */
private const val NotificationSettingsUrl =
    "x-apple.systempreferences:com.apple.Notifications-Settings.extension?id=com.illustar0.teishucan"

private val AlertAllowedStatuses =
    setOf(AuthorizationStatus.AUTHORIZED, AuthorizationStatus.PROVISIONAL, AuthorizationStatus.EPHEMERAL)

/**
 * 通过 Nucleus 的 `notification-macos` 接入 macOS 的通知中心。
 *
 * 只能在 [NotificationCenter.isAvailable] 时使用：不在打包好的 .app 里运行时，Nucleus 的查询不会回调。
 */
internal class MacNotificationCenter : AppleNotificationCenter {
    override suspend fun isAlertAllowed(): Boolean = suspendCancellableCoroutine { continuation ->
        NotificationCenter.getNotificationSettings { settings ->
            continuation.resume(settings.authorizationStatus in AlertAllowedStatuses)
        }
    }

    override suspend fun requestAuthorization(): Boolean = suspendCancellableCoroutine { continuation ->
        val options = setOf(AuthorizationOption.ALERT, AuthorizationOption.SOUND)
        NotificationCenter.requestAuthorization(options) { granted, error ->
            if (error != null) log.w { "Could not request notification permission: $error" }
            continuation.resume(granted)
        }
    }

    override fun openSettings() {
        Desktop.getDesktop().browse(URI(NotificationSettingsUrl))
    }

    override suspend fun pendingIdentifiers(): List<String> = suspendCancellableCoroutine { continuation ->
        NotificationCenter.getPendingNotifications { requests -> continuation.resume(requests.map { it.identifier }) }
    }

    override suspend fun deliveredIdentifiers(): List<String> = suspendCancellableCoroutine { continuation ->
        NotificationCenter.getDeliveredNotifications { delivered ->
            continuation.resume(delivered.map { it.identifier })
        }
    }

    override fun removePending(identifiers: List<String>) {
        NotificationCenter.removePendingNotifications(identifiers)
    }

    override fun removeDelivered(identifiers: List<String>) {
        NotificationCenter.removeDeliveredNotifications(identifiers)
    }

    override suspend fun addReminders(reminders: List<ScheduledClassReminder>) {
        if (reminders.isEmpty()) return
        val environment = systemResourceEnvironment()
        val timeFormatter = platformClassTimeFormatter()
        for ((occurrence, remindAt) in reminders) {
            val content = NotificationContent(
                title = occurrence.entry.title,
                body = occurrence.reminderBody(environment, timeFormatter),
                sound = NotificationSound.Default,
                threadIdentifier = ClassReminderThreadId,
                categoryIdentifier = ClassReminderCategoryId,
            )
            // 排程时取的“现在”比这里早一点，提醒时刻可能刚好过去；系统只接受正的间隔，过了的就马上提醒。
            val delay = (remindAt - Clock.System.now()).coerceAtLeast(1.seconds)
            val trigger = NotificationTrigger.TimeInterval(delay.toDouble(DurationUnit.SECONDS))
            val request = NotificationRequest(occurrence.id.notificationIdentifier, content, trigger)
            NotificationCenter.add(request) { error ->
                if (error != null) log.w { "Could not schedule class reminder: $error" }
            }
        }
    }
}
