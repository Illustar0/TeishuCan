package com.illustar0.teishucan.widget

import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.illustar0.teishucan.domain.AgendaDay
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

private const val MetaAlpha = 0.8f

private const val FreePeriodAlpha = 0.08f
private const val FinishedPeriodAlpha = 0.32f
private const val LaterPeriodAlpha = 0.42f

private val PeriodHeight = 6.dp
private val PeriodGap = 3.dp
private val SeparatorDotSize = 4.dp
private val SeparatorGap = 6.dp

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

/** 小组件文字的样式。RemoteViews 的字重只有几档，设计稿里的 500 用 Medium，600 用 Bold。 */
@Composable
internal fun widgetTextStyle(
    fontSize: TextUnit,
    alpha: Float = 1f,
    isBold: Boolean = false,
    color: DayNightColor = LocalWidgetColors.current.content,
): TextStyle = TextStyle(
    color = color.withAlpha(alpha).provider,
    fontSize = fontSize,
    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
)

/** “下一节课”这类小标签。 */
@Composable
internal fun labelTextStyle(): TextStyle = widgetTextStyle(12.sp, alpha = LabelAlpha)

/** 时间、地点这类说明文字。 */
@Composable
internal fun metaTextStyle(fontSize: TextUnit = 13.sp): TextStyle = widgetTextStyle(fontSize, alpha = MetaAlpha)

/** 一段原生的 RemoteViews [views]，横向占满，用来放 Glance 画不出来的东西，比如分段着色的文字、走秒的计时器。 */
@Composable
internal fun RemoteViewsSlot(views: RemoteViews, modifier: GlanceModifier = GlanceModifier) {
    Column(modifier) {
        AndroidRemoteViews(remoteViews = views, modifier = GlanceModifier.fillMaxWidth())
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
        Text(
            text = widgetString(R.string.widget_signed_out_title),
            style = widgetTextStyle(17.sp, isBold = true),
            maxLines = 2,
        )
        Text(
            text = widgetString(R.string.widget_signed_out_summary),
            style = metaTextStyle(),
            modifier = GlanceModifier.padding(top = 2.dp),
        )
    }
}

/**
 * “下一节课”类小组件的内容：没登录、课表还没获取、今明两天都没有课时显示对应的提示，
 * 否则交给 [shownDay] 画出要展示的那一天，今天的课已经上完时 isTomorrow 为 true。
 */
@Composable
internal fun NextClassContent(
    content: ClassWidgetContent,
    shownDay: @Composable (day: AgendaDay, isTomorrow: Boolean) -> Unit,
) {
    val agenda = content.agenda
    when {
        content.isSignedOut -> SignedOutNotice()
        agenda is ClassAgenda.NotFetched -> NextClassHeadline(widgetString(R.string.widget_not_fetched))
        agenda is ClassAgenda.Known -> {
            val day = agenda.shownDay
            if (day == null) NoNextClassNotice() else shownDay(day, day == agenda.tomorrow)
        }
    }
}

@Composable
private fun NoNextClassNotice() {
    NextClassHeadline(widgetString(R.string.widget_no_classes)) {
        Text(text = widgetString(R.string.widget_no_classes_two_days), style = metaTextStyle(), maxLines = 1)
        Text(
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
        Text(text = widgetString(R.string.widget_next_class), style = labelTextStyle(), maxLines = 1)
        Text(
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
 * 节次条：[day] 的每一节画一小段，按上午、下午、晚上分组，组间用圆点隔开，各组按节数分 [width]，和首页的节次条一样。
 * Glance 只能平分宽度，排不出按节数分的比例，所以每段多宽要自己算。
 */
@Composable
internal fun PeriodStrip(day: AgendaDay, width: Dp, modifier: GlanceModifier = GlanceModifier) {
    val colors = LocalWidgetColors.current
    val groups = day.dayParts
    val separatorWidth = SeparatorDotSize + SeparatorGap * 2
    val groupsWidth = (width - separatorWidth * (groups.size - 1)).coerceAtLeast(0.dp)
    val periodCount = groups.sumOf { it.count() }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        groups.forEachIndexed { index, periods ->
            if (index > 0) {
                Box(GlanceModifier.padding(horizontal = SeparatorGap)) {
                    TintedShape(R.drawable.widget_dot, colors.separator, GlanceModifier.size(SeparatorDotSize))
                }
            }
            val groupWidth = groupsWidth * periods.count() / periodCount
            val periodWidth = (groupWidth - PeriodGap * (periods.count() - 1)) / periods.count()
            // 每组单独成行，Glance 的一行最多只能放 10 个元素。
            Row {
                for (period in periods) {
                    // 间隔放在外层的留白里：背景会连留白一起涂满，不能直接加在色块上。
                    val gap = if (period == periods.first) 0.dp else PeriodGap
                    Box(GlanceModifier.padding(start = gap)) {
                        TintedShape(
                            shape = R.drawable.widget_pill,
                            color = colors.periodColor(day.markOf(period)),
                            modifier = GlanceModifier.width(periodWidth).height(PeriodHeight),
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
