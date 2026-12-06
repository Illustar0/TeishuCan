package com.illustar0.teishucan.widget

import android.app.AlarmManager
import android.content.Context
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.getSystemService
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.classAgendaAt
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private val log = Logger.withTag("TeishuCan.ClassWidget")

/** 没有精确闹钟权限时，刷新最多推迟多久。Android 12 起系统不接受更短的时间窗。 */
private val InexactRefreshWindow = 10.minutes

/** 课程小组件要展示的内容，几种小组件共用这一份。 */
internal data class ClassWidgetContent(
    val agenda: ClassAgenda,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
)

/**
 * 让桌面上的课程小组件跟上课表、登录状态和主题，它们一变就重绘。时间走到下一节课开始、下课或零点时，
 * 内容也会变，由闹钟唤起 [refresh] 再重绘一次。
 */
@SingleIn(AppScope::class)
@Inject
class ClassWidgets(
    private val context: Context,
    timetable: TimetableRepository,
    session: ZzuSession,
    themes: ThemeRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** 各种课程小组件，只用来查找、更新桌面上的实例。 */
    private val widgets: List<GlanceAppWidget> = listOf(NextClassWidget(), NextClassTimeWidget(), TodayClassesWidget())

    private val inputs: Flow<Inputs> = combine(
        timetable.restoredSchedule,
        // 等会话恢复完再画，免得先闪一下“未登录”。
        session.account.filter { it != AccountState.Restoring }.map { it == AccountState.SignedOut },
        themes.settings,
        ::Inputs,
    ).distinctUntilChanged()

    /** 每次 [refresh] 加一，让 [content] 按新的时刻重算。 */
    private val refreshCount = MutableStateFlow(0)

    /** 数据变化和闹钟可能同时到来，依次发布，下一次闹钟总按最后一次的内容排。 */
    private val publishLock = Mutex()

    /** 此刻要展示的内容。小组件绘制时收集它，数据变化或刷新时跟着重组。 */
    internal val content: Flow<ClassWidgetContent> = combine(inputs, refreshCount) { inputs, _ ->
        val (terms, conflictChoices) = inputs.schedule
        val now = Clock.System.now().toLocalDateTime(CampusZone)
        ClassWidgetContent(terms.classAgendaAt(now, conflictChoices), inputs.isSignedOut, inputs.theme)
    }.distinctUntilChanged()

    /** 进程启动时调用一次，此后课表、冲突置顶、登录状态或主题一变就重绘小组件。 */
    fun syncOnChanges() {
        scope.launch { inputs.collect { publish() } }
    }

    /** 按此刻的时间重绘小组件，并排上下一次刷新的闹钟。 */
    suspend fun refresh() {
        refreshCount.update { it + 1 }
        publish()
    }

    private suspend fun publish() = publishLock.withLock {
        val manager = GlanceAppWidgetManager(context)
        val placed = widgets.filter { manager.getGlanceIds(it.javaClass).isNotEmpty() }
        if (placed.isEmpty()) {
            alarmManager().cancel(ClassWidgetRefreshReceiver.refreshIntent(context))
            log.i { "No class widgets placed, cancelled the refresh alarm" }
            return@withLock
        }
        placed.forEach { it.updateAll(context) }
        val nextRefreshAt = content.first().agenda.nextChangeAt.toInstant(CampusZone)
        scheduleRefresh(nextRefreshAt)
        log.i { "Updated ${placed.size} kinds of class widgets, next refresh at $nextRefreshAt" }
    }

    private fun scheduleRefresh(at: Instant) {
        val alarmManager = alarmManager()
        val operation = ClassWidgetRefreshReceiver.refreshIntent(context)
        val triggerAtMillis = at.toEpochMilliseconds()
        // 屏幕关着时没人看得到小组件，不必唤醒设备；设备醒来时，过了时刻的闹钟会马上送达。
        if (AlarmManagerCompat.canScheduleExactAlarms(alarmManager)) {
            AlarmManagerCompat.setExact(alarmManager, AlarmManager.RTC, triggerAtMillis, operation)
        } else {
            val windowMillis = InexactRefreshWindow.inWholeMilliseconds
            alarmManager.setWindow(AlarmManager.RTC, triggerAtMillis, windowMillis, operation)
        }
    }

    private fun alarmManager(): AlarmManager = checkNotNull(context.getSystemService<AlarmManager>())

    private data class Inputs(
        val schedule: Pair<List<TimetableTerm>, List<ConflictChoice>>,
        val isSignedOut: Boolean,
        val theme: ThemeSettings,
    )
}
