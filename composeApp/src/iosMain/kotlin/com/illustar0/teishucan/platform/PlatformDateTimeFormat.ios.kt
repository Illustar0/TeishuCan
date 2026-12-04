package com.illustar0.teishucan.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.intl.Locale
import com.illustar0.teishucan.ui.component.DayNameStyle
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toInstant
import kotlinx.datetime.toNSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.timeZoneWithName

/** 只格式化本地日期和时刻，固定在 UTC 换算，避免夏令时边界改动显示的钟点。 */
private val FormattingTimeZone = checkNotNull(NSTimeZone.timeZoneWithName("UTC"))

/** 把只有时刻的值挂到任意一天上再交给 `NSDateFormatter`，日期部分不会被格式化出来。 */
private val TimeAnchorDate = LocalDate(2000, 1, 1)

private class FoundationLocalizedFormatter(skeleton: String, locale: NSLocale) : LocalizedFormatter {
    private val formatter = NSDateFormatter().apply {
        this.locale = locale
        timeZone = FormattingTimeZone
        dateFormat = NSDateFormatter.dateFormatFromTemplate(skeleton, 0u, locale) ?: skeleton
    }

    override fun format(date: LocalDate): String =
        formatter.stringFromDate(date.atStartOfDayIn(TimeZone.UTC).toNSDate())

    override fun format(time: LocalTime): String =
        formatter.stringFromDate(LocalDateTime(TimeAnchorDate, time).toInstant(TimeZone.UTC).toNSDate())
}

/** Compose 的当前语言：iOS 上读 `NSLocale.preferredLanguages`，应用内切换语言后随之改变。 */
private fun composeNSLocale(): NSLocale = NSLocale(localeIdentifier = Locale.current.toLanguageTag())

@Composable
internal actual fun rememberPlatformLocalizedFormatter(skeleton: String): LocalizedFormatter {
    val languageTag = Locale.current.toLanguageTag()
    return remember(skeleton, languageTag) { FoundationLocalizedFormatter(skeleton, composeNSLocale()) }
}

@Composable
internal actual fun rememberPlatformClassTimeFormatter(): LocalizedFormatter =
    rememberPlatformLocalizedFormatter(remember { classTimeSkeleton() })

/** 界面之外（如通知正文）按当前语言与系统 12/24 小时制格式化上课时刻。 */
internal fun platformClassTimeFormatter(): LocalizedFormatter =
    FoundationLocalizedFormatter(classTimeSkeleton(), composeNSLocale())

/** 系统“24 小时制”开关体现在 `currentLocale` 的 `j` 模板里：12 小时制时展开的格式带上下午标记 `a`。 */
private fun classTimeSkeleton(): String {
    val hourFormat = NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale).orEmpty()
    return if ('a' in hourFormat) "hm" else "Hm"
}

@Composable
@ReadOnlyComposable
internal actual fun platformLocalizedDayName(day: DayOfWeek, style: DayNameStyle): String {
    val formatter = NSDateFormatter().apply { locale = composeNSLocale() }
    val symbols = when (style) {
        DayNameStyle.Full -> formatter.standaloneWeekdaySymbols
        DayNameStyle.Short -> formatter.shortStandaloneWeekdaySymbols
        DayNameStyle.Narrow -> formatter.veryShortStandaloneWeekdaySymbols
    }
    // Foundation 的星期符号从星期日开始排，ISO 编号则是星期一为 1、星期日为 7。
    return symbols[day.isoDayNumber % DayOfWeek.entries.size] as String
}
