package com.illustar0.teishucan.widget

import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import com.illustar0.teishucan.shared.R

/** 时间、地点这类说明文字的不透明度。 */
internal const val MetaAlpha = 0.8f

/** 小组件文字的字号、颜色和是否粗体。 */
internal data class WidgetTextStyle(val fontSize: TextUnit, val color: DayNightColor, val isBold: Boolean) {
    init {
        require(fontSize.isSp) { "Widget text sizes must be in sp" }
    }
}

/** 小组件文字的样式。设计稿里 500 的字用中等字重，600 的用粗体。 */
@Composable
internal fun widgetTextStyle(
    fontSize: TextUnit,
    alpha: Float = 1f,
    isBold: Boolean = false,
    color: DayNightColor = LocalWidgetColors.current.content,
): WidgetTextStyle = WidgetTextStyle(fontSize, color.withAlpha(alpha), isBold)

/** “下一节课”这类小标签。 */
@Composable
internal fun labelTextStyle(): WidgetTextStyle = widgetTextStyle(12.sp, alpha = LabelAlpha)

/** 时间、地点这类说明文字。 */
@Composable
internal fun metaTextStyle(fontSize: TextUnit = 13.sp): WidgetTextStyle = widgetTextStyle(fontSize, alpha = MetaAlpha)

/** 小组件里的一段文字 [text]，按 [style] 画出，最多 [maxLines] 行，放不下时截掉末尾，宽度跟着内容。 */
@Composable
internal fun WidgetText(
    text: String,
    style: WidgetTextStyle,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val context = LocalContext.current
    // 不用 Glance 的 Text：它的字重靠 TextAppearanceSpan，HyperOS 4 的 Rust + Flutter 桌面整个丢掉，
    // 只认写在布局里的字重，所以两种字重各用一份布局。
    // 小米我操你妈
    val layout = if (style.isBold) R.layout.widget_text_bold else R.layout.widget_text_medium
    val views = RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.widget_text, text)
        setTextViewTextSize(R.id.widget_text, TypedValue.COMPLEX_UNIT_SP, style.fontSize.value)
        setTextColor(R.id.widget_text, style.color, context)
        if (maxLines != Int.MAX_VALUE) {
            setInt(R.id.widget_text, "setMaxLines", maxLines)
        }
    }
    RemoteViewsSlot(views, modifier, shouldFillWidth = false)
}
