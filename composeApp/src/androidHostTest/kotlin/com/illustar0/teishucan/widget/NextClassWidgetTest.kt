package com.illustar0.teishucan.widget

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

private const val IconWidthDp = 38f
private const val CardPaddingDp = 14f
private const val ExpectedInsetDp = 30f
private const val NarrowIconWidthDp = 6f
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
}
