package com.illustar0.teishucan.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.TimetableWeek
import com.illustar0.teishucan.domain.classAgendaAt
import com.illustar0.teishucan.shared.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant

private val CompactSquarePreviewSize = DpSize(width = 130.dp, height = 148.dp)
private val RegularSquarePreviewSize = DpSize(width = 170.dp, height = 170.dp)
private val CompactWidePreviewSize = DpSize(width = 276.dp, height = 148.dp)
private val TallWidePreviewSize = DpSize(width = 276.dp, height = 180.dp)

/**
 * 2×2 小组件在系统添加面板里的预览尺寸：兼顾 5 列桌面的窄格位（按 Android 尺寸指南 73×2−16 = 130dp）
 * 与 4 列桌面的方格位，让节次条不裁边、右下角日历图标也留得下。
 */
internal val SquareWidgetPreviewSizes: PreviewSizeMode = SizeMode.Responsive(
    setOf(CompactSquarePreviewSize, RegularSquarePreviewSize),
)

/**
 * 4×2 小组件在系统添加面板里的预览尺寸：宽度按 Android 尺寸指南 73×4−16 = 276dp（右栏随实际宽度自适应），
 * 高度分放 2 节课与放 3 节课两档，免得矮格位下末行只露半截。
 */
internal val WideWidgetPreviewSizes: PreviewSizeMode = SizeMode.Responsive(
    setOf(CompactWidePreviewSize, TallWidePreviewSize),
)

private const val PreviewWeekNumber = 8
private const val MorningStartPeriod = 1
private const val AfternoonFirstPeriod = 5
private const val AfternoonSecondPeriod = 7
private const val EveningStartPeriod = 9
private const val TwoPeriods = 2

private val PreviewDate = LocalDate.parse("2026-10-22")
private val PreviewNextDate = LocalDate.parse("2026-10-23")
private val PreviewNow = LocalDateTime.parse("2026-10-22T13:42")

/** 系统小组件面板展示的固定示例内容，随应用的语言 [localizedContext] 和主题 [theme] 渲染。 */
internal fun previewWidgetContent(localizedContext: Context, theme: ThemeSettings): ClassWidgetContent {
    val entries = listOf(
        previewEntry(
            startPeriod = MorningStartPeriod,
            start = "08:00",
            end = "09:40",
            title = localizedContext.getString(R.string.widget_preview_course_calculus),
            location = localizedContext.getString(R.string.widget_preview_room_calculus),
        ),
        previewEntry(
            startPeriod = AfternoonFirstPeriod,
            start = "14:00",
            end = "15:40",
            title = localizedContext.getString(R.string.widget_preview_course_data_structures),
            location = localizedContext.getString(R.string.widget_preview_room_data_structures),
        ),
        previewEntry(
            startPeriod = AfternoonSecondPeriod,
            start = "16:00",
            end = "17:40",
            title = localizedContext.getString(R.string.widget_preview_course_physics),
            location = localizedContext.getString(R.string.widget_preview_room_physics),
        ),
        previewEntry(
            startPeriod = EveningStartPeriod,
            start = "19:00",
            end = "20:40",
            title = localizedContext.getString(R.string.widget_preview_course_probability),
            location = localizedContext.getString(R.string.widget_preview_room_probability),
        ),
    )
    val term = TimetableTerm(
        id = "preview",
        schoolYear = "2026-2027",
        number = "1",
        startDate = PreviewDate,
        endDate = PreviewNextDate,
        weeks = listOf(
            TimetableWeek(
                number = PreviewWeekNumber,
                dates = listOf(PreviewDate, PreviewNextDate),
                entries = entries,
            ),
        ),
        units = DefaultScheduleUnits,
        isLoaded = true,
    )
    return ClassWidgetContent(
        agenda = listOf(term).classAgendaAt(PreviewNow, emptyList()),
        isSignedOut = false,
        theme = theme,
        moment = WidgetMoment(PreviewNow.toInstant(CampusZone)),
        locale = localizedContext.resources.configuration.locales[0],
        is24Hour = DateFormat.is24HourFormat(localizedContext),
    )
}

private fun previewEntry(
    startPeriod: Int,
    start: String,
    end: String,
    title: String,
    location: String,
) = TimetableEntry(
    classId = startPeriod.toLong(),
    day = PreviewDate.dayOfWeek,
    date = PreviewDate,
    startPeriod = startPeriod,
    startTime = LocalTime.parse(start),
    endTime = LocalTime.parse(end),
    title = title,
    teacher = "",
    location = location,
    periodSpan = TwoPeriods,
)
