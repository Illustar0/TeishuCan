package com.illustar0.teishucan.widget

import android.app.AlarmManager
import android.content.Context
import android.os.SystemClock
import android.text.format.DateFormat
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
import com.illustar0.teishucan.platform.appLocale
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private val log = Logger.withTag("TeishuCan.ClassWidget")

/** 课程小组件要展示的内容，几种小组件共用这一份。[agenda] 是按 [moment] 这一刻算出来的。 */
internal data class ClassWidgetContent(
    val agenda: ClassAgenda,
    val isSignedOut: Boolean,
    val theme: ThemeSettings,
    val moment: WidgetMoment,
    val locale: Locale,
    val is24Hour: Boolean,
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

    /** 数据变化和闹钟可能同时到来，依次发布，下一次闹钟总按最后一次的内容排。 */
    private val publishLock = Mutex()

    /** 最近一次发布给桌面的内容；桌面上还没有课程小组件时为 null。 */
    private val latest = MutableStateFlow<ClassWidgetContent?>(null)

    /** 已发布的内容，供小组件会话存活期间跟随重组。 */
    internal val updates: Flow<ClassWidgetContent> = latest.filterNotNull()

    /** 取当前要画的内容：已有发布的就直接用，冷启动首帧还没发布完时现算一份。 */
    internal suspend fun currentContent(): ClassWidgetContent = latest.value ?: contentOf(inputs.first())

    /**
     * 进程启动时调用一次：此后课表、冲突置顶、登录状态或主题一变就重绘小组件；
     * 每次进入前台也刷新一轮，补上后台冻结或闹钟漂移期间落下的更新。
     */
    fun syncOnChanges(isForeground: Flow<Boolean>) {
        val foregroundTurns = isForeground.distinctUntilChanged()
            .runningFold(0) { turns, foreground -> if (foreground) turns + 1 else turns }
            .distinctUntilChanged()
        scope.launch {
            combine(inputs, foregroundTurns) { current, _ -> current }
                .collect { publish(it) }
        }
    }

    /** 按此刻的时间重绘小组件，并排上下一次刷新的闹钟。 */
    suspend fun refresh() {
        publish(inputs.first())
    }

    /** 某种小组件全部移走后检查：桌面上一个课程小组件都不剩时取消闹钟。 */
    internal suspend fun stopIfEmpty() = publishLock.withLock {
        if (placedWidgets().isEmpty()) clearSchedule()
    }

    private suspend fun publish(inputs: Inputs) = publishLock.withLock {
        val placed = placedWidgets()
        if (placed.isEmpty()) {
            clearSchedule()
            return@withLock
        }
        val content = contentOf(inputs)
        latest.value = content
        placed.forEach { it.updateAll(context) }
        val nextRefreshAt = content.agenda.nextChangeAt.toInstant(CampusZone)
        scheduleRefresh(nextRefreshAt)
        log.i { "Updated ${placed.size} kinds of class widgets, next refresh at $nextRefreshAt" }
    }

    private suspend fun placedWidgets(): List<GlanceAppWidget> {
        val manager = GlanceAppWidgetManager(context)
        return widgets.filter { manager.getGlanceIds(it.javaClass).isNotEmpty() }
    }

    private fun clearSchedule() {
        latest.value = null
        alarmManager().cancel(ClassWidgetRefreshReceiver.refreshIntent(context))
        log.i { "No class widgets placed, cancelled the refresh alarm" }
    }

    private fun contentOf(inputs: Inputs): ClassWidgetContent {
        val (terms, conflictChoices) = inputs.schedule
        val moment = WidgetMoment(Clock.System.now(), SystemClock.elapsedRealtime().milliseconds)
        val agenda = terms.classAgendaAt(moment.wallClock.toLocalDateTime(CampusZone), conflictChoices)
        return ClassWidgetContent(
            agenda = agenda,
            isSignedOut = inputs.isSignedOut,
            theme = inputs.theme,
            moment = moment,
            locale = context.appLocale(),
            is24Hour = DateFormat.is24HourFormat(context),
        )
    }

    private fun scheduleRefresh(at: Instant) {
        val alarmManager = alarmManager()
        val operation = ClassWidgetRefreshReceiver.refreshIntent(context)
        val triggerAtMillis = at.toEpochMilliseconds()
        // 屏幕关着时没人看得到小组件，不必唤醒设备；设备醒来时，过了时刻的闹钟会马上送达。
        // 允许在空闲时触发，不然开启省电模式后系统会把闹钟推迟一整年。
        if (AlarmManagerCompat.canScheduleExactAlarms(alarmManager)) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(alarmManager, AlarmManager.RTC, triggerAtMillis, operation)
        } else {
            AlarmManagerCompat.setAndAllowWhileIdle(alarmManager, AlarmManager.RTC, triggerAtMillis, operation)
        }
    }

    private fun alarmManager(): AlarmManager = checkNotNull(context.getSystemService<AlarmManager>())

    private data class Inputs(
        val schedule: Pair<List<TimetableTerm>, List<ConflictChoice>>,
        val isSignedOut: Boolean,
        val theme: ThemeSettings,
    )
}
