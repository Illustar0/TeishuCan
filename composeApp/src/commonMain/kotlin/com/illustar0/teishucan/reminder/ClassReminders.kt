package com.illustar0.teishucan.reminder

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.repeatOnForeground
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.JsonDataStoreFactory
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.ClassOccurrence
import com.illustar0.teishucan.domain.ClassOccurrenceId
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.classOccurrences
import com.illustar0.teishucan.platform.PlatformFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import okio.IOException

private val log = Logger.withTag("TeishuCan.ClassReminder")

data class ClassReminderPreferences(
    val isEnabled: Boolean = false,
    val leadTime: ClassReminderLeadTime = ClassReminderLeadTime.Minutes30,
)

/** 本机持久化的上课提醒设置，[dismissed] 记录用户已划掉、不再提醒的课程场次。 */
@Serializable
internal data class SavedClassReminders(
    val isEnabled: Boolean = false,
    val leadTime: ClassReminderLeadTime = ClassReminderLeadTime.Minutes30,
    val dismissed: Set<ClassOccurrenceId> = emptySet(),
)

/**
 * 协调上课提醒偏好、划掉记录与课表排期，在变更或外部唤醒时交由平台 [ClassReminderEngine] 对齐通知。
 */
@SingleIn(AppScope::class)
@Inject
class ClassReminders(
    engine: PlatformFeature<ClassReminderEngine>,
    timetable: TimetableRepository,
    stores: JsonDataStoreFactory,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val engine = (engine as? PlatformFeature.Available)?.api

    /**
     * 当前平台能否安排上课提醒。
     *
     * 不能时，[syncOnChanges] 和 [sync] 什么也不做；检查、申请和打开系统权限的三个方法不能调用。
     */
    val isSupported: Boolean = this.engine != null

    private val store = stores.create(
        name = "class_reminders.json",
        defaultValue = SavedClassReminders(),
        serializer = SavedClassReminders.serializer(),
    )

    /** 串行化对齐：数据变化与系统唤醒可能同时到来，后一次要建立在前一次状态之上。 */
    private val syncLock = Mutex()

    private val inputs: Flow<SyncInputs> = combine(store.data, timetable.restoredSchedule) { saved, schedule ->
        val (terms, conflictChoices) = schedule
        SyncInputs(saved, terms.classOccurrences(conflictChoices, CampusZone))
    }.distinctUntilChanged()

    val preferences: Flow<ClassReminderPreferences> = store.data
        .map { ClassReminderPreferences(isEnabled = it.isEnabled, leadTime = it.leadTime) }
        .distinctUntilChanged()

    suspend fun setEnabled(isEnabled: Boolean) {
        update { it.copy(isEnabled = isEnabled) }
    }

    suspend fun setLeadTime(leadTime: ClassReminderLeadTime) {
        update { it.copy(leadTime = leadTime) }
    }

    /** 不再为 [id] 这次课提醒，顺带忘掉今天以前的课，记录不会越积越多。 */
    suspend fun dismiss(id: ClassOccurrenceId) {
        val today = Clock.System.now().toLocalDateTime(CampusZone).date
        update { saved ->
            val upcoming = saved.dismissed.filterTo(HashSet()) { it.startsAt.date >= today }
            saved.copy(dismissed = upcoming + id)
        }
        log.i { "Dismissed class reminder for ${id.tag}" }
    }

    /**
     * 进程启动时调用一次：在提醒设置、已划掉记录、课表或冲突置顶变化时自动重新对齐通知；
     * 每次进入前台也补排一轮，接上后台冻结或无法唤醒期间落下的提醒。
     */
    fun syncOnChanges(isForeground: Flow<Boolean>) {
        if (!isSupported) return
        scope.launch {
            inputs.repeatOnForeground(isForeground).collect { sync(it) }
        }
    }

    /** 按此刻的时间与课表对齐通知排程，会先等会话恢复。 */
    suspend fun sync() {
        if (!isSupported) return
        sync(inputs.first())
    }

    suspend fun checkMissingAccess(): List<ClassReminderAccess> = requireEngine().checkMissingAccess()

    suspend fun requestNotificationPermission(): Boolean = requireEngine().requestNotificationPermission()

    fun openAccessSettings(access: ClassReminderAccess) {
        requireEngine().openAccessSettings(access)
    }

    private suspend fun sync(inputs: SyncInputs) = syncLock.withLock {
        val saved = inputs.saved
        // 关掉提醒时一节课也不提醒，开着时去掉用户划掉的那几次。
        val reminded = if (saved.isEnabled) inputs.occurrences.filterNot { it.id in saved.dismissed } else emptyList()
        requireEngine().syncSchedule(leadTime = saved.leadTime, occurrences = reminded, now = Clock.System.now())
    }

    private fun requireEngine(): ClassReminderEngine =
        checkNotNull(engine) { "This platform cannot schedule class reminders" }

    /** 写入失败时保持原样：错过一次设置不值得让应用崩溃。 */
    private suspend fun update(transform: (SavedClassReminders) -> SavedClassReminders) {
        try {
            store.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not save class reminder settings: $cause" }
        }
    }

    private data class SyncInputs(val saved: SavedClassReminders, val occurrences: List<ClassOccurrence>)
}
