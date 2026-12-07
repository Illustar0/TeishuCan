package com.illustar0.teishucan.widget

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.AgendaLesson
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.LessonProgress
import com.illustar0.teishucan.domain.PeriodMark
import com.illustar0.teishucan.platform.platformLocalizedFormatter
import com.illustar0.teishucan.shared.R
import com.illustar0.teishucan.ui.component.DateSkeleton
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import java.time.format.TextStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaDayOfWeek

/** 左栏的宽度，放得下日期和周次。 */
private val DateColumnWidth = 76.dp

/** 两栏之间的分隔线，左右各留一段空。 */
private val ColumnGap = 12.dp
private val DividerWidth = 0.5.dp
private const val DividerAlpha = 0.12f

/** 列表顶上那行小字，如“已上完 1 节”“明天 · 周五”。 */
private const val CaptionAlpha = 0.45f
private val CaptionGap = 6.dp

private val LessonBarWidth = 3.dp
private val LessonTimeWidth24Hour = 46.dp
private val LessonTimeWidth12Hour = 64.dp
private const val MinTimeColumnFontScale = 1f
private const val MaxTimeColumnFontScale = 1.25f

/** 一节课里竖条、时刻、课程名三列之间的间隔，也是上下两节课之间的间隔。 */
private val LessonGap = 8.dp
private const val EndTimeAlpha = 0.5f
private const val TagAlpha = 0.14f

/**
 * 每节课一行的高度（字体没有放大时）：课程名 14sp 和地点 12sp 各一行，按 1.3 倍行高约 34dp，再留一点余量。
 * 列表据此只画放得下的几节，免得最后一节只露出半截。
 */
private val LessonHeight = 36.dp

/** 估算的列表顶上那行 10.5sp 小字的高度。 */
private val EstimatedCaptionHeight = 14.dp

/** Glance 的一列最多只能放 10 个元素。 */
private const val MaxLessonRows = 10

private val TodayMinResponsiveWidth = 250.dp

/** 有无顶栏说明时分别能完整放下 1 至 8 节课的高度；右栏宽度随容器自动伸展，只需固定最小宽度。 */
private val TodayResponsiveHeights: List<Dp> = listOf(
    110.dp,
    128.dp,
    152.dp,
    172.dp,
    196.dp,
    216.dp,
    260.dp,
    304.dp,
    348.dp,
    392.dp,
)

internal val TodayClassesResponsiveSizes = cartesianSizes(listOf(TodayMinResponsiveWidth), TodayResponsiveHeights)

/** “今日课程”：左边是星期、日期和周次，右边按时间列出今天还没上完的课；今天的课上完了就换成明天的。 */
internal class TodayClassesWidget : ClassWidget() {
    // 提前按高度档位画好不同节数的列表交给桌面，拉高或缩矮时由桌面就地切换。
    override val sizeMode: SizeMode = SizeMode.Responsive(TodayClassesResponsiveSizes)

    override val previewSizeMode: PreviewSizeMode = WideWidgetPreviewSizes

    @Composable
    override fun Content(content: ClassWidgetContent) {
        val agenda = content.agenda
        when {
            content.isSignedOut -> SignedOutNotice()
            agenda is ClassAgenda.NotFetched -> TodayCard(agenda.date, weekNumber = null, summary = {}) {
                CenteredNotice(widgetString(R.string.widget_not_fetched))
            }
            agenda is ClassAgenda.Known -> TodayClasses(agenda, is24Hour = content.is24Hour)
        }
    }
}

class TodayClassesWidgetReceiver : ClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayClassesWidget()
}

@Composable
private fun TodayClasses(agenda: ClassAgenda.Known, is24Hour: Boolean) {
    val today = agenda.today
    when (val shownDay = agenda.shownDay) {
        null -> TodayCard(
            date = agenda.date,
            weekNumber = agenda.weekNumber,
            summary = { Summary(widgetString(R.string.widget_no_classes)) },
        ) {
            CenteredNotice(widgetString(R.string.widget_no_classes_two_days), widgetString(R.string.widget_enjoy_life))
        }
        today -> {
            val classesLeft = widgetQuantityString(R.plurals.widget_classes_left, today.unfinished.size)
            val finishedCount = today.lessons.count { it.progress == LessonProgress.Finished }
            val classesDone = if (finishedCount > 0) {
                widgetQuantityString(R.plurals.widget_classes_done, finishedCount)
            } else {
                null
            }
            TodayCard(
                date = agenda.date,
                weekNumber = agenda.weekNumber,
                summary = { Summary(classesLeft, isHighlighted = true) },
            ) {
                LessonList(day = today, is24Hour = is24Hour, caption = classesDone)
            }
        }
        else -> {
            val todaySummary = widgetString(
                if (today.lessons.isEmpty()) R.string.widget_no_classes_today else R.string.widget_today_done,
            )
            val tomorrowCaption = widgetString(R.string.widget_tomorrow_weekday, shortDayName(shownDay.date))
            val tomorrowCount = widgetQuantityString(R.plurals.widget_classes_count, shownDay.unfinished.size)
            TodayCard(
                date = agenda.date,
                weekNumber = agenda.weekNumber,
                summary = { Summary(todaySummary) },
            ) {
                LessonList(
                    day = shownDay,
                    is24Hour = is24Hour,
                    caption = tomorrowCaption,
                    isCaptionHighlighted = true,
                    trailingCaption = tomorrowCount,
                )
            }
        }
    }
}

