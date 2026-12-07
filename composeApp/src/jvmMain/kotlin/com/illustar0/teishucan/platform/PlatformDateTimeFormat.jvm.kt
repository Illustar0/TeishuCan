package com.illustar0.teishucan.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import com.illustar0.teishucan.ui.component.DayNameStyle
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime

/** `j` 让当前语言决定用 12 还是 24 小时制，JVM 读不到系统设置里的 24 小时制开关。 */
private const val ClassTimeSkeleton = "jm"

private class JvmLocalizedFormatter(private val delegate: DateTimeFormatter) : LocalizedFormatter {
    override fun format(date: LocalDate): String = delegate.format(date.toJavaLocalDate())

    override fun format(time: LocalTime): String = delegate.format(time.toJavaLocalTime())
}

@Composable
internal actual fun rememberPlatformLocalizedFormatter(skeleton: String): LocalizedFormatter {
    val locale = Locale.getDefault()
    return remember(skeleton, locale) {
        JvmLocalizedFormatter(DateTimeFormatter.ofLocalizedPattern(skeleton).withLocale(locale))
    }
}

@Composable
internal actual fun rememberPlatformClassTimeFormatter(): LocalizedFormatter =
    rememberPlatformLocalizedFormatter(ClassTimeSkeleton)

/** 界面之外（如通知正文）按当前语言格式化上课时刻。 */
internal fun platformClassTimeFormatter(): LocalizedFormatter =
    JvmLocalizedFormatter(DateTimeFormatter.ofLocalizedPattern(ClassTimeSkeleton).withLocale(Locale.getDefault()))

@Composable
@ReadOnlyComposable
internal actual fun platformLocalizedDayName(day: DayOfWeek, style: DayNameStyle): String {
    val textStyle = when (style) {
        DayNameStyle.Full -> TextStyle.FULL
        DayNameStyle.Short -> TextStyle.SHORT
        DayNameStyle.Narrow -> TextStyle.NARROW
    }
    return day.toJavaDayOfWeek().getDisplayName(textStyle, Locale.getDefault())
}
