package com.illustar0.teishucan.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.dialog_cancel
import com.illustar0.teishucan.resources.home_kilowatt_hour_unit
import com.illustar0.teishucan.resources.home_next_class_time
import com.illustar0.teishucan.resources.settings_lab_hyperos_open_settings
import com.illustar0.teishucan.resources.settings_lab_hyperos_permission_message
import com.illustar0.teishucan.resources.settings_lab_hyperos_permission_title
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_campus_card_subtitle
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_campus_card_title
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_classes_done
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_classes_left
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_countdown
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_course_first
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_course_second
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_location_periods
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_meter_location
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_meter_name
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_meter_updated
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_room_first
import com.illustar0.teishucan.resources.settings_lab_hyperos_preview_room_second
import com.illustar0.teishucan.resources.timetable_week_number
import com.illustar0.teishucan.ui.component.DateSkeleton
import com.illustar0.teishucan.ui.component.DayNameStyle
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import com.illustar0.teishucan.ui.component.PeriodStrip
import com.illustar0.teishucan.ui.component.formatKilowattHours
import com.illustar0.teishucan.ui.component.localizedDayName
import com.illustar0.teishucan.ui.component.rememberClassTimeFormatter
import com.illustar0.teishucan.ui.component.rememberLocalizedFormatter
import com.illustar0.teishucan.ui.component.splitYuan
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.zzu.Decimal
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Location
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val PreviewSquareSide = 156.dp
private val PreviewWideWidth = 324.dp

private val PreviewCornerRadius = 26.dp
private val PreviewCardPadding = 17.dp
private val PreviewBorderWidth = 0.5.dp
private val DateColumnWidth = 76.dp
private val DividerHorizontalGap = 12.dp
private val DividerWidth = 0.5.dp
private val LessonBarWidth = 3.dp
private val LessonRowHeight = 36.dp
private val LessonGap = 8.dp
private val LessonTimeColumnWidth = 48.dp
private val LocationIconSize = 12.dp
private val RefreshPreviewIconSize = 14.dp
private val ElectricityUnitStartPadding = 3.dp
private val CurrencyPrefixEndPadding = 2.dp

private const val CardOutlineAlpha = 0.32f
private const val MetaAlpha = 0.8f
private const val ElectricityUnitAlpha = 0.7f
private const val CurrencyPrefixAlpha = 0.72f
private const val LabelAlpha = 0.6f
private const val CaptionAlpha = 0.45f
private const val EndTimeAlpha = 0.5f
private const val DividerAlpha = 0.12f
private const val FreePeriodAlpha = 0.08f
private const val FinishedPeriodAlpha = 0.32f
private const val LaterPeriodAlpha = 0.42f
private const val SampleElectricityKwh = 42.5
private val SampleCampusCardBalanceYuan = Decimal.parse("56.78")

private const val SampleWeek = 16
private const val SampleYear = 2026
private const val SampleMonth = 12
private const val SampleDay = 25
private const val FirstStartHour = 14
private const val FirstEndHour = 15
private const val FirstEndMinute = 40
private const val SecondStartHour = 16
private const val SecondEndHour = 17
private const val SecondEndMinute = 40
private const val MorningFirstPeriod = 1
private const val MorningLastPeriod = 4
private const val AfternoonFirstPeriod = 5
private const val AfternoonLastPeriod = 8
private const val EveningFirstPeriod = 9
private const val EveningLastPeriod = 11
private const val FinishedLastPeriod = 2
private const val FocusLastPeriod = 6

private val SampleDate = LocalDate(SampleYear, SampleMonth, SampleDay)
private val FirstLessonStart = LocalTime(FirstStartHour, 0)
private val FirstLessonEnd = LocalTime(FirstEndHour, FirstEndMinute)
private val SecondLessonStart = LocalTime(SecondStartHour, 0)
private val SecondLessonEnd = LocalTime(SecondEndHour, SecondEndMinute)
private val SampleDayParts = listOf(
    MorningFirstPeriod..MorningLastPeriod,
    AfternoonFirstPeriod..AfternoonLastPeriod,
    EveningFirstPeriod..EveningLastPeriod,
)

@Composable
internal fun HyperOsWidgetPreviewCard(kind: HyperOsWidgetKind) {
    val isWide = kind == HyperOsWidgetKind.TodayClasses
    val width = if (isWide) PreviewWideWidth else PreviewSquareSide
    ScaledWidgetCard(
        width = width,
        height = PreviewSquareSide,
        referenceWidth = width,
    ) {
        when (kind) {
            HyperOsWidgetKind.NextClass -> NextClassPreview()
            HyperOsWidgetKind.NextClassTime -> NextClassTimePreview()
            HyperOsWidgetKind.TodayClasses -> TodayClassesPreview()
            HyperOsWidgetKind.Electricity -> ElectricityPreview()
            HyperOsWidgetKind.CampusCard -> CampusCardPreview()
        }
    }
}

