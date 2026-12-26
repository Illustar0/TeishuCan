package com.illustar0.teishucan.widget

import android.content.Context
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.LessonProgress
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.labelOf
import com.illustar0.teishucan.shared.R
import kotlin.time.Instant
import kotlinx.datetime.toInstant

/** 时刻的最大和最小字号（sp）：够宽时保持大号，窄格位下跟着缩小。 */
private const val MaxTimeFontSizeSp = 40f
private const val MinTimeFontSizeSp = 18f

/** 大号时刻后面小字“下课”的最大和最小字号（sp），最小字号同其他自适应行。 */
private const val MaxUnitFontSizeSp = 14f
private const val MinUnitFontSizeSp = 10f

/** 金额前缀（如 `¥`）的最大和最小字号（sp），以及与主数值之间的间隔。 */
internal const val MaxPrefixFontSizeSp = 17f
internal const val MinPrefixFontSizeSp = 11f
private const val PrefixAlpha = 0.72f
internal val PrefixGap = 2.dp

/** 大号时刻后面小字“下课”的不透明度。 */
private const val UnitAlpha = 0.7f

/** 大号时刻和后面的小字之间的水平间隔。 */
private val UnitGap = 4.dp

/**
 * 桌面实际渲染的字体可能比应用侧量出的略宽，按可用宽度的这个比例留出余量，
 * 免得“下课”在窄格位边缘被裁成省略号。
 */
private const val WidthSafetyFactor = 0.94f

/** 文字底边到基线的距离约占字号的这个比例，用来把小字抬高到和大字同一条基线上。 */
private const val BaselineDepthRatio = 0.27f

/** 满字号下量出的时刻宽度 [timeWidth]、后缀宽度 [unitWidth]（没有后缀时为 0），以及当前字体缩放 [fontScale]，宽度单位为 dp。 */
internal data class TimeLineMetrics(
    val timeWidth: Float,
    val unitWidth: Float = 0f,
    val fontScale: Float = 1f,
)

/** 时刻行的排布结果：时刻字号 [timeFontSizeSp]、后缀字号 [unitFontSizeSp]（sp）和让后缀对齐基线的抬高量 [unitBaselineLiftDp]（dp）。 */
internal data class TimeLineTypography(
    val timeFontSizeSp: Float,
    val unitFontSizeSp: Float,
    val unitBaselineLiftDp: Float,
)

internal val NextClassTimeResponsiveSizes = cartesianSizes(CardResponsiveWidths, listOf(110.dp))

/** “下一节课 · 时间”：把开始时间放大，顶上一行倒计时，适合只关心几点出门的人。 */
internal class NextClassTimeWidget : ClassWidget() {
    // 高矮差异由中间的留白消化，只需按宽度分出几档，提前算好时刻与后缀的字号交给桌面。
    override val sizeMode: SizeMode = SizeMode.Responsive(NextClassTimeResponsiveSizes)

    override val previewSizeMode: PreviewSizeMode = SquareWidgetPreviewSizes

    @Composable
    override fun Content(content: ClassWidgetContent) {
        NextClassContent(content, ClassAgenda.Known::shownDay) { day, isTomorrow ->
            NextClassTimeCard(day, isTomorrow, content.moment)
        }
    }
}

class NextClassTimeWidgetReceiver : ClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassTimeWidget()
}

/**
 * 上课前显示开始时刻和距上课的倒计时，上课时换成下课时刻和距下课的倒计时，倒计时从 [moment] 这一刻起算。
 * 明天的课不倒计时，只标上“明天”。
 */
@Composable
private fun NextClassTimeCard(day: AgendaDay, isTomorrow: Boolean, moment: WidgetMoment) {
    val lesson = checkNotNull(day.focus) { "The shown day has no class to focus on" }
    val entry = lesson.entry
    val isOngoing = lesson.progress == LessonProgress.Ongoing
    val colors = LocalWidgetColors.current
    val time = rememberClassTimeFormatter()
    val timeText = time.format(if (isOngoing) entry.endTime else entry.startTime)
    val unitText = if (isOngoing) widgetString(R.string.widget_class_ends) else null
    val width = LocalSize.current.width
    val padding = cardPadding(width)
    val contentWidth = (width - padding * 2).coerceAtLeast(0.dp)
    val typography = fitTimeLineTypography(
        metrics = LocalContext.current.measureTimeLineMetrics(timeText, unitText),
        availableWidth = contentWidth.value,
    )
    Column(modifier = GlanceModifier.fillMaxSize().padding(padding)) {
        when {
            isTomorrow -> WidgetText(
                text = widgetString(R.string.widget_tomorrow),
                style = widgetTextStyle(12.sp, color = colors.primary),
                maxLines = 1,
            )
            isOngoing -> Countdown(
                format = R.string.widget_in_class_countdown,
                target = entry.endsAt.toInstant(CampusZone),
                moment = moment,
                color = colors.primary,
            )
            else -> Countdown(
                format = R.string.widget_next_countdown,
                target = entry.startsAt.toInstant(CampusZone),
                moment = moment,
                color = colors.content.withAlpha(LabelAlpha),
            )
        }
        ValueUnitRow(
            valueText = timeText,
            unitText = unitText,
            typography = typography,
            modifier = GlanceModifier.padding(top = 4.dp),
        )
        Spacer(GlanceModifier.defaultWeight())
        WidgetText(text = entry.title, style = widgetTextStyle(15.sp, isBold = true), maxLines = 1)
        PlaceAndPeriods(entry, day.units, modifier = GlanceModifier.padding(top = 2.dp))
    }
}

