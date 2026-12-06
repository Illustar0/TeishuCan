package com.illustar0.teishucan.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MaxTimeSp = 40f
private const val MinTimeSp = 18f
private const val MaxUnitSp = 14f
private const val MinUnitSp = 10f
private const val UnitGapDp = 4f
private const val BaselineRatio = 0.27f
private const val StandardBaselineLiftDp = (MaxTimeSp - MaxUnitSp) * BaselineRatio

private const val SampleTimeWidthDp = 100f
private const val SampleUnitWidthDp = 28f
private const val WideAvailableWidthDp = 180f
private const val CompactAvailableWidthDp = 102f
private const val MediumAvailableWidthDp = 110f
private const val ShortTimeWidthDp = 90f
private const val LongTwelveHourTimeWidthDp = 160f
private const val LargeFontScale = 1.3f
private const val ScaledTimeWidthDp = 130f
private const val ScaledUnitWidthDp = 36f
private const val Tolerance = 1e-3f

class NextClassTimeWidgetTest {
    @Test
    fun wideCellWithUnitKeepsMaxFontSizesAndStandardBaselineLift() {
        val typography = fitTimeLineTypography(
            metrics = TimeLineMetrics(timeWidth = SampleTimeWidthDp, unitWidth = SampleUnitWidthDp, fontScale = 1f),
            availableWidth = WideAvailableWidthDp,
        )

        assertEquals(MaxTimeSp, typography.timeFontSizeSp, absoluteTolerance = Tolerance)
        assertEquals(MaxUnitSp, typography.unitFontSizeSp, absoluteTolerance = Tolerance)
        assertEquals(StandardBaselineLiftDp, typography.unitBaselineLiftDp, absoluteTolerance = Tolerance)
    }

    @Test
    fun narrowCellWithUnitShrinksBothFontsSoLineFitsWithinAvailableWidth() {
        val metrics = TimeLineMetrics(timeWidth = SampleTimeWidthDp, unitWidth = SampleUnitWidthDp, fontScale = 1f)

        val typography = fitTimeLineTypography(metrics, CompactAvailableWidthDp)
        val renderedWidth = metrics.timeWidth * (typography.timeFontSizeSp / MaxTimeSp) +
            UnitGapDp +
            metrics.unitWidth * (typography.unitFontSizeSp / MaxUnitSp)

        assertTrue(typography.timeFontSizeSp < MaxTimeSp)
        assertTrue(typography.unitFontSizeSp < MaxUnitSp)
        assertTrue(typography.unitFontSizeSp >= MinUnitSp)
        assertTrue(renderedWidth <= CompactAvailableWidthDp)
        assertTrue(typography.unitBaselineLiftDp < StandardBaselineLiftDp)
    }

    @Test
    fun timeWithoutUnitKeepsMaxWhenItFitsAndShrinksWhenNarrow() {
        val fits = fitTimeLineTypography(
            metrics = TimeLineMetrics(timeWidth = ShortTimeWidthDp, unitWidth = 0f),
            availableWidth = MediumAvailableWidthDp,
        )
        assertEquals(MaxTimeSp, fits.timeFontSizeSp, absoluteTolerance = Tolerance)

        val longMetrics = TimeLineMetrics(timeWidth = LongTwelveHourTimeWidthDp, unitWidth = 0f)
        val shrunk = fitTimeLineTypography(longMetrics, availableWidth = CompactAvailableWidthDp)
        val renderedWidth = longMetrics.timeWidth * (shrunk.timeFontSizeSp / MaxTimeSp)

        assertTrue(shrunk.timeFontSizeSp < MaxTimeSp)
        assertTrue(renderedWidth <= CompactAvailableWidthDp)
    }

    @Test
    fun largeFontScaleWhenUnitHitsMinimumShrinksTimeFurtherToFitAndScalesBaselineLift() {
        val metrics = TimeLineMetrics(
            timeWidth = ScaledTimeWidthDp,
            unitWidth = ScaledUnitWidthDp,
            fontScale = LargeFontScale,
        )

        val typography = fitTimeLineTypography(metrics, CompactAvailableWidthDp)
        val renderedWidth = metrics.timeWidth * (typography.timeFontSizeSp / MaxTimeSp) +
            UnitGapDp +
            metrics.unitWidth * (typography.unitFontSizeSp / MaxUnitSp)

        assertEquals(MinUnitSp, typography.unitFontSizeSp, absoluteTolerance = Tolerance)
        assertTrue(renderedWidth <= CompactAvailableWidthDp)
        assertEquals(
            (typography.timeFontSizeSp - typography.unitFontSizeSp) * BaselineRatio * LargeFontScale,
            typography.unitBaselineLiftDp,
            absoluteTolerance = Tolerance,
        )
    }

    @Test
    fun zeroAvailableWidthClampsToMinimumFontSizesWithoutInvalidNumbers() {
        val typography = fitTimeLineTypography(
            metrics = TimeLineMetrics(timeWidth = SampleTimeWidthDp, unitWidth = SampleUnitWidthDp),
            availableWidth = 0f,
        )

        assertEquals(MinTimeSp, typography.timeFontSizeSp, absoluteTolerance = Tolerance)
        assertEquals(MinUnitSp, typography.unitFontSizeSp, absoluteTolerance = Tolerance)
        assertTrue(typography.unitBaselineLiftDp.isFinite() && typography.unitBaselineLiftDp >= 0f)
    }
}