@Composable
private fun ScaledWidgetCard(
    width: Dp,
    height: Dp,
    referenceWidth: Dp,
    content: @Composable () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val scale = (maxWidth / referenceWidth).coerceAtMost(1f)
        val density = LocalDensity.current.density * scale
        CompositionLocalProvider(LocalDensity provides Density(density)) {
            Box(
                modifier = Modifier
                    .size(width, height)
                    .squircleSurface(
                        color = scheme.surfaceContainer,
                        cornerRadius = PreviewCornerRadius,
                    )
                    .squircleBorder(
                        width = PreviewBorderWidth,
                        color = scheme.outline.copy(alpha = CardOutlineAlpha),
                        cornerRadius = PreviewCornerRadius,
                    ),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun NextClassPreview() {
    val scheme = MiuixTheme.colorScheme
    val timeFormatter = rememberClassTimeFormatter()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PreviewCardPadding),
    ) {
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_preview_course_first),
            color = scheme.onSurface,
            fontSize = 21.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(Res.string.home_next_class_time, timeFormatter.format(FirstLessonStart)),
            modifier = Modifier.padding(top = 2.dp),
            color = scheme.onSurface.copy(alpha = MetaAlpha),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_preview_room_first),
            color = scheme.onSurface.copy(alpha = MetaAlpha),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PeriodStrip(
            groups = SampleDayParts,
            periodColor = { period ->
                when {
                    period <= FinishedLastPeriod -> scheme.onSurface.copy(alpha = FinishedPeriodAlpha)
                    period in AfternoonFirstPeriod..FocusLastPeriod -> scheme.primary
                    period in (FocusLastPeriod + 1)..AfternoonLastPeriod -> scheme.primary.copy(
                        alpha = LaterPeriodAlpha,
                    )
                    else -> scheme.onSurface.copy(alpha = FreePeriodAlpha)
                }
            },
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun NextClassTimePreview() {
    val scheme = MiuixTheme.colorScheme
    val timeFormatter = rememberClassTimeFormatter()
    val room = stringResource(Res.string.settings_lab_hyperos_preview_room_first)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PreviewCardPadding),
    ) {
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_preview_countdown),
            color = scheme.onSurface.copy(alpha = LabelAlpha),
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = timeFormatter.format(FirstLessonStart),
            modifier = Modifier.padding(top = 4.dp),
            color = scheme.onSurface,
            style = TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 40.sp),
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_preview_course_first),
            color = scheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Location),
                contentDescription = null,
                modifier = Modifier.size(LocationIconSize),
                tint = scheme.onSurface.copy(alpha = LabelAlpha),
            )
            Text(
                text = stringResource(Res.string.settings_lab_hyperos_preview_location_periods, room),
                modifier = Modifier.padding(start = 6.dp),
                color = scheme.onSurface.copy(alpha = LabelAlpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ElectricityPreview() {
    val scheme = MiuixTheme.colorScheme
    val timeFormatter = rememberClassTimeFormatter()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PreviewCardPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.settings_lab_hyperos_preview_meter_name),
                modifier = Modifier.weight(1f),
                color = scheme.onSurface,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                contentDescription = null,
                modifier = Modifier.size(RefreshPreviewIconSize),
                tint = scheme.onSurface.copy(alpha = CaptionAlpha),
            )
        }
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_preview_meter_location),
            modifier = Modifier.padding(top = 2.dp),
            color = scheme.onSurface.copy(alpha = LabelAlpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = formatKilowattHours(SampleElectricityKwh),
                modifier = Modifier.alignByBaseline(),
                color = scheme.onSurface,
                style = TextStyle(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 38.sp),
                maxLines = 1,
            )
            Text(
                text = stringResource(Res.string.home_kilowatt_hour_unit),
                modifier = Modifier
                    .padding(start = ElectricityUnitStartPadding)
                    .alignByBaseline(),
                color = scheme.onSurface.copy(alpha = ElectricityUnitAlpha),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        Text(
            text = stringResource(
                Res.string.settings_lab_hyperos_preview_meter_updated,
                timeFormatter.format(FirstLessonStart),
            ),
            modifier = Modifier.padding(top = 4.dp),
            color = scheme.onSurface.copy(alpha = CaptionAlpha),
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CampusCardPreview() {
    val scheme = MiuixTheme.colorScheme
    val timeFormatter = rememberClassTimeFormatter()
    val balanceParts = splitYuan(SampleCampusCardBalanceYuan)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PreviewCardPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.settings_lab_hyperos_preview_campus_card_title),
                modifier = Modifier.weight(1f),
                color = scheme.onSurface,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                contentDescription = null,
                modifier = Modifier.size(RefreshPreviewIconSize),
                tint = scheme.onSurface.copy(alpha = CaptionAlpha),
            )
        }
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_preview_campus_card_subtitle),
            modifier = Modifier.padding(top = 2.dp),
            color = scheme.onSurface.copy(alpha = LabelAlpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = balanceParts.prefix,
                modifier = Modifier
                    .padding(end = CurrencyPrefixEndPadding)
                    .alignByBaseline(),
                color = scheme.onSurface.copy(alpha = CurrencyPrefixAlpha),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = balanceParts.amount,
                modifier = Modifier.alignByBaseline(),
                color = scheme.onSurface,
                style = TextStyle(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 38.sp),
                maxLines = 1,
            )
        }
        Text(
            text = stringResource(
                Res.string.settings_lab_hyperos_preview_meter_updated,
                timeFormatter.format(FirstLessonStart),
            ),
            modifier = Modifier.padding(top = 4.dp),
            color = scheme.onSurface.copy(alpha = CaptionAlpha),
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TodayClassesPreview() {
    val scheme = MiuixTheme.colorScheme
    val dateFormatter = rememberLocalizedFormatter(DateSkeleton)
    val timeFormatter = rememberClassTimeFormatter()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(PreviewCardPadding),
    ) {
        Column(
            modifier = Modifier
                .width(DateColumnWidth)
                .fillMaxHeight(),
        ) {
            Text(
                text = localizedDayName(DayOfWeek.FRIDAY, DayNameStyle.Short),
                color = scheme.onSurface.copy(alpha = LabelAlpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = dateFormatter.format(SampleDate),
                modifier = Modifier.padding(top = 2.dp),
                color = scheme.onSurface,
                style = TextStyle(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text(
                text = stringResource(Res.string.timetable_week_number, SampleWeek),
                modifier = Modifier.padding(top = 2.dp),
                color = scheme.onSurface.copy(alpha = LabelAlpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(Res.string.settings_lab_hyperos_preview_classes_left),
                color = scheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = DividerHorizontalGap),
        ) {
            Spacer(
                modifier = Modifier
                    .width(DividerWidth)
                    .fillMaxHeight()
                    .background(scheme.onSurface.copy(alpha = DividerAlpha)),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Text(
                text = stringResource(Res.string.settings_lab_hyperos_preview_classes_done),
                modifier = Modifier.padding(bottom = 6.dp),
                color = scheme.onSurface.copy(alpha = CaptionAlpha),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            PreviewLessonRow(
                start = FirstLessonStart,
                end = FirstLessonEnd,
                title = stringResource(Res.string.settings_lab_hyperos_preview_course_first),
                location = stringResource(Res.string.settings_lab_hyperos_preview_room_first),
                isFocus = true,
                timeFormatter = timeFormatter,
            )
            PreviewLessonRow(
                start = SecondLessonStart,
                end = SecondLessonEnd,
                title = stringResource(Res.string.settings_lab_hyperos_preview_course_second),
                location = stringResource(Res.string.settings_lab_hyperos_preview_room_second),
                isFocus = false,
                timeFormatter = timeFormatter,
                modifier = Modifier.padding(top = LessonGap),
            )
        }
    }
}

@Composable
private fun PreviewLessonRow(
    start: LocalTime,
    end: LocalTime,
    title: String,
    location: String,
    isFocus: Boolean,
    timeFormatter: LocalizedFormatter,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val barColor = if (isFocus) scheme.primary else scheme.primary.copy(alpha = LaterPeriodAlpha)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            modifier = Modifier
                .width(LessonBarWidth)
                .height(LessonRowHeight)
                .background(barColor, CircleShape),
        )
        Spacer(Modifier.width(LessonGap))
        Column(modifier = Modifier.width(LessonTimeColumnWidth)) {
            Text(
                text = timeFormatter.format(start),
                color = scheme.onSurface,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text(
                text = timeFormatter.format(end),
                color = scheme.onSurface.copy(alpha = EndTimeAlpha),
                style = TextStyle(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(LessonGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = scheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = location,
                color = scheme.onSurface.copy(alpha = LabelAlpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun HyperOsPermissionDialog(
    show: Boolean,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    GlassDialog(
        show = show,
        backdrop = LocalOverlayBackdrop.current,
        title = stringResource(Res.string.settings_lab_hyperos_permission_title),
        summary = stringResource(Res.string.settings_lab_hyperos_permission_message),
        onDismissRequest = onDismissRequest,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
        ) {
            GlassDialogButton(onClick = onDismissRequest, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(Res.string.dialog_cancel), style = MiuixTheme.textStyles.button)
            }
            GlassDialogButton(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            ) {
                Text(
                    text = stringResource(Res.string.settings_lab_hyperos_open_settings),
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }
}
