package com.illustar0.teishucan.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.text.format.DateFormat
import androidx.annotation.RequiresApi
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.getSystemService
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.repeatOnForeground
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.di.ApplicationScope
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
import kotlin.reflect.KClass
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private val log = Logger.withTag("TeishuCan.ClassWidget")

/** 同一轮广播或发布内复用刚算出的快照，避免多处同时启动会话时重复读取状态与重设闹钟。 */
private val FreshSnapshotWindow = 1.seconds

internal fun isSnapshotFresh(cachedElapsed: Duration?, nowElapsed: Duration): Boolean =
    cachedElapsed != null && nowElapsed - cachedElapsed in Duration.ZERO..FreshSnapshotWindow

/** 一种课程小组件的广播接收器 [receiver]、小组件类型 [widgetClass] 与惰性工厂 [createWidget]。 */
internal class ClassWidgetSpec(
    val receiver: KClass<out ClassWidgetReceiver>,
    val widgetClass: KClass<out ClassWidget>,
    val createWidget: () -> ClassWidget,
    val publishesSystemPreview: Boolean = true,
)

/** 一种课程小组件的广播接收器 [receiver] 与对应的绘制实例 [widget]。 */
internal data class ClassWidgetProvider<R, out W>(
    val receiver: R,
    val widget: W,
)

/** 桌面上已放置的一种课程小组件及其全部实例 ID [appWidgetIds]。 */
internal class PlacedClassWidget<out W>(
    val widget: W,
    val appWidgetIds: IntArray,
)

internal val ClassWidgetSpecs: List<ClassWidgetSpec> = listOf(
    ClassWidgetSpec(NextClassWidgetReceiver::class, NextClassWidget::class, ::NextClassWidget),
    ClassWidgetSpec(NextClassTimeWidgetReceiver::class, NextClassTimeWidget::class, ::NextClassTimeWidget),
    ClassWidgetSpec(TodayClassesWidgetReceiver::class, TodayClassesWidget::class, ::TodayClassesWidget),
    ClassWidgetSpec(
        MiuiNextClassWidgetReceiver::class,
        NextClassWidget::class,
        ::NextClassWidget,
        publishesSystemPreview = false,
    ),
    ClassWidgetSpec(
        MiuiNextClassTimeWidgetReceiver::class,
        NextClassTimeWidget::class,
        ::NextClassTimeWidget,
        publishesSystemPreview = false,
    ),
    ClassWidgetSpec(
        MiuiTodayClassesWidgetReceiver::class,
        TodayClassesWidget::class,
        ::TodayClassesWidget,
        publishesSystemPreview = false,
    ),
)

internal fun previewableWidgetSpecs(specs: List<ClassWidgetSpec>): List<ClassWidgetSpec> =
    specs.filter { it.publishesSystemPreview }

internal fun <R, W> resolvePlacedWidgets(
    providers: List<ClassWidgetProvider<R, W>>,
    idsOf: (R) -> IntArray,
): List<PlacedClassWidget<W>> = providers.mapNotNull { provider ->
    val ids = idsOf(provider.receiver)
    if (ids.isEmpty()) null else PlacedClassWidget(provider.widget, ids)
}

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
 * 小组件面板里的静态预览没有开机时钟，[elapsedRealtime] 为 null。
 */
