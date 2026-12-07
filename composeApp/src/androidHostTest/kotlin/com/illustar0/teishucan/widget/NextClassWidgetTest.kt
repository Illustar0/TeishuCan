package com.illustar0.teishucan.widget

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val IconWidthDp = 38f
private const val CardPaddingDp = 14f
private const val ExpectedInsetDp = 30f
private const val NarrowIconWidthDp = 6f
private const val FiveColumnTwoCellWidthDp = 127.7f
private const val FourColumnTwoCellWidthDp = 162f
private const val FiveColumnThreeCellWidthDp = 196f
private const val MaxAndroidResponsiveSizes = 16
private const val Tolerance = 1e-3f

class NextClassWidgetTest {
    @Test
    fun locationEndInsetSubtractsExistingCardPaddingFromIconClearance() {
        assertEquals(
            ExpectedInsetDp,
            locationEndInset(iconWidth = IconWidthDp.dp, cardPadding = CardPaddingDp.dp).value,
            Tolerance,
        )
        assertEquals(
            0f,
            locationEndInset(iconWidth = NarrowIconWidthDp.dp, cardPadding = CardPaddingDp.dp).value,
            Tolerance,
        )
    }

    @Test
    fun compactCardThresholdDistinguishesFiveColumnTwoByTwoFromWiderCells() {
        assertTrue(FiveColumnTwoCellWidthDp.dp.isCompactCardWidth)
        assertEquals(CompactWidgetPadding, cardPadding(FiveColumnTwoCellWidthDp.dp))

        assertFalse(FourColumnTwoCellWidthDp.dp.isCompactCardWidth)
        assertEquals(WidgetPadding, cardPadding(FourColumnTwoCellWidthDp.dp))
        assertFalse(FiveColumnThreeCellWidthDp.dp.isCompactCardWidth)
    }

    @Test
    fun responsiveSizeSetsStayWithinAndroidMaxInitViewCount() {
        assertTrue(NextClassResponsiveSizes.size in 1..MaxAndroidResponsiveSizes)
        assertTrue(NextClassTimeResponsiveSizes.size in 1..MaxAndroidResponsiveSizes)
        assertTrue(TodayClassesResponsiveSizes.size in 1..MaxAndroidResponsiveSizes)
    }
}
