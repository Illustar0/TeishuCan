package com.illustar0.teishucan.reminder

import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.reminderWindow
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
 * 调用方传入要提醒的课和提前时长，由各平台自行安排提醒触发时机与通知呈现方式。
 */
interface ClassReminderEngine {
    suspend fun checkMissingAccess(): List<ClassReminderAccess>

    suspend fun requestNotificationPermission(): Boolean

    fun openAccessSettings(access: ClassReminderAccess)

    /**
     * 让系统里的提醒与 [occurrences] 一致，每次课按 [ClassOccurrence.reminderWindow] 提醒。
     *
     * [occurrences] 已经去掉用户划掉的课；用户关掉提醒时为空，这时撤下所有提醒。
     */
    suspend fun syncSchedule(leadTime: ClassReminderLeadTime, occurrences: List<ClassOccurrence>, now: Instant)
}
