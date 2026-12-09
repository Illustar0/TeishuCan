package com.illustar0.teishucan.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.ColorSpec
import com.illustar0.teishucan.domain.NavigationBarStyle
import com.illustar0.teishucan.domain.PaletteStyle
import com.illustar0.teishucan.domain.PredictiveBackAnimation
import com.illustar0.teishucan.domain.PredictiveBackExitDirection
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.color_spec_2021
import com.illustar0.teishucan.resources.color_spec_2025
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.navigation_bar_style_classic
import com.illustar0.teishucan.resources.navigation_bar_style_glass
import com.illustar0.teishucan.resources.navigation_bar_style_liquid_glass
import com.illustar0.teishucan.resources.palette_style_content
import com.illustar0.teishucan.resources.palette_style_expressive
import com.illustar0.teishucan.resources.palette_style_fidelity
import com.illustar0.teishucan.resources.palette_style_fruit_salad
import com.illustar0.teishucan.resources.palette_style_monochrome
import com.illustar0.teishucan.resources.palette_style_neutral
import com.illustar0.teishucan.resources.palette_style_rainbow
import com.illustar0.teishucan.resources.palette_style_tonal_spot
import com.illustar0.teishucan.resources.palette_style_vibrant
import com.illustar0.teishucan.resources.predictive_back_animation_aosp
import com.illustar0.teishucan.resources.predictive_back_animation_classic
import com.illustar0.teishucan.resources.predictive_back_animation_miuix
import com.illustar0.teishucan.resources.predictive_back_animation_none
import com.illustar0.teishucan.resources.predictive_back_animation_scale
import com.illustar0.teishucan.resources.predictive_back_exit_direction_always_left
import com.illustar0.teishucan.resources.predictive_back_exit_direction_always_right
import com.illustar0.teishucan.resources.predictive_back_exit_direction_follow_gesture
import com.illustar0.teishucan.resources.settings_theme
import com.illustar0.teishucan.resources.settings_theme_blur
import com.illustar0.teishucan.resources.settings_theme_blur_summary
import com.illustar0.teishucan.resources.settings_theme_color_spec
import com.illustar0.teishucan.resources.settings_theme_color_spec_only_2021
import com.illustar0.teishucan.resources.settings_theme_follow_system
import com.illustar0.teishucan.resources.settings_theme_monet
import com.illustar0.teishucan.resources.settings_theme_monet_summary
import com.illustar0.teishucan.resources.settings_theme_navigation_bar_style
import com.illustar0.teishucan.resources.settings_theme_palette_style
import com.illustar0.teishucan.resources.settings_theme_predictive_back
import com.illustar0.teishucan.resources.settings_theme_predictive_back_exit_direction
import com.illustar0.teishucan.resources.settings_theme_section_color
import com.illustar0.teishucan.resources.settings_theme_section_display
import com.illustar0.teishucan.resources.settings_theme_seed_color
import com.illustar0.teishucan.resources.settings_theme_wallpaper_color
import com.illustar0.teishucan.resources.settings_theme_wallpaper_color_summary
import com.illustar0.teishucan.resources.theme_mode_dark
import com.illustar0.teishucan.resources.theme_mode_light
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.component.SeedColorPicker
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val SectionTopPadding = 12.dp
private val PreviewCardHeight = 112.dp
private val PreviewFrameRadius = 22.dp
private val PreviewCanvasRadius = 16.dp
private val PreviewMiniCardRadius = 9.dp
private val PreviewBorderWidth = 2.5.dp
private val PreviewGridGap = 10.dp
private const val LinePrimaryFraction = 0.68f
private const val LineSecondaryFraction = 0.44f
private const val LineAltPrimaryFraction = 0.52f
private const val LineAltSecondaryFraction = 0.74f

private val LightSceneGradient = listOf(Color(0xFF3C6EFF), Color(0xFF55B9FA))
private val DarkSceneGradient = listOf(Color(0xFF172554), Color(0xFF1E3A8A))
private val LightMiniCardColor = Color(0xDBFFFFFF)
private val DarkMiniCardColor = Color(0xC7141418)
private val LightPrimaryLineColor = Color(0xA6285ABC)
private val LightSecondaryLineColor = Color(0x59285ABC)
private val DarkPrimaryLineColor = Color(0xB8FFFFFF)
private val DarkSecondaryLineColor = Color(0x5CFFFFFF)