internal data class WidgetMoment(val wallClock: Instant, val elapsedRealtime: Duration? = null)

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
    private val themes: ThemeRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val providers: List<ClassWidgetProvider<KClass<out ClassWidgetReceiver>, GlanceAppWidget>> =
        ClassWidgetSpecs.map { spec -> ClassWidgetProvider(spec.receiver, spec.createWidget()) }

    private val inputs: Flow<Inputs> = combine(
        timetable.restoredSchedule,
        session.restoredSignedOut,
        themes.settings,
        ::Inputs,
    ).distinctUntilChanged()

    /** 数据变化和闹钟可能同时到来，依次发布，下一次闹钟总按最后一次的内容排。 */
    private val publishLock = Mutex()

    /** 最近一次发布给桌面的内容；桌面上还没有课程小组件时为 null。 */
    private val latest = MutableStateFlow<ClassWidgetContent?>(null)

    /** 已发布的内容，供小组件会话存活期间跟随重组。 */
    internal val updates: Flow<ClassWidgetContent> = latest.filterNotNull()

    /**
     * 取此刻要画的快照并确保排上下一次闹钟：刚算过不久就直接复用；
     * 陈旧或尚未生成时按当前时刻重算一份，供系统单独更新某个小组件时同步状态，不反向惊动其他小组件。
     */
    internal suspend fun currentContent(): ClassWidgetContent = publishLock.withLock {
        val nowElapsed = SystemClock.elapsedRealtime().milliseconds
        val cached = latest.value
        if (cached != null && isSnapshotFresh(cached.moment.elapsedRealtime, nowElapsed)) {
            return@withLock cached
        }
        val content = contentOf(inputs.first())
        if (placedWidgets().isEmpty()) {
            clearSchedule()
        } else {
            latest.value = content
            scheduleRefresh(content.agenda.nextChangeAt.toInstant(CampusZone))
        }
        content
    }

    /** 系统小组件面板预览用的示例内容，随当前保存的主题和 [localizedContext] 的语言渲染。 */
    internal suspend fun previewContent(localizedContext: Context): ClassWidgetContent =
        previewWidgetContent(localizedContext, themes.settings.first())

    /**
     * 进程启动时调用一次：此后课表、冲突置顶、登录状态或主题一变就重绘小组件；
     * 每次进入前台也刷新一轮，补上后台冻结或闹钟漂移期间落下的更新，并在需要时同步系统面板里的小组件预览。
     */
    fun syncOnChanges(isForeground: Flow<Boolean>) {
        scope.launch {
            inputs.repeatOnForeground(isForeground).collect { publish(it) }
        }
        scope.launch {
            updatePreviews(onlyMissing = true)
            themes.settings
                .distinctUntilChangedBy { it.colorSettings() }
                .drop(1)
                .collect { updatePreviews() }
        }
    }

    /**
     * 在 Android 15 及以上向系统添加面板发布小组件预览。
     * 系统限制更新频率，常规启动只补齐尚未生成的预览（[onlyMissing] 为 true）；改了配色、语言、小时制或升级应用时才重推。
     */
    internal suspend fun updatePreviews(onlyMissing: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
        val glanceManager = GlanceAppWidgetManager(context)
        for (spec in previewableWidgetSpecs(ClassWidgetSpecs)) {
            val receiver = spec.receiver
            if (onlyMissing && appWidgetManager.hasHomeScreenPreview(ComponentName(context, receiver.java))) {
                continue
            }
            try {
                val result = glanceManager.setWidgetPreviews(receiver)
                if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_RATE_LIMITED) {
                    log.w { "Rate-limited while updating widget preview for ${receiver.simpleName}" }
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.w(cause) { "Could not update widget preview for ${receiver.simpleName}: $cause" }
            }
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
        val glanceManager = GlanceAppWidgetManager(context)
        for (group in placed) {
            for (appWidgetId in group.appWidgetIds) {
                val glanceId = try {
                    glanceManager.getGlanceIdBy(appWidgetId)
                } catch (cause: IllegalArgumentException) {
                    log.d(cause) { "Skipping widget $appWidgetId removed during refresh" }
                    continue
                }
                group.widget.update(context, glanceId)
            }
        }
        val nextRefreshAt = content.agenda.nextChangeAt.toInstant(CampusZone)
        scheduleRefresh(nextRefreshAt)
        log.i { "Updated ${placed.size} kinds of class widgets, next refresh at $nextRefreshAt" }
    }

    // 直接按接收器的 ComponentName 向系统查询实例 ID，不依赖 GlanceAppWidgetManager 的类名缓存，
    // 免得旧版混淆或类合并留下的持久化映射让升级后的刷新串台或漏更。
    private fun placedWidgets(): List<PlacedClassWidget<GlanceAppWidget>> {
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return emptyList()
        return resolvePlacedWidgets(providers) { receiver ->
            appWidgetManager.getAppWidgetIds(ComponentName(context, receiver.java))
        }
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

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun AppWidgetManager.hasHomeScreenPreview(provider: ComponentName): Boolean {
        val info = installedProviders.firstOrNull { it.provider == provider } ?: return false
        return info.generatedPreviewCategories and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0
    }

    private fun alarmManager(): AlarmManager = checkNotNull(context.getSystemService<AlarmManager>())

    private data class Inputs(
        val schedule: Pair<List<TimetableTerm>, List<ConflictChoice>>,
        val isSignedOut: Boolean,
        val theme: ThemeSettings,
    )
}

private fun ThemeSettings.colorSettings() = listOf(
    mode,
    isMonetEnabled,
    isWallpaperColorEnabled,
    seedColor,
    paletteStyle,
    effectiveColorSpec,
)
