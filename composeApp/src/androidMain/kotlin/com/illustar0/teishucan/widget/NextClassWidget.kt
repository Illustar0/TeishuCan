package com.illustar0.teishucan.widget

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.core.text.buildSpannedString
import androidx.core.text.color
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
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.shared.R
import kotlin.math.roundToInt

private const val IconAlpha = 0.8f

/** 右下角的大图标离底边的距离，地点一行在它上方。 */
private val IconBottomOffset = 32.dp

/** 右下角大图标最高多高，也就是设计稿里的大小。小组件矮时图标跟着缩小，顶边不越过课程名下面那行时间。 */
private val IconMaxHeight = 72.dp

/** 图标能有的高度不到这么多就不画，太小了只是一团色块。 */
private val IconMinHeight = 40.dp

/** 图标露在小组件里的宽度占它高度的比例：右边四分之一伸出小组件之外，矢量图只留了左边四分之三。 */
private const val IconVisibleRatio = 0.75f

/** 地点一行和右下角大图标之间留的空。 */
private val IconTextGap = 6.dp

/** 课程名下面那行时间和课程名的间隔。排版和估算图标能有多高都按它。 */
private val MetaTopGap = 2.dp

private const val RegularTitleFontSizeSp = 21f
private const val CompactTitleFontSizeSp = 19f
private val RegularStripTopGap = 10.dp
private val CompactStripTopGap = 8.dp

/** 两行高卡片预备的几档高度：矮格位收起图标，5 列与 4 列桌面的两行格位按剩余高度缩放图标。 */
private val CardResponsiveHeights: List<Dp> = listOf(110.dp, 144.dp, 164.dp)

internal val NextClassResponsiveSizes = cartesianSizes(CardResponsiveWidths, CardResponsiveHeights)

/** “下一节课”卡片：接下来要上的课叫什么、几点、在哪，以及那天的节次条，已经开始的课随之退场，和应用首页的卡片一脉相承。 */
internal class NextClassWidget : ClassWidget() {
    // 提前按常见网格宽高画好几档布局交给桌面，拖边框时由桌面就地切换，不必每次唤醒应用重算。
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
    val colors = LocalWidgetColors.current
    val time = rememberClassTimeFormatter()
    val title = courseTitle(entry.title, isTomorrow)
    val meta = widgetString(R.string.widget_next_class_at, time.format(entry.startTime))
    val size = LocalSize.current
    val isCompact = size.width.isCompactCardWidth
    val padding = cardPadding(size.width)
    val titleSizeSp = if (isCompact) CompactTitleFontSizeSp else RegularTitleFontSizeSp
    val contentWidth = (size.width - padding * 2).coerceAtLeast(0.dp)
    val headerBottom = LocalContext.current.cardHeaderBottom(title, titleSizeSp, meta, contentWidth, padding)
    val iconHeight = (size.height - IconBottomOffset - headerBottom).coerceAtMost(IconMaxHeight)
    val hasIcon = iconHeight >= IconMinHeight
    val iconWidth = iconHeight * IconVisibleRatio
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        if (hasIcon) {
            Box(modifier = GlanceModifier.padding(bottom = IconBottomOffset)) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_card_calendar_days),
                    contentDescription = null,
                    modifier = GlanceModifier.width(iconWidth).height(iconHeight),
                    colorFilter = ColorFilter.tint(colors.primary.withAlpha(IconAlpha).provider),
                )
            }
        }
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
                    modifier = GlanceModifier.padding(
                        end = if (hasIcon) locationEndInset(iconWidth, padding) else 0.dp,
                    ),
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
}

/** 图标贴着卡片外沿摆放，内容列已有 [cardPadding] 右留白，只需补足图标探入内容区的宽度与间距。 */
internal fun locationEndInset(iconWidth: Dp, cardPadding: Dp): Dp =
    (iconWidth + IconTextGap - cardPadding).coerceAtLeast(0.dp)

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

/**
 * 课程名 [title] 和下面那行时间 [meta] 排进 [width] 宽时，那行时间的底边离小组件顶边多远。
 * 桌面用系统字体画这两行，这里用同一份布局量一遍，量出来的和画出来的基本一致。
 */
private fun Context.cardHeaderBottom(
    title: CharSequence,
    titleSizeSp: Float,
    meta: String,
    width: Dp,
    topPadding: Dp,
): Dp {
    val inflater = LayoutInflater.from(this)
    val parent = FrameLayout(this)
    val titleView = inflater.inflate(R.layout.widget_card_title, parent, false) as TextView
    titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSizeSp)
    titleView.text = title
    val metaView = inflater.inflate(R.layout.widget_card_time, parent, false) as TextView
    metaView.text = meta
    return topPadding + titleView.heightAt(width) + MetaTopGap + metaView.heightAt(width)
}

/** 这段文字排进 [width] 宽时的高度。 */
private fun TextView.heightAt(width: Dp): Dp {
    val density = resources.displayMetrics.density
    val widthSpec = View.MeasureSpec.makeMeasureSpec((width.value * density).roundToInt(), View.MeasureSpec.EXACTLY)
    measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
    return (measuredHeight / density).dp
}
