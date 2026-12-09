package com.illustar0.teishucan.domain

import kotlinx.serialization.Serializable

private val DefaultPredictiveBackAnimation = PredictiveBackAnimation.Miuix

enum class ThemeMode {
    System,
    Light,
    Dark;

    fun isDark(isSystemDark: Boolean): Boolean = when (this) {
        System -> isSystemDark
        Light -> false
        Dark -> true
    }
}

enum class SeedColor(val argb: Int) {
    Blue(0xFF3482FF.toInt()),
    Green(0xFF36D167.toInt()),
    Purple(0xFF7C4DFF.toInt()),
    Yellow(0xFFFFB21D.toInt()),
    Orange(0xFFFF5722.toInt()),
    Pink(0xFFE91E63.toInt()),
    Teal(0xFF00BCD4.toInt()),
    Red(0xFFE53935.toInt()),
}

enum class PaletteStyle {
    TonalSpot,
    Neutral,
    Vibrant,
    Expressive,
    Rainbow,
    FruitSalad,
    Monochrome,
    Fidelity,
    Content;

    val supportsSpec2025: Boolean
        get() = when (this) {
            TonalSpot, Neutral, Vibrant, Expressive -> true
            Rainbow, FruitSalad, Monochrome, Fidelity, Content -> false
        }
}

enum class ColorSpec { Spec2021, Spec2025 }

enum class PredictiveBackAnimation {
    None,
    Aosp,
    Miuix,
    Scale,
    Classic,
}

enum class PredictiveBackExitDirection {
    FollowGesture,
    AlwaysRight,
    AlwaysLeft,
}

/** 主页面底部导航的样式。 */
enum class NavigationBarStyle {
    /** Miuix 的玻璃悬浮导航栏。 */
    Glass,

    /** 贴底的经典导航栏。 */
    Classic,

    /** 带折射效果的液态玻璃悬浮导航栏，需要着色器支持。 */
    LiquidGlass,
}

@Serializable
data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.System,
    val isMonetEnabled: Boolean = false,
    val isWallpaperColorEnabled: Boolean = true,
    val seedColor: SeedColor = SeedColor.Blue,
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    val colorSpec: ColorSpec = ColorSpec.Spec2025,
    val isBlurEnabled: Boolean = true,
    val navigationBarStyle: NavigationBarStyle = NavigationBarStyle.Glass,
    val predictiveBackAnimation: PredictiveBackAnimation = DefaultPredictiveBackAnimation,
    val predictiveBackExitDirection: PredictiveBackExitDirection = PredictiveBackExitDirection.AlwaysRight,
) {
    /** 实际采用的规格；切到只支持 2021 的风格再切回来时，保存的选择不会丢。 */
    val effectiveColorSpec: ColorSpec
        get() = if (paletteStyle.supportsSpec2025) colorSpec else ColorSpec.Spec2021

    fun usesWallpaperColor(isWallpaperColorSupported: Boolean): Boolean =
        isMonetEnabled && isWallpaperColorEnabled && isWallpaperColorSupported

    /**
     * 实际采用的返回动画。系统不支持预测性返回时设置页不提供这一项，
     * 从别的设备恢复来的选择在这里无从改回，所以一律用默认动画。
     */
    fun effectivePredictiveBackAnimation(isPredictiveBackSupported: Boolean): PredictiveBackAnimation =
        if (isPredictiveBackSupported) predictiveBackAnimation else DefaultPredictiveBackAnimation

    /**
     * 实际采用的底栏样式。不支持着色器时设置页不提供液态玻璃，
     * 从别的设备恢复来的这一选择改用玻璃底栏。
     */
    fun effectiveNavigationBarStyle(isShaderEffectSupported: Boolean): NavigationBarStyle =
        if (navigationBarStyle == NavigationBarStyle.LiquidGlass && !isShaderEffectSupported) {
            NavigationBarStyle.Glass
        } else {
            navigationBarStyle
        }
}
