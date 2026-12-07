package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.ApplicationScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionCustomDismissAction
import platform.UserNotifications.UNNotificationDismissActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

private val log = Logger.withTag("TeishuCan.ClassReminder")

/**
 * `UNUserNotificationCenter` 代理：应用在前台时照常展示提醒横幅；用户划掉某节课的提醒时记为不再提醒。
 *
 * 系统只弱引用代理，由应用级依赖图强持有本单例；须在应用启动完成前调用 [install]，才能收到冷启动时的通知操作。
 */
@SingleIn(AppScope::class)
@Inject
class ClassReminderNotificationDelegate(
    private val reminders: ClassReminders,
    @ApplicationScope private val scope: CoroutineScope,
) : NSObject(), UNUserNotificationCenterDelegateProtocol {
    fun install() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        // 划掉通知默认不通知应用，声明自定义关闭操作后才会回调 UNNotificationDismissActionIdentifier。
        val category = UNNotificationCategory.categoryWithIdentifier(
            identifier = ClassReminderCategoryId,
            actions = emptyList<Any>(),
            intentIdentifiers = emptyList<Any>(),
            options = UNNotificationCategoryOptionCustomDismissAction,
        )
        center.setNotificationCategories(setOf(category))
        center.delegate = this
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        withCompletionHandler(
            UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or
                UNNotificationPresentationOptionSound,
        )
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        val isDismissal = didReceiveNotificationResponse.actionIdentifier == UNNotificationDismissActionIdentifier
        val occurrenceId = classOccurrenceIdOf(didReceiveNotificationResponse.notification.request.identifier)
        if (isDismissal && occurrenceId != null) {
            scope.launch { reminders.dismiss(occurrenceId) }
        } else if (isDismissal) {
            log.w { "Ignored dismissal of an unrecognized notification" }
        }
        withCompletionHandler()
    }
}
