package com.illustar0.teishucan.widget

import android.text.format.DateUtils
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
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

/** 大号时刻后面小字“下课”的不透明度。 */
private const val UnitAlpha = 0.7f

/**
 * 大号时刻和后面的小字底边对齐时，小字要抬高多少才和大字落在同一条基线上。
 * 文字底边到基线的距离约为字号的 0.27 倍，两种字号差 26sp，约 7dp。
 */
private val UnitBaselineLift = 7.dp

/** “下一节课 · 时间”：把开始时间放大，顶上一行倒计时，适合只关心几点出门的人。 */
internal class NextClassTimeWidget : ClassWidget() {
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
    Column(modifier = GlanceModifier.fillMaxSize().padding(WidgetPadding)) {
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
        Row(modifier = GlanceModifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            WidgetText(
                text = time.format(if (isOngoing) entry.endTime else entry.startTime),
                style = widgetTextStyle(40.sp, isBold = true),
                maxLines = 1,
            )
            if (isOngoing) {
                WidgetText(
                    text = widgetString(R.string.widget_class_ends),
                    style = widgetTextStyle(14.sp, alpha = UnitAlpha),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(start = 4.dp, bottom = UnitBaselineLift),
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        WidgetText(text = entry.title, style = widgetTextStyle(15.sp, isBold = true), maxLines = 1)
        PlaceAndPeriods(entry, day.units, modifier = GlanceModifier.padding(top = 2.dp))
    }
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
