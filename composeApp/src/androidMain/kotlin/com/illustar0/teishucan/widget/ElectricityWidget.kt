package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import com.illustar0.teishucan.di.AndroidAppGraphOwner
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.compactMeterLocationPath
import com.illustar0.teishucan.domain.isLowElectricity
import com.illustar0.teishucan.platform.localizedForApp
import com.illustar0.teishucan.platform.openAppIntent
import com.illustar0.teishucan.shared.R
import com.illustar0.teishucan.ui.component.formatKilowattHours
import kotlin.time.Instant
import kotlinx.coroutines.launch

internal const val MaxElectricityValueFontSizeSp = 38f
internal const val MinElectricityValueFontSizeSp = 13f
private const val NormalUnitAlpha = 0.7f
private const val LowUnitAlpha = 0.82f

internal val ElectricityResponsiveSizes = cartesianSizes(CardResponsiveWidths, listOf(110.dp))

internal fun resolveElectricityStatusCaption(
    kilowattHours: Double?,
    formattedFetchedAt: String?,
    isRefreshing: Boolean,
): WidgetStatusCaption = resolveWidgetStatusCaption(
    isLow = kilowattHours != null && isLowElectricity(kilowattHours),
    formattedFetchedAt = formattedFetchedAt,
    isRefreshing = isRefreshing,
)

/**
 * 2×2 “宿舍电量”卡片（方案 B 标题置顶版式）：顶栏显示电表名与右上角刷新按钮，次行显示缩写房间位置，
 * 下半区独立一行放大剩余电量与 `kWh`，底行显示最近核对时间或低电量提醒。
 */
internal class ElectricityWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*>? = null

    override val sizeMode: SizeMode = SizeMode.Responsive(ElectricityResponsiveSizes)

    override val previewSizeMode: PreviewSizeMode = SquareWidgetPreviewSizes

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgets = (context.applicationContext as AndroidAppGraphOwner).appGraph.electricityWidgets
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }
            .getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        val initial = widgets.currentContent()
        val openElectricity = actionStartActivity(context.openAppIntent(AppDeepLink.Electricity))
        val openConfigure = actionStartActivity(configureElectricityWidgetIntent(context, appWidgetId))
        provideContent {
            val content by widgets.updates.collectAsState(initial)
            val localizedContext = remember(context, content.locale, content.is24Hour) {
                context.localizedForApp()
            }
            val boundReading = content.boundReadingFor(appWidgetId)
            val cardAction = when {
                content.isSignedOut || content.meters.isEmpty() || boundReading != null -> openElectricity
                else -> openConfigure
            }
            WidgetFrame(
                localizedContext = localizedContext,
                theme = content.theme,
                onClick = cardAction,
            ) {
                ElectricityWidgetBody(
                    content = content,
                    reading = boundReading,
                    isPreview = false,
                )
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val localizedContext = context.localizedForApp()
        val content = (context.applicationContext as AndroidAppGraphOwner)
            .appGraph
            .electricityWidgets
            .previewContent(localizedContext)
        val previewReading = content.boundReadingFor(AppWidgetManager.INVALID_APPWIDGET_ID)
        provideContent {
            WidgetFrame(localizedContext = localizedContext, theme = content.theme) {
                ElectricityWidgetBody(
                    content = content,
                    reading = previewReading,
                    isPreview = true,
                )
            }
        }
    }
}

@Composable
private fun ElectricityWidgetBody(
    content: ElectricityWidgetContent,
    reading: MeterReading?,
    isPreview: Boolean,
) {
    when {
        content.isSignedOut -> SignedOutNotice()
        content.meters.isEmpty() -> UnboundElectricityNotice(
            headline = widgetString(R.string.widget_electricity_empty_title),
            summary = widgetString(R.string.widget_electricity_empty_summary),
        )
        reading == null -> UnboundElectricityNotice(
            headline = widgetString(R.string.widget_electricity_select_title),
            summary = widgetString(R.string.widget_electricity_select_summary),
        )
        else -> BoundElectricityCard(
            reading = reading,
            fetchedAt = content.fetchedAt,
            now = content.now,
            isRefreshing = content.isRefreshing,
            isPreview = isPreview,
        )
    }
}