@Composable
fun ThemeSettingsPage(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.settings_theme),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                            contentDescription = stringResource(Res.string.navigate_back),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .blurSource(backdrop)
                .scrollEndHaptic()
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item(key = "theme") {
                ThemeSettingsContent(settings = settings, onUpdate = onUpdate)
            }
        }
    }
}

@Composable
private fun ThemeSettingsContent(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    val isSystemDark = isSystemInDarkTheme()
    val isDarkPreviewSelected = settings.mode.isDark(isSystemDark)

    Column(modifier = Modifier.padding(bottom = CardSpacing)) {
        ThemeModePreviewSelector(
            isDarkSelected = isDarkPreviewSelected,
            onSelectDark = { selectDark ->
                val targetMode = if (selectDark) ThemeMode.Dark else ThemeMode.Light
                onUpdate { it.copy(mode = targetMode) }
            },
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            SwitchPreference(
                title = stringResource(Res.string.settings_theme_follow_system),
                checked = settings.mode == ThemeMode.System,
                onCheckedChange = { followSystem ->
                    val nextMode = when {
                        followSystem -> ThemeMode.System
                        isSystemDark -> ThemeMode.Dark
                        else -> ThemeMode.Light
                    }
                    onUpdate { it.copy(mode = nextMode) }
                },
            )
        }

        SmallTitle(
            text = stringResource(Res.string.settings_theme_section_color),
            modifier = Modifier.padding(top = SectionTopPadding),
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            MonetPreferences(settings = settings, onUpdate = onUpdate)
        }

        AnimatedVisibility(
            visible = settings.isMonetEnabled &&
                !settings.usesWallpaperColor(PlatformCapabilities.isWallpaperColorSupported),
        ) {
            Column {
                SmallTitle(
                    text = stringResource(Res.string.settings_theme_seed_color),
                    modifier = Modifier.padding(top = SectionTopPadding),
                )
                Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
                    SeedColorPicker(
                        selectedColor = settings.seedColor,
                        onColorSelect = { color -> onUpdate { it.copy(seedColor = color) } },
                    )
                }
            }
        }

        SmallTitle(
            text = stringResource(Res.string.settings_theme_section_display),
            modifier = Modifier.padding(top = SectionTopPadding),
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            if (PlatformCapabilities.isShaderEffectSupported) {
                SwitchPreference(
                    title = stringResource(Res.string.settings_theme_blur),
                    summary = stringResource(Res.string.settings_theme_blur_summary),
                    checked = settings.isBlurEnabled,
                    onCheckedChange = { isEnabled -> onUpdate { it.copy(isBlurEnabled = isEnabled) } },
                )
            }
            NavigationBarStylePreference(settings = settings, onUpdate = onUpdate)
            if (PlatformCapabilities.isPredictiveBackSupported) {
                PredictiveBackPreferences(settings = settings, onUpdate = onUpdate)
            }
        }
    }
}

@Composable
private fun ThemeModePreviewSelector(
    isDarkSelected: Boolean,
    onSelectDark: (Boolean) -> Unit,
) {
    val hapticFeedback = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CardSpacing, end = CardSpacing, top = 6.dp, bottom = 10.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(PreviewGridGap),
    ) {
        ThemeModePreviewOption(
            label = stringResource(Res.string.theme_mode_light),
            isDarkScene = false,
            isSelected = !isDarkSelected,
            modifier = Modifier.weight(1f),
            onClick = {
                onSelectDark(false)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
            },
        )
        ThemeModePreviewOption(
            label = stringResource(Res.string.theme_mode_dark),
            isDarkScene = true,
            isSelected = isDarkSelected,
            modifier = Modifier.weight(1f),
            onClick = {
                onSelectDark(true)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
            },
        )
    }
}