/** 按应用的语言取随数量变化的字符串，[quantity] 同时填进 %d。 */
@Composable
private fun widgetQuantityString(@PluralsRes id: Int, quantity: Int): String =
    LocalContext.current.resources.getQuantityString(id, quantity, quantity)

/**
 * “今日课程”的版式：左栏是 [date] 的星期、日期和周次 [weekNumber]，底部是一句概括 [summary]；
 * 右栏 [list] 放课程列表或提示。
 */
@Composable
private fun TodayCard(
    date: LocalDate,
    weekNumber: Int?,
    summary: @Composable () -> Unit,
    list: @Composable () -> Unit,
) {
    val locale = LocalContext.current.resources.configuration.locales[0]
    val dateFormatter = remember(locale) { platformLocalizedFormatter(DateSkeleton, locale) }
    Row(modifier = GlanceModifier.fillMaxSize().padding(WidgetPadding)) {
        Column(modifier = GlanceModifier.width(DateColumnWidth).fillMaxHeight()) {
            WidgetText(text = shortDayName(date), style = labelTextStyle(), maxLines = 1)
            WidgetText(
                text = dateFormatter.format(date),
                style = widgetTextStyle(26.sp, isBold = true),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 2.dp),
            )
            if (weekNumber != null) {
                WidgetText(
                    text = widgetString(R.string.widget_week_number, weekNumber),
                    style = labelTextStyle(),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 2.dp),
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            summary()
        }
        Box(modifier = GlanceModifier.fillMaxHeight().padding(horizontal = ColumnGap)) {
            val dividerColor = LocalWidgetColors.current.content.withAlpha(DividerAlpha)
            Box(GlanceModifier.width(DividerWidth).fillMaxHeight().background(dividerColor.provider)) {}
        }
        Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            list()
        }
    }
}

/** 左栏底部的一句概括，最多两行；[isHighlighted] 时用主色。 */
@Composable
private fun Summary(text: String, isHighlighted: Boolean = false) {
    val style = if (isHighlighted) {
        widgetTextStyle(12.sp, color = LocalWidgetColors.current.primary)
    } else {
        labelTextStyle()
    }
    WidgetText(text = text, style = style, maxLines = 2)
}

/**
 * [day] 还没上完的课，按开始时刻排列，放不下的不画。第一节是正在上或接下来要上的那节，竖条用主色。
 * [caption] 写在列表顶上，切到明天时传 [isCaptionHighlighted] 用主色标出。
 */
@Composable
private fun LessonList(
    day: AgendaDay,
    is24Hour: Boolean,
    caption: String?,
    isCaptionHighlighted: Boolean = false,
    trailingCaption: String? = null,
) {
    val hasCaption = caption != null || trailingCaption != null
    val fontScale = LocalContext.current.resources.configuration.fontScale
    val rowCount = lessonRowsThatFit(
        widgetHeight = LocalSize.current.height,
        hasCaption = hasCaption,
        fontScale = fontScale,
    )
    val time = rememberClassTimeFormatter()
    val timeWidth = lessonTimeColumnWidth(is24Hour, fontScale)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (hasCaption) {
            val captionStyle = if (isCaptionHighlighted) {
                widgetTextStyle(10.5.sp, isBold = true, color = LocalWidgetColors.current.primary)
            } else {
                widgetTextStyle(10.5.sp, alpha = CaptionAlpha)
            }
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = CaptionGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetText(
                    text = caption.orEmpty(),
                    style = captionStyle,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                if (trailingCaption != null) {
                    WidgetText(
                        text = trailingCaption,
                        style = widgetTextStyle(10.5.sp, alpha = CaptionAlpha),
                        maxLines = 1,
                    )
                }
            }
        }
        Column {
            day.unfinished.take(rowCount).forEachIndexed { index, lesson ->
                LessonRow(
                    lesson = lesson,
                    isFocus = index == 0,
                    time = time,
                    timeWidth = timeWidth,
                    modifier = if (index == 0) GlanceModifier else GlanceModifier.padding(top = LessonGap),
                )
            }
        }
    }
}

