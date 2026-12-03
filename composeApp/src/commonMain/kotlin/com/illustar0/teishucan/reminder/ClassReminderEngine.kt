package com.illustar0.teishucan.reminder

import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassOccurrenceId
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import kotlin.time.Instant

/** 上课提醒要用、用户可以在系统设置里关掉的能力，按影响从大到小排列。 */
enum class ClassReminderAccess {
    /** 没有它就什么也看不到。 */
    Notifications,

    /** 没有它实时动态只显示为普通通知，不进状态栏。 */
    LiveUpdates,

    /** 没有它闹钟不精确，换阶段可能推迟几分钟。 */
    ExactAlarms,
}

/**
 * 平台专属的上课提醒调度与通知投递引擎。
 *
 * 接缝设在「交付未来课程排期」而非「设定唤醒闹钟」：Android 可按阶段切换时刻设定唤醒闹钟与实时动态，
 * iOS 则向 `UNUserNotificationCenter` 滚动预注册近期课程的本地通知。
 */
interface ClassReminderEngine {
    val isSupported: Boolean

    /** iOS 只能异步读取通知设置，所以挂起。 */
    suspend fun checkMissingAccess(): List<ClassReminderAccess>

    suspend fun requestNotificationPermission(): Boolean

    fun openAccessSettings(access: ClassReminderAccess)

    suspend fun syncSchedule(
        isEnabled: Boolean,
        leadTime: ClassReminderLeadTime,
        occurrences: List<ClassOccurrence>,
        dismissed: Set<ClassOccurrenceId>,
        now: Instant,
    )
}
