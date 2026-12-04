package com.illustar0.teishucan.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.illustar0.teishucan.platform.platformLocalizedDayName
import com.illustar0.teishucan.platform.rememberPlatformClassTimeFormatter
import com.illustar0.teishucan.platform.rememberPlatformLocalizedFormatter
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** 带年份的日期，如学期起止。 */
const val DateWithYearSkeleton = "yMd"

/** 不带年份的日期，如一周的起止。 */
const val DateSkeleton = "Md"

enum class DayNameStyle {
    Full,
    Short,
    Narrow,
}

interface LocalizedFormatter {
    fun format(date: LocalDate): String

    fun format(time: LocalTime): String
}

/** 按当前语言习惯格式化 [skeleton] 所含的日期或时刻字段。 */
@Composable
fun rememberLocalizedFormatter(skeleton: String): LocalizedFormatter =
    rememberPlatformLocalizedFormatter(skeleton)

/** 返回 [day] 在当前语言下的 [style] 格式名称，如“星期一”或“周一”。 */
@Composable
@ReadOnlyComposable
fun localizedDayName(day: DayOfWeek, style: DayNameStyle): String =
    platformLocalizedDayName(day, style)

/** 课程时刻的格式，跟随系统的 12/24 小时制设置。 */
@Composable
fun rememberClassTimeFormatter(): LocalizedFormatter =
    rememberPlatformClassTimeFormatter()
