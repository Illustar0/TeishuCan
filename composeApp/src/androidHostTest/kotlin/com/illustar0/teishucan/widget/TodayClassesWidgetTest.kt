package com.illustar0.teishucan.widget

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SmallFontScale = 0.85f
private const val DefaultFontScale = 1f
private const val MediumFontScale = 1.15f
private const val HugeFontScale = 1.6f
private const val MaxScale = 1.25f
private const val Base24HourDp = 46f
private const val Base12HourDp = 64f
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
}