@Composable
private fun ThemeModePreviewOption(
    label: String,
    isDarkScene: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frameShape = RoundedCornerShape(PreviewFrameRadius)
    val borderColor = if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent
    val sceneColors = if (isDarkScene) DarkSceneGradient else LightSceneGradient
    val miniCardColor = if (isDarkScene) DarkMiniCardColor else LightMiniCardColor
    val primaryLineColor = if (isDarkScene) DarkPrimaryLineColor else LightPrimaryLineColor
    val secondaryLineColor = if (isDarkScene) DarkSecondaryLineColor else LightSecondaryLineColor

    Column(
        modifier = modifier
            .clip(frameShape)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = PreviewBorderWidth, color = borderColor, shape = frameShape)
                .padding(5.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PreviewCardHeight)
                    .clip(RoundedCornerShape(PreviewCanvasRadius))
                    .background(Brush.linearGradient(sceneColors))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                PreviewMiniCard(
                    containerColor = miniCardColor,
                    primaryColor = primaryLineColor,
                    secondaryColor = secondaryLineColor,
                    primaryWidthFraction = LinePrimaryFraction,
                    secondaryWidthFraction = LineSecondaryFraction,
                )
                PreviewMiniCard(
                    containerColor = miniCardColor,
                    primaryColor = primaryLineColor,
                    secondaryColor = secondaryLineColor,
                    primaryWidthFraction = LineAltPrimaryFraction,
                    secondaryWidthFraction = LineAltSecondaryFraction,
                )
            }
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceSecondary
            },
        )
    }
}

@Composable
private fun PreviewMiniCard(
    containerColor: Color,
    primaryColor: Color,
    secondaryColor: Color,
    primaryWidthFraction: Float,
    secondaryWidthFraction: Float,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PreviewMiniCardRadius))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(primaryWidthFraction)
                .height(5.dp)
                .clip(CircleShape)
                .background(primaryColor),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(secondaryWidthFraction)
                .height(4.dp)
                .clip(CircleShape)
                .background(secondaryColor),
        )
    }
}

@Composable
private fun NavigationBarStylePreference(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    val isShaderEffectSupported = PlatformCapabilities.isShaderEffectSupported
    val styles = if (isShaderEffectSupported) {
        NavigationBarStyle.entries
    } else {
        NavigationBarStyle.entries - NavigationBarStyle.LiquidGlass
    }
    GlassDropdownPreference(
        title = stringResource(Res.string.settings_theme_navigation_bar_style),
        items = styles.map { stringResource(it.labelRes) },
        selectedIndex = styles.indexOf(settings.effectiveNavigationBarStyle(isShaderEffectSupported)),
        backdrop = LocalOverlayBackdrop.current,
        onSelectedIndexChange = { index -> onUpdate { it.copy(navigationBarStyle = styles[index]) } },
    )
}

@Composable
private fun ColumnScope.PredictiveBackPreferences(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    val overlayBackdrop = LocalOverlayBackdrop.current
    GlassDropdownPreference(
        title = stringResource(Res.string.settings_theme_predictive_back),
        items = PredictiveBackAnimation.entries.map { stringResource(it.labelRes) },
        selectedIndex = settings.predictiveBackAnimation.ordinal,
        backdrop = overlayBackdrop,
        onSelectedIndexChange = { index ->
            onUpdate { it.copy(predictiveBackAnimation = PredictiveBackAnimation.entries[index]) }
        },
    )
    AnimatedVisibility(visible = settings.predictiveBackAnimation == PredictiveBackAnimation.Scale) {
        GlassDropdownPreference(
            title = stringResource(Res.string.settings_theme_predictive_back_exit_direction),
            items = PredictiveBackExitDirection.entries.map { stringResource(it.labelRes) },
            selectedIndex = settings.predictiveBackExitDirection.ordinal,
            backdrop = overlayBackdrop,
            onSelectedIndexChange = { index ->
                onUpdate { it.copy(predictiveBackExitDirection = PredictiveBackExitDirection.entries[index]) }
            },
        )
    }
}

