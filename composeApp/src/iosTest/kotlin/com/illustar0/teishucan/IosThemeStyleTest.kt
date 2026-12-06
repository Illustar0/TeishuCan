package com.illustar0.teishucan

import com.illustar0.teishucan.domain.ThemeMode
import platform.UIKit.UIUserInterfaceStyle
import kotlin.test.Test
import kotlin.test.assertEquals

class IosThemeStyleTest {
    @Test
    fun systemThemeMode_mapsToUnspecifiedStyle() {
        assertEquals(
            UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified,
            ThemeMode.System.toUiUserInterfaceStyle(),
        )
    }

    @Test
    fun explicitThemeModes_mapToMatchingUiKitStyles() {
        assertEquals(
            UIUserInterfaceStyle.UIUserInterfaceStyleLight,
            ThemeMode.Light.toUiUserInterfaceStyle(),
        )
        assertEquals(
            UIUserInterfaceStyle.UIUserInterfaceStyleDark,
            ThemeMode.Dark.toUiUserInterfaceStyle(),
        )
    }
}
