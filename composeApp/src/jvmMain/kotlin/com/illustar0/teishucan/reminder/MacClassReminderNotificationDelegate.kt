package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import dev.nucleusframework.notification.CategoryOption
import dev.nucleusframework.notification.DeliveredNotification
import dev.nucleusframework.notification.NotificationAction
import dev.nucleusframework.notification.NotificationCategory
import dev.nucleusframework.notification.NotificationCenter
import dev.nucleusframework.notification.NotificationCenterDelegate
import dev.nucleusframework.notification.NotificationResponse
import dev.nucleusframework.notification.PresentationOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val log = Logger.withTag("TeishuCan.ClassReminder")

/**
 * macOS 通知中心的代理：应用在前台时照常弹出提醒；用户划掉某节课的提醒时记为不再提醒，点开提醒时调用 [onReminderOpen]。
 *
 * Nucleus 在自己的后台线程上回调。
 */
internal class MacClassReminderNotificationDelegate(
    private val reminders: ClassReminders,
    private val scope: CoroutineScope,
    private val onReminderOpen: () -> Unit,
) : NotificationCenterDelegate {
    /** 不在打包好的 .app 里运行时，Nucleus 什么也不做。 */
    fun install() {
        // 划掉通知默认不通知应用，声明自定义关闭操作后才会收到 DISMISS_ACTION_IDENTIFIER。
        val category = NotificationCategory(
            identifier = ClassReminderCategoryId,
            options = setOf(CategoryOption.CUSTOM_DISMISS_ACTION),
        )
        NotificationCenter.setNotificationCategories(setOf(category))
        NotificationCenter.setDelegate(this)
    }

    override fun willPresent(notification: DeliveredNotification): Set<PresentationOption> =
        setOf(PresentationOption.BANNER, PresentationOption.LIST, PresentationOption.SOUND)

    override fun didReceive(response: NotificationResponse) {
        val occurrenceId = classOccurrenceIdOf(response.notification.identifier)
        if (occurrenceId == null) {
            log.w { "Ignored a response to an unrecognized notification" }
            return
        }
        when (response.actionIdentifier) {
            NotificationAction.DISMISS_ACTION_IDENTIFIER -> scope.launch { reminders.dismiss(occurrenceId) }
            NotificationAction.DEFAULT_ACTION_IDENTIFIER -> onReminderOpen()
        }
    }
}
