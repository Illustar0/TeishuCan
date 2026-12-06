package com.illustar0.teishucan.widget

import android.app.AlarmManager
import android.content.Context
import android.os.SystemClock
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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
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

/** 课程小组件要展示的内容，几种小组件共用这一份。[agenda] 是按 [moment] 这一刻算出来的。 */
internal data class ClassWidgetContent(
    val agenda: ClassAgenda,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
    val moment: WidgetMoment,
)

/**
 * 同一刻的墙上时间 [wallClock] 和开机时长 [elapsedRealtime]。系统计时器按开机时长走，
 * 墙上时间却会被用户或网络校时拨动，所以每次刷新都重新取这一对，再换算计时器的起点。
 */
internal data class WidgetMoment(val wallClock: Instant, val elapsedRealtime: Duration) {
    /** 墙上时间 [instant] 那一刻的开机时长。 */
    fun elapsedRealtimeAt(instant: Instant): Duration = elapsedRealtime + (instant - wallClock)
}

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

    /**
     * 此刻要展示的内容。小组件绘制时收集它，数据变化或刷新时跟着重组。
     * 每一份都带着新的此刻，所以改了时钟后即使课表没变也会重组，倒计时的起点跟着重算。
     */
    internal val content: Flow<ClassWidgetContent> = combine(inputs, refreshCount) { inputs, _ ->
        val (terms, conflictChoices) = inputs.schedule
        val moment = WidgetMoment(Clock.System.now(), SystemClock.elapsedRealtime().milliseconds)
        val agenda = terms.classAgendaAt(moment.wallClock.toLocalDateTime(CampusZone), conflictChoices)
        ClassWidgetContent(agenda, inputs.isSignedOut, inputs.theme, moment)
    }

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
