package com.illustar0.teishucan.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassOccurrenceId
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.ClassReminderSchedule
import com.illustar0.teishucan.domain.remindersAt
import com.illustar0.teishucan.platform.AndroidActivityHolder
import com.illustar0.teishucan.platform.PlatformCapabilities
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Instant

private val log = Logger.withTag("TeishuCan.ClassReminder")

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AndroidClassReminderEngine(private val context: Context) : ClassReminderEngine {
    override val isSupported: Boolean = true

    private val notifications = ClassReminderNotifications(context)

    override suspend fun checkMissingAccess(): List<ClassReminderAccess> {
        val manager = NotificationManagerCompat.from(context)
        val alarmManager = checkNotNull(context.getSystemService<AlarmManager>())
        return buildList {
            if (!manager.areNotificationsEnabled() || manager.isClassReminderChannelMuted()) {
                add(ClassReminderAccess.Notifications)
            }
            if (PlatformCapabilities.isLiveUpdateSupported && !manager.canPostPromotedNotifications()) {
                add(ClassReminderAccess.LiveUpdates)
            }
            if (!AlarmManagerCompat.canScheduleExactAlarms(alarmManager)) add(ClassReminderAccess.ExactAlarms)
        }
    }

    override suspend fun requestNotificationPermission(): Boolean {
        if (!PlatformCapabilities.isNotificationPermissionRequired) return true
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return true
        }
        return AndroidActivityHolder.request(RequestPermission(), Manifest.permission.POST_NOTIFICATIONS) == true
    }

    override fun openAccessSettings(access: ClassReminderAccess) {
        val launchContext = AndroidActivityHolder.activity ?: context
        try {
            launchContext.startActivity(
                access.settingsIntent(context).apply {
                    if (launchContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        } catch (cause: ActivityNotFoundException) {
            log.w(cause) { "Could not open $access settings, opening app notification settings instead: $cause" }
            launchContext.startActivity(
                appNotificationSettingsIntent(context).apply {
                    if (launchContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }

    override suspend fun syncSchedule(
        isEnabled: Boolean,
        leadTime: ClassReminderLeadTime,
        occurrences: List<ClassOccurrence>,
        dismissed: Set<ClassOccurrenceId>,
        now: Instant,
    ) {
        val schedule = if (isEnabled) {
            occurrences
                .filterNot { it.id in dismissed }
                .remindersAt(now, leadTime.duration)
        } else {
            ClassReminderSchedule.None
        }
        notifications.show(schedule.reminders, now, leadTime.minutes)
        scheduleNextAlarm(schedule.nextChangeAt)
        log.i {
            val nextSync = schedule.nextChangeAt?.let { "next sync at $it" } ?: "no next sync"
            "Synced class reminders: ${schedule.reminders.size} active, $nextSync"
        }
    }

    private fun scheduleNextAlarm(at: Instant?) {
        val alarmManager = checkNotNull(context.getSystemService<AlarmManager>())
        val operation = ClassReminderReceiver.syncIntent(context)
        if (at == null) {
            alarmManager.cancel(operation)
            return
        }
        val type = AlarmManager.RTC_WAKEUP
        val triggerAtMillis = at.toEpochMilliseconds()
        if (AlarmManagerCompat.canScheduleExactAlarms(alarmManager)) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(alarmManager, type, triggerAtMillis, operation)
        } else {
            AlarmManagerCompat.setAndAllowWhileIdle(alarmManager, type, triggerAtMillis, operation)
            log.i { "Scheduled inexact class reminder sync: exact alarms not allowed" }
        }
    }
}

// Action 字符串常量在编译期已内联；LiveUpdates（API 36+）与 ExactAlarms（API 31+）仅在对应版本缺失权限时才会进入此分支。
@SuppressLint("InlinedApi")
private fun ClassReminderAccess.settingsIntent(context: Context): Intent = when (this) {
    ClassReminderAccess.Notifications -> notificationSettingsIntent(context)
    ClassReminderAccess.LiveUpdates ->
        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    ClassReminderAccess.ExactAlarms ->
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
}

private fun notificationSettingsIntent(context: Context): Intent {
    val notifications = NotificationManagerCompat.from(context)
    if (notifications.areNotificationsEnabled() && notifications.isClassReminderChannelMuted()) {
        return Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, ClassReminderChannelId)
    }
    return appNotificationSettingsIntent(context)
}

private fun appNotificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

private fun NotificationManagerCompat.isClassReminderChannelMuted(): Boolean =
    getNotificationChannel(ClassReminderChannelId)?.importance == NotificationManagerCompat.IMPORTANCE_NONE
