package com.illustar0.teishucan.widget

import android.appwidget.AppWidgetManager
import com.illustar0.teishucan.domain.ElectricityMeter
import com.illustar0.teishucan.domain.MeterLocation
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.ThemeSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val LowSampleKwh = 6.8
private const val VeryLowSampleKwh = 3.2
private const val NormalSampleKwh = 42.5
private const val AcWidgetId = 101
private const val LightWidgetId = 102
private const val OrphanWidgetId = 103
private const val UnboundWidgetId = 999
private const val LongReadingWidthDp = 142f
private const val UnitWidthDp = 30f
private const val NarrowFiveColContentWidthDp = 92f
private const val UnitGapDp = 4f
private const val MaxUnitFontSizeSp = 14f

class ElectricityWidgetTest {
    @Test
    fun statusCaptionPrioritizesRefreshingOverLowBalanceAndTimestamp() {
        val caption = resolveElectricityStatusCaption(
            kilowattHours = VeryLowSampleKwh,
            formattedFetchedAt = "17:30",
            isRefreshing = true,
        )

        assertEquals(ElectricityStatusCaption.Refreshing, caption)
    }

    @Test
    fun statusCaptionMarksLowBalanceWithOrWithoutTimestamp() {
        assertEquals(
            ElectricityStatusCaption.Updated(formattedTime = "17:30", isLow = true),
            resolveElectricityStatusCaption(
                kilowattHours = LowSampleKwh,
                formattedFetchedAt = "17:30",
                isRefreshing = false,
            ),
        )
        assertEquals(
            ElectricityStatusCaption.LowOnly,
            resolveElectricityStatusCaption(
                kilowattHours = LowSampleKwh,
                formattedFetchedAt = null,
                isRefreshing = false,
            ),
        )
    }

    @Test
    fun statusCaptionReturnsNormalUpdatedOrTapToRefresh() {
        assertEquals(
            ElectricityStatusCaption.Updated(formattedTime = "17:30", isLow = false),
            resolveElectricityStatusCaption(
                kilowattHours = NormalSampleKwh,
                formattedFetchedAt = "17:30",
                isRefreshing = false,
            ),
        )
        assertEquals(
            ElectricityStatusCaption.TapToRefresh,
            resolveElectricityStatusCaption(kilowattHours = null, formattedFetchedAt = null, isRefreshing = false),
        )
    }

    @Test
    fun sameCampusDayComparesDatesInAsiaShanghaiTimezone() {
        val lateNightShanghai = Instant.parse("2026-12-25T15:50:00Z")
        val afterMidnightShanghai = Instant.parse("2026-12-25T16:10:00Z")

        assertTrue(isSameCampusDay(lateNightShanghai, Instant.parse("2026-12-25T08:00:00Z")))
        assertFalse(isSameCampusDay(lateNightShanghai, afterMidnightShanghai))
    }

    @Test
    fun boundReadingResolvesEachWidgetIndependentlyAndReturnsNullWhenDeleted() {
        val ac = MeterReading(ElectricityMeter("m-ac", "空调", MeterLocation("r1", "柳园 / 301")), NormalSampleKwh)
        val light = MeterReading(ElectricityMeter("m-light", "照明", MeterLocation("r2", "柳园 / 301")), LowSampleKwh)
        val content = ElectricityWidgetContent(
            meters = listOf(ac, light),
            meterByWidgetId = mapOf(
                AcWidgetId to "m-ac",
                LightWidgetId to "m-light",
                OrphanWidgetId to "deleted-id",
            ),
            fetchedAt = null,
            isRefreshing = false,
            isSignedOut = false,
            theme = ThemeSettings(),
            now = Instant.parse("2026-12-25T10:00:00Z"),
            locale = Locale.SIMPLIFIED_CHINESE,
            is24Hour = true,
        )

        assertEquals(ac, content.boundReadingFor(AcWidgetId))
        assertEquals(light, content.boundReadingFor(LightWidgetId))
        assertNull(content.boundReadingFor(OrphanWidgetId))
        assertNull(content.boundReadingFor(UnboundWidgetId))
    }

    @Test
    fun onlyStandardElectricityReceiverPublishesSystemPreview() {
        val previewable = ElectricityWidgetSpecs.filter { it.publishesSystemPreview }.map { it.receiver }

        assertEquals(listOf(ElectricityWidgetReceiver::class), previewable)
    }

