package com.illustar0.teishucan.widget

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.platform.platformLocalizedFormatter
import com.illustar0.teishucan.shared.R
import com.illustar0.teishucan.ui.component.DateSkeleton
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

private const val StatusCaptionAlpha = 0.45f
private val RefreshHitSize = 24.dp
private val RefreshIconSize = 14.dp

/** 可刷新的数值型小组件底部状态行枚举：刷新中、带核对时刻（含低余量）、仅低余量或提示手动刷新。 */
internal sealed interface WidgetStatusCaption {
    data object Refreshing : WidgetStatusCaption
    data class Updated(val formattedTime: String, val isLow: Boolean) : WidgetStatusCaption
    data object LowOnly : WidgetStatusCaption
    data object TapToRefresh : WidgetStatusCaption
}

internal fun resolveWidgetStatusCaption(
    isLow: Boolean,
    formattedFetchedAt: String?,
    isRefreshing: Boolean,
): WidgetStatusCaption {
    if (isRefreshing) return WidgetStatusCaption.Refreshing
    return when {
        isLow && formattedFetchedAt != null -> WidgetStatusCaption.Updated(formattedFetchedAt, isLow = true)
        isLow -> WidgetStatusCaption.LowOnly
        formattedFetchedAt != null -> WidgetStatusCaption.Updated(formattedFetchedAt, isLow = false)
        else -> WidgetStatusCaption.TapToRefresh
    }
}

internal fun isSameCampusDay(fetchedAt: Instant, now: Instant): Boolean =
    fetchedAt.toLocalDateTime(CampusZone).date == now.toLocalDateTime(CampusZone).date

@Composable
internal fun rememberFormattedFetchedAt(fetchedAt: Instant?, now: Instant): String? {
    if (fetchedAt == null) return null
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0]
    val timeFormatter = rememberClassTimeFormatter()
    val dateFormatter = remember(locale) { platformLocalizedFormatter(DateSkeleton, locale) }
    val local = fetchedAt.toLocalDateTime(CampusZone)
    return if (isSameCampusDay(fetchedAt, now)) {
        timeFormatter.format(local.time)
    } else {
        dateFormatter.format(local.date)
    }
}

@Composable
internal fun WidgetRefreshButton(
    onClick: Action?,
    contentDescription: String,
) {
    val base = GlanceModifier.size(RefreshHitSize)
    val modifier = if (onClick != null) base.clickable(onClick) else base
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(RefreshIconSize),
            colorFilter = ColorFilter.tint(LocalWidgetColors.current.content.withAlpha(StatusCaptionAlpha).provider),
        )
    }
}

@Composable
internal fun WidgetStatusCaptionText(
    caption: WidgetStatusCaption,
    @StringRes lowTextRes: Int,
    @StringRes lowUpdatedTextRes: Int,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current
    val (text, style) = when (caption) {
        WidgetStatusCaption.Refreshing ->
            widgetString(R.string.widget_electricity_refreshing) to widgetTextStyle(11.sp, alpha = StatusCaptionAlpha)
        is WidgetStatusCaption.Updated -> if (caption.isLow) {
            widgetString(lowUpdatedTextRes, caption.formattedTime) to
                widgetTextStyle(11.sp, color = colors.error)
        } else {
            widgetString(R.string.widget_electricity_updated, caption.formattedTime) to
                widgetTextStyle(11.sp, alpha = StatusCaptionAlpha)
        }
        WidgetStatusCaption.LowOnly ->
            widgetString(lowTextRes) to widgetTextStyle(11.sp, color = colors.error)
        WidgetStatusCaption.TapToRefresh ->
            widgetString(R.string.widget_electricity_tap_refresh) to widgetTextStyle(11.sp, alpha = StatusCaptionAlpha)
    }
    WidgetText(text = text, style = style, maxLines = 1, modifier = modifier)
}
