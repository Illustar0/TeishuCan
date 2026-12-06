package com.illustar0.teishucan.widget

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.Text
import com.illustar0.teishucan.domain.AgendaDay
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.LessonProgress
import com.illustar0.teishucan.shared.R

private const val IconAlpha = 0.8f

/** 右下角的大图标离底边的距离，地点一行在它上方。 */
private val IconBottomOffset = 32.dp

/** 地点一行给右下角的大图标让出的宽度。 */
private val IconClearance = 60.dp

/** “下一节课”卡片：正在上或接下来要上的课叫什么、几点、在哪，以及那天的节次条，和应用首页的卡片一脉相承。 */
internal class NextClassWidget : ClassWidget() {
    // 节次条要按小组件的实际宽度算出每一节多宽。
    override val sizeMode: SizeMode = SizeMode.Exact

    @Composable
    override fun Content(content: ClassWidgetContent) {
        val agenda = content.agenda
        when {
            content.isSignedOut -> SignedOutNotice()
            agenda is ClassAgenda.NotFetched -> NextClassNotFetchedNotice()
            agenda is ClassAgenda.Known -> {
                val day = agenda.shownDay
                if (day == null) NoNextClassNotice() else NextClassCard(day, isTomorrow = day == agenda.tomorrow)
            }
        }
    }
}

class NextClassWidgetReceiver : ClassWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassWidget()
}

@Composable
private fun NextClassCard(day: AgendaDay, isTomorrow: Boolean) {
    val lesson = checkNotNull(day.focus) { "The shown day has no class to focus on" }
    val entry = lesson.entry
    val colors = LocalWidgetColors.current
    val time = rememberClassTimeFormatter()
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_card_months),
            contentDescription = null,
            modifier = GlanceModifier.padding(bottom = IconBottomOffset),
            colorFilter = ColorFilter.tint(colors.primary.withAlpha(IconAlpha).provider),
        )
        Column(modifier = GlanceModifier.fillMaxSize().padding(WidgetPadding)) {
            CourseName(entry.title, isTomorrow)
            // HyperOS 4 的 Rust + Flutter 桌面会把紧跟在 AndroidRemoteViews 后面那个元素的文字、字号、背景等设置
            // 错套到课程名的 TextView 上，课程名就被下一行盖掉了。垫一个什么都不设置的空 Box，套过来的也是空的。
            // 小米我操你妈
            Box {}
            Text(
                text = if (lesson.progress == LessonProgress.Ongoing) {
                    widgetString(R.string.widget_in_class_until, time.format(entry.endTime))
                } else {
                    widgetString(R.string.widget_next_class_at, time.format(entry.startTime))
                },
                style = metaTextStyle(14.sp),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 2.dp),
            )
            Spacer(GlanceModifier.defaultWeight())
            entry.location?.takeIf { it.isNotBlank() }?.let { location ->
                Text(
                    text = location,
                    style = metaTextStyle(),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(end = IconClearance),
                )
            }
            PeriodStrip(
                day = day,
                width = LocalSize.current.width - WidgetPadding * 2,
                modifier = GlanceModifier.padding(top = 10.dp),
            )
        }
    }
}

/**
 * 课程名，最多两行，排不下时末尾省略。明天的课在前面用主色标上“明天”，以免误以为是今天的课。
 * 一段文字里只能有一种“明天”的颜色，按绘制时的深浅色取。
 * 在 HyperOS 4 上，它后面必须紧跟一个空 Box，原因见调用处。
 */
@Composable
private fun CourseName(name: String, isTomorrow: Boolean) {
    val context = LocalContext.current
    val colors = LocalWidgetColors.current
    val text = if (isTomorrow) {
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
    val views = RemoteViews(context.packageName, R.layout.widget_card_title).apply {
        setTextViewText(R.id.widget_card_title, text)
        setTextColor(R.id.widget_card_title, colors.content, context)
    }
    AndroidRemoteViews(remoteViews = views, modifier = GlanceModifier.fillMaxWidth())
}
