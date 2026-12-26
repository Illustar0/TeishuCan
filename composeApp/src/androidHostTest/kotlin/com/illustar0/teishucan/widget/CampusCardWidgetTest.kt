package com.illustar0.teishucan.widget

import com.illustar0.zzu.Decimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val VeryLowBalanceYuan = Decimal.parse("1.50")
private val LowBalanceYuan = Decimal.parse("8.50")
private val ThresholdBoundaryYuan = Decimal.parse("20.00")
private val NormalBalanceYuan = Decimal.parse("56.78")
private val OverdraftBalanceYuan = Decimal.parse("-2.00")
private const val LongAmountWidthDp = 136f
private const val CurrencyPrefixWidthDp = 14f
private const val NarrowFiveColContentWidthDp = 92f
private const val PrefixGapDp = 2f

class CampusCardWidgetTest {
    @Test
    fun statusCaptionPrioritizesRefreshingOverLowBalanceAndTimestamp() {
        val caption = resolveCampusCardStatusCaption(
            balanceYuan = VeryLowBalanceYuan,
            formattedFetchedAt = "17:30",
            isRefreshing = true,
        )

        assertEquals(WidgetStatusCaption.Refreshing, caption)
    }

    @Test
    fun statusCaptionMarksLowBalanceStrictlyBelowTwentyYuanIncludingOverdraft() {
        assertEquals(
            WidgetStatusCaption.Updated(formattedTime = "17:30", isLow = true),
            resolveCampusCardStatusCaption(
                balanceYuan = LowBalanceYuan,
                formattedFetchedAt = "17:30",
                isRefreshing = false,
            ),
        )
        assertEquals(
            WidgetStatusCaption.LowOnly,
            resolveCampusCardStatusCaption(
                balanceYuan = OverdraftBalanceYuan,
                formattedFetchedAt = null,
                isRefreshing = false,
            ),
        )
        assertEquals(
            WidgetStatusCaption.Updated(formattedTime = "17:30", isLow = false),
            resolveCampusCardStatusCaption(
                balanceYuan = ThresholdBoundaryYuan,
                formattedFetchedAt = "17:30",
                isRefreshing = false,
            ),
        )
    }

    @Test
    fun statusCaptionReturnsNormalUpdatedOrTapToRefreshWhenUnfetched() {
        assertEquals(
            WidgetStatusCaption.Updated(formattedTime = "17:30", isLow = false),
            resolveCampusCardStatusCaption(
                balanceYuan = NormalBalanceYuan,
                formattedFetchedAt = "17:30",
                isRefreshing = false,
            ),
        )
        assertEquals(
            WidgetStatusCaption.TapToRefresh,
            resolveCampusCardStatusCaption(
                balanceYuan = null,
                formattedFetchedAt = null,
                isRefreshing = false,
            ),
        )
    }

    @Test
    fun onlyStandardCampusCardReceiverPublishesSystemPreview() {
        val previewable = CampusCardWidgetSpecs.filter { it.publishesSystemPreview }.map { it.receiver }

        assertEquals(listOf(CampusCardWidgetReceiver::class), previewable)
    }

    @Test
    fun fourDigitCampusCardBalanceShrinksPrefixAndAmountToFitNarrowFiveColumnCard() {
        val longBalanceMetrics = TimeLineMetrics(
            timeWidth = LongAmountWidthDp,
            unitWidth = CurrencyPrefixWidthDp,
            fontScale = 1f,
        )

        val typography = fitTimeLineTypography(
            metrics = longBalanceMetrics,
            availableWidth = NarrowFiveColContentWidthDp,
            maxTimeFontSizeSp = MaxCampusCardValueFontSizeSp,
            minTimeFontSizeSp = MinCampusCardValueFontSizeSp,
            maxUnitFontSizeSp = MaxPrefixFontSizeSp,
            minUnitFontSizeSp = MinPrefixFontSizeSp,
            unitGapDp = PrefixGapDp,
        )
        val renderedWidth = longBalanceMetrics.unitWidth * (typography.unitFontSizeSp / MaxPrefixFontSizeSp) +
            PrefixGapDp +
            longBalanceMetrics.timeWidth * (typography.timeFontSizeSp / MaxCampusCardValueFontSizeSp)

        assertTrue(typography.timeFontSizeSp < MaxCampusCardValueFontSizeSp)
        assertTrue(renderedWidth <= NarrowFiveColContentWidthDp)
    }
}