/** 大号数值与可选基线对齐单位组成的单行主视觉。 */
@Composable
internal fun ValueUnitRow(
    valueText: String,
    unitText: String?,
    typography: TimeLineTypography,
    modifier: GlanceModifier = GlanceModifier,
    valueColor: DayNightColor = LocalWidgetColors.current.content,
    unitAlpha: Float = UnitAlpha,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        WidgetText(
            text = valueText,
            style = widgetTextStyle(typography.timeFontSizeSp.sp, isBold = true, color = valueColor),
            maxLines = 1,
        )
        if (unitText != null) {
            WidgetText(
                text = unitText,
                style = widgetTextStyle(
                    typography.unitFontSizeSp.sp,
                    alpha = unitAlpha,
                    color = valueColor,
                ),
                maxLines = 1,
                modifier = GlanceModifier.padding(
                    start = UnitGap,
                    bottom = typography.unitBaselineLiftDp.dp,
                ),
            )
        }
    }
}

/** 基线对齐的小号前缀（如人民币符号 `¥`）与大号主数值组成的单行主视觉。 */
@Composable
internal fun PrefixValueRow(
    prefixText: String,
    valueText: String,
    typography: TimeLineTypography,
    modifier: GlanceModifier = GlanceModifier,
    valueColor: DayNightColor = LocalWidgetColors.current.content,
    prefixAlpha: Float = PrefixAlpha,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        WidgetText(
            text = prefixText,
            style = widgetTextStyle(
                typography.unitFontSizeSp.sp,
                alpha = prefixAlpha,
                isBold = true,
                color = valueColor,
            ),
            maxLines = 1,
            modifier = GlanceModifier.padding(
                end = PrefixGap,
                bottom = typography.unitBaselineLiftDp.dp,
            ),
        )
        WidgetText(
            text = valueText,
            style = widgetTextStyle(typography.timeFontSizeSp.sp, isBold = true, color = valueColor),
            maxLines = 1,
        )
    }
}

/** 按 [availableWidth]（dp）和满字号度量 [metrics] 算出放得下的主数值字号、前后缀字号及基线抬高量。 */
internal fun fitTimeLineTypography(
    metrics: TimeLineMetrics,
    availableWidth: Float,
    maxTimeFontSizeSp: Float = MaxTimeFontSizeSp,
    minTimeFontSizeSp: Float = MinTimeFontSizeSp,
    maxUnitFontSizeSp: Float = MaxUnitFontSizeSp,
    minUnitFontSizeSp: Float = MinUnitFontSizeSp,
    unitGapDp: Float = UnitGap.value,
): TimeLineTypography {
    val hasUnit = metrics.unitWidth > 0f
    val budget = (availableWidth * WidthSafetyFactor - if (hasUnit) unitGapDp else 0f).coerceAtLeast(0f)
    val naturalWidth = metrics.timeWidth + if (hasUnit) metrics.unitWidth else 0f
    if (naturalWidth <= budget) {
        return timeLineTypography(maxTimeFontSizeSp, maxUnitFontSizeSp, metrics.fontScale)
    }
    val rawScale = if (naturalWidth > 0f) budget / naturalWidth else 1f
    val unitSizeSp = if (hasUnit) {
        (maxUnitFontSizeSp * rawScale).coerceIn(minUnitFontSizeSp, maxUnitFontSizeSp)
    } else {
        maxUnitFontSizeSp
    }
    val actualUnitWidth = if (hasUnit) metrics.unitWidth * (unitSizeSp / maxUnitFontSizeSp) else 0f
    val timeBudget = (budget - actualUnitWidth).coerceAtLeast(0f)
    val timeSizeSp = if (metrics.timeWidth > 0f) {
        (maxTimeFontSizeSp * (timeBudget / metrics.timeWidth)).coerceIn(minTimeFontSizeSp, maxTimeFontSizeSp)
    } else {
        maxTimeFontSizeSp
    }
    return timeLineTypography(timeSizeSp, unitSizeSp, metrics.fontScale)
}

private fun timeLineTypography(timeSizeSp: Float, unitSizeSp: Float, fontScale: Float): TimeLineTypography {
    val baselineLiftDp = (timeSizeSp - unitSizeSp).coerceAtLeast(0f) * BaselineDepthRatio * fontScale
    return TimeLineTypography(
        timeFontSizeSp = timeSizeSp,
        unitFontSizeSp = unitSizeSp,
        unitBaselineLiftDp = baselineLiftDp,
    )
}

