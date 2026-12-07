package com.illustar0.teishucan.widget

import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentSize
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.AgendaLesson
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.PeriodMark
import com.illustar0.teishucan.platform.platformClassTimeSkeleton
import com.illustar0.teishucan.platform.platformLocalizedFormatter
import com.illustar0.teishucan.shared.R
import com.illustar0.teishucan.ui.component.LocalizedFormatter

/** 小组件内容四周的留白。 */
internal val WidgetPadding = 14.dp

/** 小标签和地点图标这类次要内容的不透明度。 */
internal const val LabelAlpha = 0.6f

private const val FreePeriodAlpha = 0.08f
private const val FinishedPeriodAlpha = 0.32f
private const val LaterPeriodAlpha = 0.42f

/** 节次条的尺寸规格：单节高 [segmentHeight]、同组间距 [segmentGap]、分隔圆点直径 [dotSize] 与圆点两侧留白 [separatorGap]。 */
internal data class PeriodStripSpec(
    val segmentHeight: Dp,
    val segmentGap: Dp,
    val dotSize: Dp,
    val separatorGap: Dp,
)

internal val RegularPeriodStripSpec = PeriodStripSpec(
    segmentHeight = 6.dp,
    segmentGap = 3.dp,
    dotSize = 4.dp,
    separatorGap = 6.dp,
)

internal val CompactPeriodStripSpec = PeriodStripSpec(
    segmentHeight = 5.dp,
    segmentGap = 2.dp,
    dotSize = 3.dp,
    separatorGap = 4.dp,
)

/** 按应用的语言取字符串。 */
@Composable
internal fun widgetString(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalContext.current.getString(id, *formatArgs)

/** 按系统的 12 或 24 小时制写出上下课的时刻。 */
@Composable
internal fun rememberClassTimeFormatter(): LocalizedFormatter {
    val context = LocalContext.current
    return remember(context) {
        platformLocalizedFormatter(platformClassTimeSkeleton(context), context.resources.configuration.locales[0])
    }
}

/**
 * 一段原生的 RemoteViews [views]，用来放 Glance 画不出来的东西，比如分段着色的文字、走秒的计时器。
 * [shouldFillWidth] 时横向占满，否则宽度跟着内容，这时 [views] 的根 View 也要跟着内容，
 * 不然 HyperOS 4 的 Rust + Flutter 桌面会把它撑到外面能给的最宽。
 */
@Composable
internal fun RemoteViewsSlot(
    views: RemoteViews,
    modifier: GlanceModifier = GlanceModifier,
    shouldFillWidth: Boolean = true,
) {
    Column(modifier) {
        AndroidRemoteViews(
            remoteViews = views,
            // Android 13 起，没写尺寸的 AndroidRemoteViews 外框默认占满宽高。外面这列按内容排时，
            // 占满宽度的外框不计入这列的宽度，整列就只有 0 宽，所以跟着内容时要明确写出来。
            modifier = if (shouldFillWidth) GlanceModifier.fillMaxWidth() else GlanceModifier.wrapContentSize(),
        )
        // HyperOS 4 的 Rust + Flutter 桌面会把紧跟在 AndroidRemoteViews 后面那个元素的文字、字号、背景等设置
        // 错套到上面那段 View 上。垫一个什么都不设置的空 Box，套过来的也是空的。
        // 小米我操你妈
        Box {}
    }
}

/** 没登录时的提示，措辞和应用首页一样。 */
@Composable
internal fun SignedOutNotice() {
    Column(GlanceModifier.fillMaxSize().padding(WidgetPadding)) {
        WidgetText(
            text = widgetString(R.string.widget_signed_out_title),
            style = widgetTextStyle(17.sp, isBold = true),
            maxLines = 2,
        )
        WidgetText(
            text = widgetString(R.string.widget_signed_out_summary),
            style = metaTextStyle(),
            modifier = GlanceModifier.padding(top = 2.dp),
        )
    }
}

/**
 * “下一节课”类小组件的内容：没登录、课表还没获取、没有课可展示时显示对应的提示，
 * 否则按 [dayOf] 挑出要展示的那一天交给 [shownDay]，选到明天时 isTomorrow 为 true。
 */
@Composable
internal fun NextClassContent(
    content: ClassWidgetContent,
    dayOf: (ClassAgenda.Known) -> AgendaDay?,
    shownDay: @Composable (day: AgendaDay, isTomorrow: Boolean) -> Unit,
) {
    val agenda = content.agenda
    when {
        content.isSignedOut -> SignedOutNotice()
        agenda is ClassAgenda.NotFetched -> NextClassHeadline(widgetString(R.string.widget_not_fetched))
        agenda is ClassAgenda.Known -> {
            val day = dayOf(agenda)
            if (day == null) NoNextClassNotice() else shownDay(day, day == agenda.tomorrow)
        }
    }
}

@Composable
private fun NoNextClassNotice() {
    NextClassHeadline(widgetString(R.string.widget_no_classes)) {
        WidgetText(text = widgetString(R.string.widget_no_classes_two_days), style = metaTextStyle(), maxLines = 1)
        WidgetText(
            text = widgetString(R.string.widget_enjoy_life),
            style = labelTextStyle(),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = 2.dp),
        )
    }
}