/** 按档位高度 [widgetHeight]、有无顶栏说明 [hasCaption] 与字体缩放 [fontScale] 算出能完整放下的节数，至少 1 节。 */
internal fun lessonRowsThatFit(widgetHeight: Dp, hasCaption: Boolean, fontScale: Float): Int {
    val captionHeight = if (hasCaption) EstimatedCaptionHeight * fontScale + CaptionGap else 0.dp
    val available = widgetHeight - WidgetPadding * 2 - captionHeight
    val scaledRowHeight = LessonHeight * fontScale
    val rows = (available + LessonGap) / (scaledRowHeight + LessonGap)
    return rows.toInt().coerceIn(1, MaxLessonRows)
}

/** 每节课一行的高度，随系统的字体大小缩放。 */
@Composable
private fun lessonHeight(): Dp = LessonHeight * LocalContext.current.resources.configuration.fontScale

/** 按 12 / 24 小时制和系统字体缩放 [fontScale] 决定时刻一栏的宽度，上限封顶以免大字号挤占右侧课程名。 */
internal fun lessonTimeColumnWidth(is24Hour: Boolean, fontScale: Float): Dp {
    val baseWidth = if (is24Hour) LessonTimeWidth24Hour else LessonTimeWidth12Hour
    return baseWidth * fontScale.coerceIn(MinTimeColumnFontScale, MaxTimeColumnFontScale)
}

/** 一节课：左边一道竖条，接着是上下课时刻，然后是课程名和地点；正在上的课在名字后面标上“上课中”。 */
@Composable
private fun LessonRow(
    lesson: AgendaLesson,
    isFocus: Boolean,
    time: LocalizedFormatter,
    timeWidth: Dp,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current
    val entry = lesson.entry
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 竖条和节次条上同一节课的颜色一致。高度直接定死，不用 fillMaxHeight：这一行的高度随内容，
        // HyperOS 4 的 Rust + Flutter 桌面却会让占满高度的竖条把这一行撑到外面整个列表那么高。
        TintedShape(
            shape = R.drawable.widget_pill,
            color = colors.periodColor(if (isFocus) PeriodMark.Focus else PeriodMark.Later),
            modifier = GlanceModifier.width(LessonBarWidth).height(lessonHeight()),
        )
        Spacer(GlanceModifier.width(LessonGap))
        Column(modifier = GlanceModifier.width(timeWidth)) {
            WidgetText(
                text = time.format(entry.startTime),
                style = widgetTextStyle(13.sp, isBold = true),
                maxLines = 1,
            )
            WidgetText(
                text = time.format(entry.endTime),
                style = widgetTextStyle(10.5.sp, alpha = EndTimeAlpha),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.width(LessonGap))
        Column(modifier = GlanceModifier.defaultWeight()) {
            // 这一行不占满宽度，课程名又带着权重：名字短时标签紧跟在后面，名字太长时先截短名字，标签总能露出来。
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetText(
                    text = entry.title,
                    style = widgetTextStyle(14.sp, isBold = true),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                if (isFocus && lesson.progress == LessonProgress.Ongoing) {
                    InClassTag()
                }
            }
            entry.location?.takeIf { it.isNotBlank() }?.let { location ->
                WidgetText(text = location, style = labelTextStyle(), maxLines = 1)
            }
        }
    }
}

/** 课程名后面的“上课中”标签。 */
@Composable
private fun InClassTag() {
    val primary = LocalWidgetColors.current.primary
    // 间隔放在外层的留白里：背景会连留白一起涂满，不能直接加在标签上。
    Box(modifier = GlanceModifier.padding(start = 6.dp)) {
        // 用纯色底加圆角，不用着色的圆角图形。Glance 会把图形背景拆成一张占满标签的图片垫在底下，
        // HyperOS 4 的桌面又会把这种大小随内容、里面却占满的元素撑开。代价是 Android 12 以前没有圆角。
        Box(
            modifier = GlanceModifier
                .background(primary.withAlpha(TagAlpha).provider)
                .cornerRadius(6.dp)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
            WidgetText(
                text = widgetString(R.string.widget_in_class),
                style = widgetTextStyle(10.5.sp, isBold = true, color = primary),
                maxLines = 1,
            )
        }
    }
}

/** 右栏没有课可列时居中的提示：一行 [message]，下面可以再跟一行小字 [detail]。 */
@Composable
private fun CenteredNotice(message: String, detail: String? = null) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WidgetText(text = message, style = metaTextStyle(), maxLines = 1)
        if (detail != null) {
            WidgetText(
                text = detail,
                style = labelTextStyle(),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 4.dp),
            )
        }
    }
}

/** [date] 是星期几的简称，如“周四”。 */
@Composable
private fun shortDayName(date: LocalDate): String {
    val locale = LocalContext.current.resources.configuration.locales[0]
    return date.dayOfWeek.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT, locale)
}