    @Test
    fun fourDigitElectricityReadingShrinksSmoothlyToFitNarrowFiveColumnCard() {
        val longReadingMetrics = TimeLineMetrics(
            timeWidth = LongReadingWidthDp,
            unitWidth = UnitWidthDp,
            fontScale = 1f,
        )

        val typography = fitTimeLineTypography(
            metrics = longReadingMetrics,
            availableWidth = NarrowFiveColContentWidthDp,
            maxTimeFontSizeSp = MaxElectricityValueFontSizeSp,
            minTimeFontSizeSp = MinElectricityValueFontSizeSp,
        )
        val renderedWidth = longReadingMetrics.timeWidth * (typography.timeFontSizeSp / MaxElectricityValueFontSizeSp) +
            UnitGapDp +
            longReadingMetrics.unitWidth * (typography.unitFontSizeSp / MaxUnitFontSizeSp)

        assertTrue(typography.timeFontSizeSp < MaxElectricityValueFontSizeSp)
        assertTrue(renderedWidth <= NarrowFiveColContentWidthDp)
    }

    @Test
    fun configureValidatorAcceptsOnlyOwnedElectricityWidgetProviders() {
        val pkg = "com.illustar0.teishucan"
        val providers = mapOf(
            AcWidgetId to (pkg to ElectricityWidgetReceiver::class.java.name),
            LightWidgetId to (pkg to MiuiElectricityWidgetReceiver::class.java.name),
            OrphanWidgetId to (pkg to NextClassWidgetReceiver::class.java.name),
            UnboundWidgetId to ("com.other.app" to ElectricityWidgetReceiver::class.java.name),
        )

        assertTrue(isOwnedElectricityWidgetProvider(pkg, AcWidgetId, providers::get))
        assertTrue(isOwnedElectricityWidgetProvider(pkg, LightWidgetId, providers::get))
        assertFalse(isOwnedElectricityWidgetProvider(pkg, OrphanWidgetId, providers::get))
        assertFalse(isOwnedElectricityWidgetProvider(pkg, UnboundWidgetId, providers::get))
        assertFalse(isOwnedElectricityWidgetProvider(pkg, AppWidgetManager.INVALID_APPWIDGET_ID, providers::get))
    }

    @Test
    fun configureTargetResolutionPrefersProviderConfigureAndFallsBackToPackageActivity() {
        val providerTarget = "com.illustar0.teishucan" to "com.illustar0.teishucan.ElectricityWidgetConfigureActivity"
        val fallbackTarget = "com.illustar0.teishucan" to "com.illustar0.teishucan.FallbackConfigureActivity"

        assertEquals(
            providerTarget,
            resolveElectricityConfigureTarget(
                appWidgetId = AcWidgetId,
                providerConfigureOf = { providerTarget },
                packageConfigureActivity = { fallbackTarget },
            ),
        )
        assertEquals(
            fallbackTarget,
            resolveElectricityConfigureTarget(
                appWidgetId = AcWidgetId,
                providerConfigureOf = { null },
                packageConfigureActivity = { fallbackTarget },
            ),
        )
        assertNull(
            resolveElectricityConfigureTarget(
                appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
                providerConfigureOf = { providerTarget },
                packageConfigureActivity = { fallbackTarget },
            ),
        )
    }

    @Test
    fun miuiWidgetIdRemapExtractsPendingCrossHostMoveAndIgnoresCompletedOrNormalOptions() {
        val activeMove = checkNotNull(
            extractMiuiWidgetIdRemap(
                appWidgetId = LightWidgetId,
                isIdChanged = true,
                isIdChangedComplete = false,
                oldWidgetIds = intArrayOf(AcWidgetId),
                newWidgetIds = intArrayOf(LightWidgetId),
            ),
        )
        assertEquals(listOf(AcWidgetId), activeMove.oldWidgetIds.toList())
        assertEquals(listOf(LightWidgetId), activeMove.newWidgetIds.toList())

        val implicitTargetMove = checkNotNull(
            extractMiuiWidgetIdRemap(
                appWidgetId = LightWidgetId,
                isIdChanged = true,
                isIdChangedComplete = false,
                oldWidgetIds = intArrayOf(AcWidgetId),
                newWidgetIds = null,
            ),
        )
        assertEquals(listOf(LightWidgetId), implicitTargetMove.newWidgetIds.toList())

        assertNull(
            extractMiuiWidgetIdRemap(
                appWidgetId = LightWidgetId,
                isIdChanged = true,
                isIdChangedComplete = true,
                oldWidgetIds = intArrayOf(AcWidgetId),
                newWidgetIds = intArrayOf(LightWidgetId),
            ),
        )
        assertNull(
            extractMiuiWidgetIdRemap(
                appWidgetId = LightWidgetId,
                isIdChanged = false,
                isIdChangedComplete = false,
                oldWidgetIds = intArrayOf(AcWidgetId),
                newWidgetIds = intArrayOf(LightWidgetId),
            ),
        )
    }
}
