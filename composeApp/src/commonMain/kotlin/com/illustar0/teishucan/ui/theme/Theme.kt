package com.illustar0.teishucan.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.illustar0.teishucan.domain.ColorSpec
import com.illustar0.teishucan.domain.NavigationBarStyle
import com.illustar0.teishucan.domain.PaletteStyle
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.platform.platformWallpaperSeedColor
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

val LocalIsDarkTheme = staticCompositionLocalOf { false }

val SeedColor.color: Color
    get() = Color(argb)

private val ThemeSettings.colorSchemeMode: ColorSchemeMode
    get() = when (mode) {
        ThemeMode.System -> if (isMonetEnabled) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        ThemeMode.Light -> if (isMonetEnabled) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        ThemeMode.Dark -> if (isMonetEnabled) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
    }

private fun PaletteStyle.toMiuix(): ThemePaletteStyle = when (this) {
    PaletteStyle.TonalSpot -> ThemePaletteStyle.TonalSpot
    PaletteStyle.Neutral -> ThemePaletteStyle.Neutral
    PaletteStyle.Vibrant -> ThemePaletteStyle.Vibrant
    PaletteStyle.Expressive -> ThemePaletteStyle.Expressive
    PaletteStyle.Rainbow -> ThemePaletteStyle.Rainbow
    PaletteStyle.FruitSalad -> ThemePaletteStyle.FruitSalad
    PaletteStyle.Monochrome -> ThemePaletteStyle.Monochrome
    PaletteStyle.Fidelity -> ThemePaletteStyle.Fidelity
    PaletteStyle.Content -> ThemePaletteStyle.Content
}

private fun ColorSpec.toMiuix(): ThemeColorSpec = when (this) {
    ColorSpec.Spec2021 -> ThemeColorSpec.Spec2021
    ColorSpec.Spec2025 -> ThemeColorSpec.Spec2025
}

/**
 * 按这些主题设置配出的 Miuix 主题，[isDark] 只在跟随系统时决定深浅。
 * [wallpaperColor] 是系统壁纸的主色，设备不支持壁纸取色时为 `null`。
 */
internal fun ThemeSettings.themeController(wallpaperColor: Color?, isDark: Boolean): ThemeController {
    // keyColor 为 null 时 Miuix 会忽略 paletteStyle 和 colorSpec，因此开启壁纸取色时也显式传入壁纸主色。
    val keyColor = wallpaperColor?.takeIf { usesWallpaperColor(isWallpaperColorSupported = true) } ?: seedColor.color
    return ThemeController(
        colorSchemeMode = colorSchemeMode,
        keyColor = keyColor,
        colorSpec = effectiveColorSpec.toMiuix(),
        paletteStyle = paletteStyle.toMiuix(),
        isDark = isDark,
    )
}

/**
 * 按当前主题设置同时配出浅色与深色两套颜色，供桌面小组件等需要一次备齐双模式颜色的场景使用。
 * 应用固定为浅色或深色时，返回的两套颜色相同。
 */
@Composable
internal fun ThemeSettings.rememberDayNightColors(wallpaperColor: Color? = null): Pair<Colors, Colors> {
    val light = remember(this, wallpaperColor) { themeController(wallpaperColor, isDark = false) }
    val dark = remember(this, wallpaperColor) { themeController(wallpaperColor, isDark = true) }
    return light.currentColors() to dark.currentColors()
}

@Composable
fun TeishuCanTheme(
    settings: ThemeSettings,
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    val wallpaperColor = if (PlatformCapabilities.isWallpaperColorSupported) platformWallpaperSeedColor() else null
    val controller = remember(settings, isDark, wallpaperColor) { settings.themeController(wallpaperColor, isDark) }
    MiuixTheme(controller = controller) {
        CompositionLocalProvider(
            LocalIsBlurEnabled provides settings.isBlurEnabled,
            LocalIsLiquidGlassEnabled provides (
                settings.effectiveNavigationBarStyle(PlatformCapabilities.isShaderEffectSupported) ==
                    NavigationBarStyle.LiquidGlass
                ),
            LocalIsDarkTheme provides isDark,
            content = content,
        )
    }
}
