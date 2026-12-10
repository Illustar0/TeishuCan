package com.illustar0.teishucan.reminder

import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassOccurrenceId
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.class_reminder_status_at
import com.illustar0.teishucan.resources.class_reminder_upcoming
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getSystemResourceEnvironment

/** 待排入系统通知中心的单次课前提醒及其触发时刻。 */
internal data class ScheduledClassReminder(
    val occurrence: ClassOccurrence,
    val remindAt: Instant,
)

/**
 * 苹果系统的通知中心（`UNUserNotificationCenter`），iOS 和 macOS 各自接入。
 *
 * 查到的标识包括本应用的所有通知，哪些是课前提醒由 [LocalNotificationReminderEngine] 判断。
 */
internal interface AppleNotificationCenter {
    /** 用户是否允许本应用弹出通知。 */
    suspend fun isAlertAllowed(): Boolean

    /** 请求弹出通知和播放提示音的权限，返回用户是否同意。 */
    suspend fun requestAuthorization(): Boolean

    /** 打开系统设置里本应用的通知页。 */
    fun openSettings()

    /** 排好了、还没到时间的通知。 */
    suspend fun pendingIdentifiers(): List<String>

    /** 已经弹出、还留在通知中心里的通知。 */
    suspend fun deliveredIdentifiers(): List<String>

    fun removePending(identifiers: List<String>)

    fun removeDelivered(identifiers: List<String>)

    /**
     * 批量排入课前提醒。
     *
     * 每条提醒的标识用 [ClassOccurrenceId.notificationIdentifier]，标题是课程名，正文用 [reminderBody]，
     * 归入 [ClassReminderThreadId] 这一组，类别是 [ClassReminderCategoryId]。
     */
    suspend fun addReminders(reminders: List<ScheduledClassReminder>)
}

/** 课前提醒在通知中心里归成一组。 */
internal const val ClassReminderThreadId = "class_reminders"

/** 课前提醒的通知类别。注册时声明自定义关闭操作，用户划掉通知时系统才会告诉应用。 */
internal const val ClassReminderCategoryId = "class_reminder"

private const val ReminderIdentifierPrefix = "class_reminder:"

/** 每次课的通知标识，重排时以此替换同一节课的旧通知。 */
internal val ClassOccurrenceId.notificationIdentifier: String
    get() = "$ReminderIdentifierPrefix$tag"

internal fun isReminderIdentifier(identifier: String): Boolean = identifier.startsWith(ReminderIdentifierPrefix)

/** 课前提醒的通知标识对应的那次课；不是课前提醒时返回 null。 */
internal fun classOccurrenceIdOf(identifier: String): ClassOccurrenceId? {
    if (!isReminderIdentifier(identifier)) return null
    return ClassOccurrenceId.fromTagOrNull(identifier.removePrefix(ReminderIdentifierPrefix))
}

/**
 * 在主线程读取 [ResourceEnvironment]：桌面端 `getSystemResourceEnvironment` 会触发 AWT `Toolkit` 初始化，
 * iOS 端会访问 `UIScreen.mainScreen`，在后台线程直接调用会导致死锁或违反主线程约束。
 */
internal suspend fun systemResourceEnvironment(): ResourceEnvironment =
    withContext(Dispatchers.Main.immediate) { getSystemResourceEnvironment() }

/** 课前提醒的通知正文：几点上课，有上课地点时一并写上。 */
internal suspend fun ClassOccurrence.reminderBody(
    environment: ResourceEnvironment,
    timeFormatter: LocalizedFormatter,
): String {
    val status = getString(environment, Res.string.class_reminder_upcoming, timeFormatter.format(entry.startTime))
    val location = entry.location?.takeIf(String::isNotBlank) ?: return status
    return getString(environment, Res.string.class_reminder_status_at, status, location)
}