/** 没有课可展示时的版式：“下一节课”的小标签下面一行大字 [headline]，底部可以再放几行说明 [footer]。 */
@Composable
private fun NextClassHeadline(headline: String, footer: @Composable () -> Unit = {}) {
    Column(GlanceModifier.fillMaxSize().padding(WidgetPadding)) {
        WidgetText(text = widgetString(R.string.widget_next_class), style = labelTextStyle(), maxLines = 1)
        WidgetText(
            text = headline,
            style = widgetTextStyle(26.sp, isBold = true),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = 2.dp),
        )
        Spacer(GlanceModifier.defaultWeight())
        footer()
    }
}

/**
 * 在可用宽度 [availableWidth] 内排出 [groupSizes] 各段节次时，每一节胶囊的统一宽度。
 * 先扣掉全部组间圆点与组内间隔，再按总节数均分，无论一天是 10 节、11 节还是含午间加课，每一节都严格等宽。
 */
internal fun periodSegmentWidth(
    availableWidth: Dp,
    groupSizes: List<Int>,
    spec: PeriodStripSpec = RegularPeriodStripSpec,
): Dp {
    val activeGroups = groupSizes.filter { it > 0 }
    val periodCount = activeGroups.sum()
    if (periodCount <= 0) return 0.dp
    val separatorWidth = (spec.dotSize + spec.separatorGap * 2) * (activeGroups.size - 1)
    val internalGaps = spec.segmentGap * (periodCount - activeGroups.size)
    return ((availableWidth - separatorWidth - internalGaps) / periodCount).coerceAtLeast(0.dp)
}

/**
 * 节次条：[day] 的每一节画一小段，突出显示 [target] 这节课；按时段分组，组间用圆点隔开，每一节宽度严格相等。
 */
@Composable
internal fun PeriodStrip(
    day: AgendaDay,
    target: AgendaLesson?,
    width: Dp,
    modifier: GlanceModifier = GlanceModifier,
    spec: PeriodStripSpec = RegularPeriodStripSpec,
) {
    val colors = LocalWidgetColors.current
    val groups = day.dayParts.filter { !it.isEmpty() }
    val periodWidth = periodSegmentWidth(width, groups.map(IntRange::count), spec)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        groups.forEachIndexed { index, periods ->
            if (index > 0) {
                Box(GlanceModifier.padding(horizontal = spec.separatorGap)) {
                    TintedShape(R.drawable.widget_dot, colors.separator, GlanceModifier.size(spec.dotSize))
                }
            }
            // 每组单独成行，Glance 的单行最多只能放 10 个子元素。
            Row {
                for (period in periods) {
                    // 间隔放在外层留白里：背景会连留白一起涂满，不能直接加在色块上。
                    val gap = if (period == periods.first) 0.dp else spec.segmentGap
                    Box(GlanceModifier.padding(start = gap)) {
                        TintedShape(
                            shape = R.drawable.widget_pill,
                            color = colors.periodColor(day.markOf(period, target)),
                            modifier = GlanceModifier.width(periodWidth).height(spec.segmentHeight),
                        )
                    }
                }
            }
        }
    }
}

/** 节次条上 [mark] 这种节次的颜色。 */
internal fun WidgetColors.periodColor(mark: PeriodMark): DayNightColor = when (mark) {
    PeriodMark.Free -> content.withAlpha(FreePeriodAlpha)
    PeriodMark.Finished -> content.withAlpha(FinishedPeriodAlpha)
    PeriodMark.Focus -> primary
    PeriodMark.Later -> primary.withAlpha(LaterPeriodAlpha)
}

/** 涂成 [color] 的图形 [shape]。圆角在 Android 12 以前不起作用，所以用圆角图形，不用 cornerRadius。 */
@Composable
internal fun TintedShape(@DrawableRes shape: Int, color: DayNightColor, modifier: GlanceModifier = GlanceModifier) {
    Box(modifier.background(ImageProvider(shape), colorFilter = ColorFilter.tint(color.provider))) {}
}
