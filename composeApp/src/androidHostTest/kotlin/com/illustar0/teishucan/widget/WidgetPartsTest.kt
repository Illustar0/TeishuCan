package com.illustar0.teishucan.widget

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OnePeriod = 1
private const val TwoPeriods = 2
private const val ThreePeriods = 3
private const val FourPeriods = 4
private const val CompactContentWidthDp = 102f
private const val WideContentWidthDp = 160f
private const val TinyWidthDp = 10f
private const val Tolerance = 1e-2f

class WidgetPartsTest {
    @Test
    fun periodSegmentWidthProducesUniformSegmentsWhoseTotalSpanMatchesAvailableWidth() {
        val schedules = listOf(
            listOf(FourPeriods, FourPeriods, TwoPeriods),
            listOf(FourPeriods, FourPeriods, ThreePeriods),
            listOf(FourPeriods, OnePeriod, FourPeriods, TwoPeriods),
        )
        for (groups in schedules) {
            val spec = CompactPeriodStripSpec
            val segWidth = periodSegmentWidth(CompactContentWidthDp.dp, groups, spec)
            val totalPeriods = groups.sum()
            val reconstructed = segWidth * totalPeriods +
                spec.segmentGap * (totalPeriods - groups.size) +
                (spec.dotSize + spec.separatorGap * 2) * (groups.size - 1)
            assertEquals(CompactContentWidthDp, reconstructed.value, Tolerance)
        }
    }

    @Test
    fun compactSpecKeepsTenAndElevenPeriodSegmentsWiderThanHeightOnNarrowFiveColumnCards() {
        val tenPeriodWidth = periodSegmentWidth(
            availableWidth = CompactContentWidthDp.dp,
            groupSizes = listOf(FourPeriods, FourPeriods, TwoPeriods),
            spec = CompactPeriodStripSpec,
        )
        val elevenPeriodWidth = periodSegmentWidth(
            availableWidth = CompactContentWidthDp.dp,
            groupSizes = listOf(FourPeriods, FourPeriods, ThreePeriods),
            spec = CompactPeriodStripSpec,
        )
        assertTrue(tenPeriodWidth > CompactPeriodStripSpec.segmentHeight)
        assertTrue(elevenPeriodWidth > CompactPeriodStripSpec.segmentHeight)
    }

    @Test
    fun periodChunkSizeCoversCommonSchedulesAndFallsBackGracefullyOnCoprimeCounts() {
        assertEquals(1, periodChunkSize(listOf(FourPeriods, ThreePeriods, OnePeriod)))
        assertEquals(TwoPeriods, periodChunkSize(listOf(FourPeriods, FourPeriods, TwoPeriods)))
        assertEquals(TwoPeriods, periodChunkSize(listOf(FourPeriods, TwoPeriods, FourPeriods, TwoPeriods)))
        assertNull(periodChunkSize(listOf(FourPeriods, FourPeriods, ThreePeriods)))
        assertNull(periodChunkSize(listOf(FourPeriods, OnePeriod, FourPeriods, TwoPeriods)))
    }

    @Test
    fun periodSegmentWidthClampsToZeroOnDegenerateInputs() {
        assertEquals(0f, periodSegmentWidth(WideContentWidthDp.dp, emptyList()).value, Tolerance)
        assertEquals(
            0f,
            periodSegmentWidth(TinyWidthDp.dp, listOf(FourPeriods, FourPeriods, TwoPeriods)).value,
            Tolerance,
        )
    }
}