/** 用实际渲染所用的布局量出满字号下的主数值宽度和后缀宽度（dp）。 */
internal fun Context.measureTimeLineMetrics(
    timeText: String,
    unitText: String?,
    maxTimeFontSizeSp: Float = MaxTimeFontSizeSp,
): TimeLineMetrics = measureAffixValueMetrics(
    valueText = timeText,
    affixText = unitText,
    maxValueFontSizeSp = maxTimeFontSizeSp,
    maxAffixFontSizeSp = MaxUnitFontSizeSp,
    affixLayout = R.layout.widget_text_medium,
)

/** 用实际渲染所用的粗体布局量出满字号下的金额前缀（如 `¥`）与主数值宽度（dp）。 */
internal fun Context.measurePrefixValueMetrics(
    prefixText: String,
    valueText: String,
    maxValueFontSizeSp: Float,
    maxPrefixFontSizeSp: Float = MaxPrefixFontSizeSp,
): TimeLineMetrics = measureAffixValueMetrics(
    valueText = valueText,
    affixText = prefixText,
    maxValueFontSizeSp = maxValueFontSizeSp,
    maxAffixFontSizeSp = maxPrefixFontSizeSp,
    affixLayout = R.layout.widget_text_bold,
)

private fun Context.measureAffixValueMetrics(
    valueText: String,
    affixText: String?,
    maxValueFontSizeSp: Float,
    maxAffixFontSizeSp: Float,
    @LayoutRes affixLayout: Int,
): TimeLineMetrics {
    val inflater = LayoutInflater.from(this)
    val parent = FrameLayout(this)
    val density = resources.displayMetrics.density
    val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    fun measureWidthDp(@LayoutRes layout: Int, text: String, fontSizeSp: Float): Float {
        val view = inflater.inflate(layout, parent, false) as TextView
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
        view.maxLines = 1
        view.text = text
        view.measure(unspecified, unspecified)
        return view.measuredWidth / density
    }
    return TimeLineMetrics(
        timeWidth = measureWidthDp(R.layout.widget_text_bold, valueText, maxValueFontSizeSp),
        unitWidth = affixText?.let { measureWidthDp(affixLayout, it, maxAffixFontSizeSp) } ?: 0f,
        fontScale = resources.configuration.fontScale,
    )
}

/**
 * 一行倒计时，[format] 里的 %s 换成离 [target] 还有多久，由桌面自己走秒，不用应用每秒推送。
 * 系统计时器按开机时长走，所以由 [moment] 换算出开机时长；改了时钟或重启后，
 * [ClassWidgetRefreshReceiver] 会按新的时刻重画一次。小组件面板里的预览没有开机时钟，直接写出静态时长。
 * HyperOS 4 的 Rust + Flutter 桌面不按开机时长走这种计时器，显示的时间会多出约开机时长，应用这边补不了。
 */
@Composable
private fun Countdown(@StringRes format: Int, target: Instant, moment: WidgetMoment, color: DayNightColor) {
    val context = LocalContext.current
    val remaining = target - moment.wallClock
    val elapsedRealtime = moment.elapsedRealtime
    val views = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        if (elapsedRealtime != null) {
            val base = (elapsedRealtime + remaining).inWholeMilliseconds
            setChronometer(R.id.widget_countdown, base, context.getString(format), true)
            setChronometerCountDown(R.id.widget_countdown, true)
        } else {
            val formatted = DateUtils.formatElapsedTime(remaining.inWholeSeconds.coerceAtLeast(0))
            setTextViewText(R.id.widget_countdown, context.getString(format, formatted))
        }
        setTextColor(R.id.widget_countdown, color, context)
    }
    RemoteViewsSlot(views)
}

/** 课在哪、第几节，如“北3_412 · 第 5–6 节”，前面带地点图标；没有地点时只写节次，也不带图标。 */
@Composable
private fun PlaceAndPeriods(
    entry: TimetableEntry,
    units: List<ScheduleUnit>,
    modifier: GlanceModifier = GlanceModifier,
) {
    val startLabel = units.labelOf(entry.startPeriod)
    val periods = if (entry.periodSpan > 1) {
        widgetString(R.string.widget_period_range, startLabel, units.labelOf(entry.lastPeriod))
    } else {
        widgetString(R.string.widget_period, startLabel)
    }
    val place = entry.location?.takeIf { it.isNotBlank() }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (place == null) {
            WidgetText(text = periods, style = labelTextStyle(), maxLines = 1)
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_location),
                contentDescription = null,
                modifier = GlanceModifier.size(12.dp),
                colorFilter = ColorFilter.tint(LocalWidgetColors.current.content.withAlpha(LabelAlpha).provider),
            )
            WidgetText(
                text = widgetString(R.string.widget_location_periods, place, periods),
                style = labelTextStyle(),
                maxLines = 1,
                modifier = GlanceModifier.padding(start = 6.dp),
            )
        }
    }
}
