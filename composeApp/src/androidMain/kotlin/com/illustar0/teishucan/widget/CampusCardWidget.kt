package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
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
import com.illustar0.teishucan.domain.isLowCampusCardBalance
import com.illustar0.teishucan.platform.localizedForApp
import com.illustar0.teishucan.platform.openAppIntent
import com.illustar0.teishucan.shared.R
import com.illustar0.teishucan.ui.component.splitYuan
import com.illustar0.zzu.Decimal
import kotlin.time.Instant
import kotlinx.coroutines.launch

internal const val MaxCampusCardValueFontSizeSp = 38f
internal const val MinCampusCardValueFontSizeSp = 13f
private const val NormalPrefixAlpha = 0.72f
private const val LowPrefixAlpha = 0.85f

internal val CampusCardResponsiveSizes = cartesianSizes(CardResponsiveWidths, listOf(110.dp))

internal fun resolveCampusCardStatusCaption(
    balanceYuan: Decimal?,
    formattedFetchedAt: String?,
    isRefreshing: Boolean,
): WidgetStatusCaption = resolveWidgetStatusCaption(
    isLow = balanceYuan != null && isLowCampusCardBalance(balanceYuan),
    formattedFetchedAt = formattedFetchedAt,
    isRefreshing = isRefreshing,
)

/**
 * 2×2 “校园卡余额”卡片（方案 A 电表同构版式）：顶栏显示标题与右上角刷新按钮，次行提示点按打开充值，
 * 下半区独立一行放大 `¥` 与人民币余额，底行显示最近核对时刻或低余额提醒。
 */
internal class CampusCardWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*>? = null

    override val sizeMode: SizeMode = SizeMode.Responsive(CampusCardResponsiveSizes)

    override val previewSizeMode: PreviewSizeMode = SquareWidgetPreviewSizes

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgets = (context.applicationContext as AndroidAppGraphOwner).appGraph.campusCardWidgets
        val initial = widgets.currentContent()
        val openRecharge = actionStartActivity(context.openAppIntent(AppDeepLink.CampusCardRecharge))
        provideContent {
            val content by widgets.updates.collectAsState(initial)
            val localizedContext = remember(context, content.locale, content.is24Hour) {
                context.localizedForApp()
            }
            WidgetFrame(
                localizedContext = localizedContext,
                theme = content.theme,
                onClick = openRecharge,
            ) {
                CampusCardWidgetBody(
                    content = content,
                    isPreview = false,
                )
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val localizedContext = context.localizedForApp()
        val content = (context.applicationContext as AndroidAppGraphOwner)
            .appGraph
            .campusCardWidgets
            .previewContent(localizedContext)
        provideContent {
            WidgetFrame(localizedContext = localizedContext, theme = content.theme) {
                CampusCardWidgetBody(
                    content = content,
                    isPreview = true,
                )
            }
        }
    }
}

@Composable
private fun CampusCardWidgetBody(
    content: CampusCardWidgetContent,
    isPreview: Boolean,
) {
    if (content.isSignedOut) {
        SignedOutNotice()
    } else {
        CampusCardBalanceCard(
            balanceYuan = content.balanceYuan,
            fetchedAt = content.fetchedAt,
            now = content.now,
            isRefreshing = content.isRefreshing,
            isPreview = isPreview,
        )
    }
}

@Composable
private fun CampusCardBalanceCard(
    balanceYuan: Decimal?,
    fetchedAt: Instant?,
    now: Instant,
    isRefreshing: Boolean,
    isPreview: Boolean,
) {
    val colors = LocalWidgetColors.current
    val width = LocalSize.current.width
    val padding = cardPadding(width)
    val contentWidth = (width - padding * 2).coerceAtLeast(0.dp)
    val formattedFetchedAt = rememberFormattedFetchedAt(fetchedAt, now)
    val caption = resolveCampusCardStatusCaption(
        balanceYuan = balanceYuan,
        formattedFetchedAt = formattedFetchedAt,
        isRefreshing = isRefreshing,
    )

    Column(modifier = GlanceModifier.fillMaxSize().padding(padding)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetText(
                text = widgetString(R.string.widget_campus_card_title),
                style = widgetTextStyle(15.5.sp, isBold = true),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            WidgetRefreshButton(
                onClick = if (isPreview) null else actionRunCallback<RefreshCampusCardWidgetAction>(),
                contentDescription = widgetString(R.string.widget_campus_card_refresh),
            )
        }
        WidgetText(
            text = widgetString(R.string.widget_campus_card_subtitle),
            style = labelTextStyle(),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = 2.dp),
        )
        Spacer(GlanceModifier.defaultWeight())
        if (balanceYuan == null) {
            WidgetText(
                text = widgetString(R.string.widget_not_fetched),
                style = widgetTextStyle(24.sp, alpha = LabelAlpha, isBold = true),
                maxLines = 1,
            )
        } else {
            val parts = splitYuan(balanceYuan)
            val isLow = isLowCampusCardBalance(balanceYuan)
            val typography = fitTimeLineTypography(
                metrics = LocalContext.current.measurePrefixValueMetrics(
                    prefixText = parts.prefix,
                    valueText = parts.amount,
                    maxValueFontSizeSp = MaxCampusCardValueFontSizeSp,
                ),
                availableWidth = contentWidth.value,
                maxTimeFontSizeSp = MaxCampusCardValueFontSizeSp,
                minTimeFontSizeSp = MinCampusCardValueFontSizeSp,
                maxUnitFontSizeSp = MaxPrefixFontSizeSp,
                minUnitFontSizeSp = MinPrefixFontSizeSp,
                unitGapDp = PrefixGap.value,
            )
            PrefixValueRow(
                prefixText = parts.prefix,
                valueText = parts.amount,
                typography = typography,
                valueColor = if (isLow) colors.error else colors.content,
                prefixAlpha = if (isLow) LowPrefixAlpha else NormalPrefixAlpha,
            )
        }
        WidgetStatusCaptionText(
            caption = caption,
            lowTextRes = R.string.widget_campus_card_low,
            lowUpdatedTextRes = R.string.widget_campus_card_low_updated,
            modifier = GlanceModifier.padding(top = 4.dp),
        )
    }
}

class RefreshCampusCardWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.campusCardWidgets.refreshBalance(onlyIfStale = false)
    }
}

abstract class CampusCardWidgetBaseReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CampusCardWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        launch(context) { it.onWidgetUpdate() }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        launch(context) { it.clearCacheIfEmpty() }
    }

    private fun launch(context: Context, block: suspend (CampusCardWidgets) -> Unit) {
        val appGraph = (context.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.applicationScope.launch { block(appGraph.campusCardWidgets) }
    }
}

class CampusCardWidgetReceiver : CampusCardWidgetBaseReceiver()

class MiuiCampusCardWidgetReceiver : CampusCardWidgetBaseReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val resolved = resolveMiuiReceivedIntent(context, javaClass, intent) ?: return
        super.onReceive(context, resolved)
    }
}
