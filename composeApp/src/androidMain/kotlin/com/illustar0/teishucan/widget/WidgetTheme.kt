package com.illustar0.teishucan.widget

import android.content.Context
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.LocalContext
import androidx.glance.color.ColorProvider
import androidx.glance.color.isNightMode
import androidx.glance.unit.ColorProvider
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.ui.theme.rememberDayNightColors
import top.yukonga.miuix.kmp.theme.Colors

/**
 * 一种颜色在浅色、深色模式下的两个取值。Android 12 起由桌面按当时的深浅色挑选，
 * 更早的系统只在绘制小组件时按那一刻的模式取一个。
 */
@Immutable
internal data class DayNightColor(val day: Color, val night: Color) {
    val provider: ColorProvider
        get() = ColorProvider(day = day, night = night)

    fun withAlpha(alpha: Float): DayNightColor = DayNightColor(day.copy(alpha = alpha), night.copy(alpha = alpha))

    /** 按 [context] 此刻的深浅色取一个，给只能放一种颜色的地方用。 */
    fun resolve(context: Context): Color = if (context.isNightMode) night else day
}

/** 小组件用到的颜色，取自应用主题的浅色、深色两套配色。 */
@Immutable
internal class WidgetColors(light: Colors, dark: Colors) {
    val surface = DayNightColor(light.surfaceContainer, dark.surfaceContainer)

    /** 文字的颜色。没有课的节次这类弱化的图形也用它，靠不透明度区分层次。 */
    val content = DayNightColor(light.onSurface, dark.onSurface)

    val primary = DayNightColor(light.primary, dark.primary)

    val error = DayNightColor(light.error, dark.error)

    /** 节次条上隔开各个时段的圆点。 */
    val separator = DayNightColor(light.onSurfaceVariantActions, dark.onSurfaceVariantActions)
}

internal val LocalWidgetColors = staticCompositionLocalOf<WidgetColors> { error("WidgetColors not provided") }

/**
 * 按应用的主题设置 [theme] 配出小组件的颜色，[content] 里从 [LocalWidgetColors] 取用。
 * 应用设成固定浅色或深色时，两套配色相同，小组件也就不随系统切换。
 */
@Composable
internal fun WidgetTheme(theme: ThemeSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val wallpaperColor = if (PlatformCapabilities.isWallpaperColorSupported) {
        Color(context.getColor(android.R.color.system_accent1_500))
    } else {
        null
    }
    val (light, dark) = theme.rememberDayNightColors(wallpaperColor)
    val colors = remember(light, dark) { WidgetColors(light, dark) }
    CompositionLocalProvider(LocalWidgetColors provides colors, content = content)
}

/** 给 [viewId] 这个 TextView 设上文字颜色 [color]。 */
internal fun RemoteViews.setTextColor(viewId: Int, color: DayNightColor, context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setColorInt(viewId, "setTextColor", color.day.toArgb(), color.night.toArgb())
    } else {
        setTextColor(viewId, color.resolve(context).toArgb())
    }
}

/** 决定桌面小组件系统预览配色的主题字段组合，用于跳过不影响小组件外观的设置变更。 */
internal fun ThemeSettings.widgetColorKey() = listOf(
    mode,
    isMonetEnabled,
    isWallpaperColorEnabled,
    seedColor,
    paletteStyle,
    effectiveColorSpec,
)
