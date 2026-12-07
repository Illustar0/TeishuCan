package com.illustar0.teishucan.widget

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SmallFontScale = 0.85f
private const val DefaultFontScale = 1f
private const val MediumFontScale = 1.15f
private const val LargeFontScale = 1.3f
private const val HugeFontScale = 1.6f
private const val MaxScale = 1.25f
private const val Base24HourDp = 46f
private const val Base12HourDp = 64f
private const val MinBucketHeightDp = 110f
private const val TwoRowBucketHeightDp = 128f
private const val ThreeRowNoCaptionHeightDp = 152f
private const val ThreeRowWithCaptionHeightDp = 172f
private const val FourRowWithCaptionHeightDp = 216f
private const val TwoRows = 2
private const val ThreeRows = 3
private const val FourRows = 4
private const val Tolerance = 1e-3f

class TodayClassesWidgetTest {
    @Test
    fun lessonTimeColumnWidthUsesWiderBaseForTwelveHourClockAndCapsLargeFontScale() {
        assertEquals(
            Base24HourDp,
            lessonTimeColumnWidth(is24Hour = true, fontScale = DefaultFontScale).value,
            Tolerance,
        )
        assertEquals(
            Base12HourDp,
            lessonTimeColumnWidth(is24Hour = false, fontScale = DefaultFontScale).value,
            Tolerance,
        )
        assertEquals(
            Base24HourDp,
            lessonTimeColumnWidth(is24Hour = true, fontScale = SmallFontScale).value,
            Tolerance,
        )
        assertEquals(
            (Base24HourDp.dp * MediumFontScale).value,
            lessonTimeColumnWidth(is24Hour = true, fontScale = MediumFontScale).value,
            Tolerance,
        )
        assertEquals(
            (Base12HourDp.dp * MaxScale).value,
            lessonTimeColumnWidth(is24Hour = false, fontScale = HugeFontScale).value,
            Tolerance,
        )
    }

    @Test
    fun lessonRowsThatFitMatchesResponsiveHeightTiersAndShrinksUnderLargeFontScale() {
        assertEquals(1, lessonRowsThatFit(MinBucketHeightDp.dp, hasCaption = true, fontScale = DefaultFontScale))
        assertEquals(
            TwoRows,
            lessonRowsThatFit(TwoRowBucketHeightDp.dp, hasCaption = true, fontScale = DefaultFontScale),
        )
        assertEquals(
            ThreeRows,
            lessonRowsThatFit(ThreeRowNoCaptionHeightDp.dp, hasCaption = false, fontScale = DefaultFontScale),
        )
        assertEquals(
            TwoRows,
            lessonRowsThatFit(ThreeRowNoCaptionHeightDp.dp, hasCaption = true, fontScale = DefaultFontScale),
        )
        assertEquals(
            ThreeRows,
            lessonRowsThatFit(ThreeRowWithCaptionHeightDp.dp, hasCaption = true, fontScale = DefaultFontScale),
        )
        assertEquals(
            FourRows,
            lessonRowsThatFit(FourRowWithCaptionHeightDp.dp, hasCaption = true, fontScale = DefaultFontScale),
        )
        val largeFontRows = lessonRowsThatFit(
            widgetHeight = ThreeRowWithCaptionHeightDp.dp,
            hasCaption = true,
            fontScale = LargeFontScale,
        )
        assertTrue(largeFontRows < ThreeRows)
    }
}
