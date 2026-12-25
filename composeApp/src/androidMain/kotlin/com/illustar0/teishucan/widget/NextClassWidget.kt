package com.illustar0.teishucan.widget

import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.shared.R

/** 课程名下面那行时间和课程名的间隔。 */
private val MetaTopGap = 2.dp

private const val RegularTitleFontSizeSp = 21f
private const val CompactTitleFontSizeSp = 19f
private val RegularStripTopGap = 10.dp
private val CompactStripTopGap = 8.dp

internal val NextClassResponsiveSizes = cartesianSizes(CardResponsiveWidths, listOf(110.dp))

/** “下一节课”卡片：接下来要上的课叫什么、几点、在哪，以及那天的节次条，已经开始的课随之退场，和应用首页的卡片一脉相承。 */
internal class NextClassWidget : ClassWidget() {
    // 高矮差异由中间的留白消化，只需按常见网格宽度提前画好几档布局交给桌面，拖边框时由桌面就地切换。
    override val sizeMode: SizeMode = SizeMode.Responsive(NextClassResponsiveSizes)

    override val previewSizeMode: PreviewSizeMode = SquareWidgetPreviewSizes

    @Composable
    override fun Content(content: ClassWidgetContent) {
        NextClassContent(content, ClassAgenda.Known::nextDay) { day, isTomorrow ->
            NextClassCard(day, isTomorrow)
        }
    }
}

class NextClassWidgetReceiver : ClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassWidget()
}

@Composable
private fun NextClassCard(day: AgendaDay, isTomorrow: Boolean) {
    val lesson = checkNotNull(day.next) { "The shown day has no upcoming class" }
    val entry = lesson.entry
    val time = rememberClassTimeFormatter()
    val title = courseTitle(entry.title, isTomorrow)
    val meta = widgetString(R.string.widget_next_class_at, time.format(entry.startTime))
    val width = LocalSize.current.width
    val isCompact = width.isCompactCardWidth
    val padding = cardPadding(width)
    val titleSizeSp = if (isCompact) CompactTitleFontSizeSp else RegularTitleFontSizeSp
    val contentWidth = (width - padding * 2).coerceAtLeast(0.dp)
    Column(modifier = GlanceModifier.fillMaxSize().padding(padding)) {
        CourseName(title, titleSizeSp)
        CardMeta(
            text = meta,
            layout = R.layout.widget_card_time,
            modifier = GlanceModifier.padding(top = MetaTopGap),
        )
        Spacer(GlanceModifier.defaultWeight())
        entry.location?.takeIf { it.isNotBlank() }?.let { location ->
            CardMeta(
                text = location,
                layout = R.layout.widget_card_location,
            )
        }
        PeriodStrip(
            day = day,
            target = lesson,
            width = contentWidth,
            modifier = GlanceModifier.padding(top = if (isCompact) CompactStripTopGap else RegularStripTopGap),
            spec = if (isCompact) CompactPeriodStripSpec else RegularPeriodStripSpec,
        )
    }
}

/**
 * 卡片上的课程名。明天的课在前面用主色标上“明天”，以免误以为是今天的课。
 * 一段文字里只能有一种“明天”的颜色，按绘制时的深浅色取。
 */
@Composable
private fun courseTitle(name: String, isTomorrow: Boolean): CharSequence {
    val context = LocalContext.current
    val colors = LocalWidgetColors.current
    return if (isTomorrow) {
        buildSpannedString {
            // HyperOS 4 的 Rust + Flutter 桌面会丢掉从第一个字符开始的文字颜色。
            // 先垫一个 U+2060（WORD JOINER），这样颜色就从第二个字符开始。
            // 小米我操你妈
            append('\u2060')
            color(colors.primary.resolve(context).toArgb()) { append(context.getString(R.string.widget_tomorrow)) }
            append(" ").append(name)
        }
    } else {
        name
    }
}

/** 课程名 [title]，字号为 [fontSizeSp]，最多两行，排不下时末尾省略。 */
@Composable
private fun CourseName(title: CharSequence, fontSizeSp: Float) {
    val context = LocalContext.current
    val content = LocalWidgetColors.current.content
    val views = RemoteViews(context.packageName, R.layout.widget_card_title).apply {
        setTextViewText(R.id.widget_card_title, title)
        setTextViewTextSize(R.id.widget_card_title, TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
        setTextColor(R.id.widget_card_title, content, context)
    }
    RemoteViewsSlot(views)
}

/**
 * 卡片上的一行说明文字 [text]，按 [layout] 画，横向占满，一行放不下时字号自动缩小。
 * [layout] 是课程名下面那行时间或节次条上面那行地点的布局。
 */
@Composable
private fun CardMeta(text: String, @LayoutRes layout: Int, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    val color = LocalWidgetColors.current.content.withAlpha(MetaAlpha)
    val views = RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.widget_card_meta, text)
        setTextColor(R.id.widget_card_meta, color, context)
    }
    RemoteViewsSlot(views, modifier)
}
