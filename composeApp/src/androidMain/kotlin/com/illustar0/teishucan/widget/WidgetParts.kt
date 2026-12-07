package com.illustar0.teishucan.widget

import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.wrapContentSize
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.platform.platformClassTimeSkeleton
import com.illustar0.teishucan.platform.platformLocalizedFormatter
import com.illustar0.teishucan.shared.R
import com.illustar0.teishucan.ui.component.LocalizedFormatter

/** 小组件四周的留白；5 列桌面上的窄格位改用 [CompactWidgetPadding]，给文字和节次条多腾出一点横向空间。 */
internal val WidgetPadding = 14.dp
internal val CompactWidgetPadding = 12.dp
internal val CompactCardMaxWidth = 150.dp

/** 两行高卡片预备的几档宽度：覆盖窄屏兜底、5 列 2×2、4 列 2×2、5 列 3×2 与 4×2。 */
internal val CardResponsiveWidths: List<Dp> = listOf(110.dp, 120.dp, 156.dp, 190.dp, 256.dp)

internal val Dp.isCompactCardWidth: Boolean
    get() = this < CompactCardMaxWidth

internal fun cardPadding(width: Dp): Dp = if (width.isCompactCardWidth) CompactWidgetPadding else WidgetPadding

internal fun cartesianSizes(widths: Iterable<Dp>, heights: Iterable<Dp>): Set<DpSize> = buildSet {
    for (width in widths) {
        for (height in heights) {
            add(DpSize(width, height))
        }
    }
}

/** 小标签和地点图标这类次要内容的不透明度。 */
internal const val LabelAlpha = 0.6f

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
    val padding = cardPadding(LocalSize.current.width)
    Column(GlanceModifier.fillMaxSize().padding(padding)) {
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
    val padding = cardPadding(LocalSize.current.width)
    Column(GlanceModifier.fillMaxSize().padding(padding)) {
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

/** 涂成 [color] 的图形 [shape]。圆角在 Android 12 以前不起作用，所以用圆角图形，不用 cornerRadius。 */
@Composable
internal fun TintedShape(@DrawableRes shape: Int, color: DayNightColor, modifier: GlanceModifier = GlanceModifier) {
    Box(modifier.background(ImageProvider(shape), colorFilter = ColorFilter.tint(color.provider))) {}
}