@Composable
private fun BoundElectricityCard(
    reading: MeterReading,
    fetchedAt: Instant?,
    now: Instant,
    isRefreshing: Boolean,
    isPreview: Boolean,
) {
    val colors = LocalWidgetColors.current
    val width = LocalSize.current.width
    val padding = cardPadding(width)
    val contentWidth = (width - padding * 2).coerceAtLeast(0.dp)
    val compactLocation = compactMeterLocationPath(reading.meter.location.path)
    val formattedFetchedAt = rememberFormattedFetchedAt(fetchedAt, now)
    val caption = resolveElectricityStatusCaption(
        kilowattHours = reading.kilowattHours,
        formattedFetchedAt = formattedFetchedAt,
        isRefreshing = isRefreshing,
    )

    Column(modifier = GlanceModifier.fillMaxSize().padding(padding)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetText(
                text = reading.meter.name,
                style = widgetTextStyle(15.5.sp, isBold = true),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            WidgetRefreshButton(
                onClick = if (isPreview) null else actionRunCallback<RefreshElectricityWidgetAction>(),
                contentDescription = widgetString(R.string.widget_electricity_refresh),
            )
        }
        if (compactLocation.isNotEmpty()) {
            WidgetText(
                text = compactLocation,
                style = labelTextStyle(),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 2.dp),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        val kwh = reading.kilowattHours
        if (kwh == null) {
            WidgetText(
                text = widgetString(R.string.widget_not_fetched),
                style = widgetTextStyle(24.sp, alpha = LabelAlpha, isBold = true),
                maxLines = 1,
            )
        } else {
            val valueText = formatKilowattHours(kwh)
            val unitText = widgetString(R.string.widget_kilowatt_hour_unit)
            val isLow = isLowElectricity(kwh)
            val typography = fitTimeLineTypography(
                metrics = LocalContext.current.measureTimeLineMetrics(
                    timeText = valueText,
                    unitText = unitText,
                    maxTimeFontSizeSp = MaxElectricityValueFontSizeSp,
                ),
                availableWidth = contentWidth.value,
                maxTimeFontSizeSp = MaxElectricityValueFontSizeSp,
                minTimeFontSizeSp = MinElectricityValueFontSizeSp,
            )
            ValueUnitRow(
                valueText = valueText,
                unitText = unitText,
                typography = typography,
                valueColor = if (isLow) colors.error else colors.content,
                unitAlpha = if (isLow) LowUnitAlpha else NormalUnitAlpha,
            )
        }
        WidgetStatusCaptionText(
            caption = caption,
            lowTextRes = R.string.widget_electricity_low,
            lowUpdatedTextRes = R.string.widget_electricity_low_updated,
            modifier = GlanceModifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun UnboundElectricityNotice(headline: String, summary: String) {
    val padding = cardPadding(LocalSize.current.width)
    val colors = LocalWidgetColors.current
    Column(GlanceModifier.fillMaxSize().padding(padding)) {
        WidgetText(
            text = widgetString(R.string.widget_electricity),
            style = widgetTextStyle(12.sp, color = colors.primary),
            maxLines = 1,
        )
        WidgetText(
            text = headline,
            style = widgetTextStyle(22.sp, isBold = true),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = 4.dp),
        )
        Spacer(GlanceModifier.defaultWeight())
        WidgetText(
            text = summary,
            style = labelTextStyle(),
            maxLines = 2,
        )
    }
}

class RefreshElectricityWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.electricityWidgets.refreshEnergy(onlyIfStale = false)
    }
}

abstract class ElectricityWidgetBaseReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ElectricityWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        launch(context) { it.onWidgetUpdate(appWidgetIds) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val remap = extractMiuiWidgetIdRemap(appWidgetId, newOptions) ?: return
        val snapshotOptions = Bundle(newOptions)
        launch(context) { widgets ->
            widgets.onWidgetsRestored(remap.oldWidgetIds, remap.newWidgetIds) {
                acknowledgeMiuiWidgetIdRemap(appWidgetManager, appWidgetId, snapshotOptions)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.applicationScope.launch { appGraph.electricityWidgetBindings.unbind(appWidgetIds) }
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        launch(context) { it.onWidgetsRestored(oldWidgetIds, newWidgetIds) }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        launch(context) { it.clearCacheIfEmpty() }
    }

    private fun launch(context: Context, block: suspend (ElectricityWidgets) -> Unit) {
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.applicationScope.launch { block(appGraph.electricityWidgets) }
    }
}

class ElectricityWidgetReceiver : ElectricityWidgetBaseReceiver()

class MiuiElectricityWidgetReceiver : ElectricityWidgetBaseReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val resolved = resolveMiuiReceivedIntent(context, javaClass, intent) ?: return
        super.onReceive(context, resolved)
    }
}
