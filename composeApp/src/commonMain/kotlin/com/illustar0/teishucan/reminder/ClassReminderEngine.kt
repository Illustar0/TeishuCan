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
 * 平台侧的上课提醒调度接口。
 *
 * 调用方直接传入完整课程排期与提醒偏好，由各平台自行安排提醒触发时机与通知呈现方式。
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
