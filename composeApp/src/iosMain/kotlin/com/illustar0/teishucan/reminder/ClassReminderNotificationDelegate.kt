package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.ClassOccurrenceId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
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

internal const val ClassReminderThreadId = "class_reminders"
internal const val ClassReminderCategoryId = "class_reminder"

private const val IdentifierPrefix = "class_reminder:"
private const val ClassIdKey = "classId"
private const val StartsAtKey = "startsAt"

/** 每次课的通知标识，重排时以此替换同一节课的旧通知。 */
internal val ClassOccurrenceId.notificationIdentifier: String
    get() = "$IdentifierPrefix$tag"

internal fun isReminderIdentifier(identifier: String): Boolean = identifier.startsWith(IdentifierPrefix)

internal fun ClassOccurrenceId.toUserInfo(): Map<Any?, Any> =
    mapOf(ClassIdKey to classId.toString(), StartsAtKey to startsAt.toString())

private fun occurrenceIdOf(userInfo: Map<Any?, *>): ClassOccurrenceId? {
    val classId = (userInfo[ClassIdKey] as? String)?.toLongOrNull() ?: return null
    val startsAt = (userInfo[StartsAtKey] as? String)?.let(LocalDateTime::parse) ?: return null
    return ClassOccurrenceId(classId, startsAt)
}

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
        val request = didReceiveNotificationResponse.notification.request
        val isDismissal = didReceiveNotificationResponse.actionIdentifier == UNNotificationDismissActionIdentifier
        val occurrenceId = occurrenceIdOf(request.content.userInfo)
        if (isDismissal && isReminderIdentifier(request.identifier) && occurrenceId != null) {
            scope.launch { reminders.dismiss(occurrenceId) }
        } else if (isDismissal) {
            log.w { "Ignored dismissal of an unrecognized notification" }
        }
        withCompletionHandler()
    }
}
