package com.illustar0.teishucan.platform

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

private class AndroidLocalizedFormatter(private val delegate: DateTimeFormatter) : LocalizedFormatter {
    override fun format(date: LocalDate): String = delegate.format(date.toJavaLocalDate())

    override fun format(time: LocalTime): String = delegate.format(time.toJavaLocalTime())
}

@Composable
internal actual fun rememberPlatformLocalizedFormatter(skeleton: String): LocalizedFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(skeleton, locale) { platformLocalizedFormatter(skeleton, locale) }
}

@Composable
internal actual fun rememberPlatformClassTimeFormatter(): LocalizedFormatter {
    val context = LocalContext.current
    val skeleton = remember(context) { platformClassTimeSkeleton(context) }
    return rememberPlatformLocalizedFormatter(skeleton)
}

@Composable
@ReadOnlyComposable
internal actual fun platformLocalizedDayName(day: DayOfWeek, style: DayNameStyle): String {
    val textStyle = when (style) {
        DayNameStyle.Full -> TextStyle.FULL
        DayNameStyle.Short -> TextStyle.SHORT
        DayNameStyle.Narrow -> TextStyle.NARROW
    }
    return day.toJavaDayOfWeek().getDisplayName(textStyle, LocalConfiguration.current.locales[0])
}

internal fun platformLocalizedFormatter(skeleton: String, locale: Locale): LocalizedFormatter =
    AndroidLocalizedFormatter(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))

internal fun platformClassTimeSkeleton(context: Context): String =
    if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