@Composable
private fun ColumnScope.MonetPreferences(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    SwitchPreference(
        title = stringResource(Res.string.settings_theme_monet),
        summary = stringResource(Res.string.settings_theme_monet_summary),
        checked = settings.isMonetEnabled,
        onCheckedChange = { isEnabled -> onUpdate { it.copy(isMonetEnabled = isEnabled) } },
    )
    AnimatedVisibility(visible = settings.isMonetEnabled) {
        Column {
            if (PlatformCapabilities.isWallpaperColorSupported) {
                SwitchPreference(
                    title = stringResource(Res.string.settings_theme_wallpaper_color),
                    summary = stringResource(Res.string.settings_theme_wallpaper_color_summary),
                    checked = settings.isWallpaperColorEnabled,
                    onCheckedChange = { isEnabled -> onUpdate { it.copy(isWallpaperColorEnabled = isEnabled) } },
                )
            }
            GlassDropdownPreference(
                title = stringResource(Res.string.settings_theme_palette_style),
                items = PaletteStyle.entries.map { stringResource(it.labelRes) },
                selectedIndex = settings.paletteStyle.ordinal,
                backdrop = LocalOverlayBackdrop.current,
                onSelectedIndexChange = { index ->
                    onUpdate { it.copy(paletteStyle = PaletteStyle.entries[index]) }
                },
            )
            ColorSpecPreference(settings = settings, onUpdate = onUpdate)
        }
    }
}

@Composable
private fun ColorSpecPreference(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    val isChoiceAvailable = settings.paletteStyle.supportsSpec2025
    val specs = if (isChoiceAvailable) ColorSpec.entries else listOf(ColorSpec.Spec2021)
    GlassDropdownPreference(
        title = stringResource(Res.string.settings_theme_color_spec),
        summary = if (isChoiceAvailable) null else stringResource(Res.string.settings_theme_color_spec_only_2021),
        items = specs.map { stringResource(it.labelRes) },
        selectedIndex = specs.indexOf(settings.effectiveColorSpec),
        backdrop = LocalOverlayBackdrop.current,
        enabled = isChoiceAvailable,
        onSelectedIndexChange = { index -> onUpdate { it.copy(colorSpec = specs[index]) } },
    )
}

private val PaletteStyle.labelRes: StringResource
    get() = when (this) {
        PaletteStyle.TonalSpot -> Res.string.palette_style_tonal_spot
        PaletteStyle.Neutral -> Res.string.palette_style_neutral
        PaletteStyle.Vibrant -> Res.string.palette_style_vibrant
        PaletteStyle.Expressive -> Res.string.palette_style_expressive
        PaletteStyle.Rainbow -> Res.string.palette_style_rainbow
        PaletteStyle.FruitSalad -> Res.string.palette_style_fruit_salad
        PaletteStyle.Monochrome -> Res.string.palette_style_monochrome
        PaletteStyle.Fidelity -> Res.string.palette_style_fidelity
        PaletteStyle.Content -> Res.string.palette_style_content
    }

private val ColorSpec.labelRes: StringResource
    get() = when (this) {
        ColorSpec.Spec2021 -> Res.string.color_spec_2021
        ColorSpec.Spec2025 -> Res.string.color_spec_2025
    }

private val NavigationBarStyle.labelRes: StringResource
    get() = when (this) {
        NavigationBarStyle.Glass -> Res.string.navigation_bar_style_glass
        NavigationBarStyle.Classic -> Res.string.navigation_bar_style_classic
        NavigationBarStyle.LiquidGlass -> Res.string.navigation_bar_style_liquid_glass
    }

private val PredictiveBackAnimation.labelRes: StringResource
    get() = when (this) {
        PredictiveBackAnimation.None -> Res.string.predictive_back_animation_none
        PredictiveBackAnimation.Aosp -> Res.string.predictive_back_animation_aosp
        PredictiveBackAnimation.Miuix -> Res.string.predictive_back_animation_miuix
        PredictiveBackAnimation.Scale -> Res.string.predictive_back_animation_scale
        PredictiveBackAnimation.Classic -> Res.string.predictive_back_animation_classic
    }

private val PredictiveBackExitDirection.labelRes: StringResource
    get() = when (this) {
        PredictiveBackExitDirection.FollowGesture -> Res.string.predictive_back_exit_direction_follow_gesture
        PredictiveBackExitDirection.AlwaysRight -> Res.string.predictive_back_exit_direction_always_right
        PredictiveBackExitDirection.AlwaysLeft -> Res.string.predictive_back_exit_direction_always_left
    }

@Preview(showBackground = true)
@Composable
private fun ThemeSettingsPagePreview() {
    val settings = ThemeSettings(
        isMonetEnabled = true,
        isWallpaperColorEnabled = false,
        isBlurEnabled = false,
    )
    TeishuCanTheme(settings = settings, isDark = false) {
        ThemeSettingsPage(
            settings = settings,
            onUpdate = {},
            onBack = {},
        )
    }
}
