package com.illustar0.teishucan.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.R
import com.illustar0.teishucan.domain.ColorSpec
import com.illustar0.teishucan.domain.PaletteStyle
import com.illustar0.teishucan.domain.PredictiveBackAnimation
import com.illustar0.teishucan.domain.PredictiveBackExitDirection
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.ui.theme.BlurredBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.color
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val SwatchesPerRow = 4
private val SwatchSize = 44.dp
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

/** 色块亮度高于此值时勾选标记用黑色，否则用白色。 */
private const val DarkCheckmarkMinLuminance = 0.4f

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
            BlurredBar(backdrop) { containerColor ->
                TopAppBar(
                    title = stringResource(R.string.settings_theme),
                    color = containerColor,
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = MiuixIcons.Back,
                                contentDescription = stringResource(R.string.navigate_back),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .blurSource(backdrop)
                .scrollEndHaptic()
                .overScrollVertical()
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
                title = stringResource(R.string.settings_theme_follow_system),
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
            text = stringResource(R.string.settings_theme_section_color),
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
                    text = stringResource(R.string.settings_theme_seed_color),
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
            text = stringResource(R.string.settings_theme_section_display),
            modifier = Modifier.padding(top = SectionTopPadding),
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            if (PlatformCapabilities.isShaderEffectSupported) {
                SwitchPreference(
                    title = stringResource(R.string.settings_theme_blur),
                    summary = stringResource(R.string.settings_theme_blur_summary),
                    checked = settings.isBlurEnabled,
                    onCheckedChange = { isEnabled -> onUpdate { it.copy(isBlurEnabled = isEnabled) } },
                )
            }
            SwitchPreference(
                title = stringResource(R.string.settings_theme_floating_navigation_bar),
                summary = stringResource(R.string.settings_theme_floating_navigation_bar_summary),
                checked = settings.isFloatingNavigationBarEnabled,
                onCheckedChange = { isEnabled -> onUpdate { it.copy(isFloatingNavigationBarEnabled = isEnabled) } },
            )
            if (PlatformCapabilities.isShaderEffectSupported) {
                SwitchPreference(
                    title = stringResource(R.string.settings_theme_liquid_glass),
                    summary = stringResource(R.string.settings_theme_liquid_glass_summary),
                    checked = settings.isLiquidGlassEnabled,
                    onCheckedChange = { isEnabled -> onUpdate { it.copy(isLiquidGlassEnabled = isEnabled) } },
                )
            }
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
            label = stringResource(R.string.theme_mode_light),
            isDarkScene = false,
            isSelected = !isDarkSelected,
            modifier = Modifier.weight(1f),
            onClick = {
                onSelectDark(false)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
            },
        )
        ThemeModePreviewOption(
            label = stringResource(R.string.theme_mode_dark),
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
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
private fun ColumnScope.PredictiveBackPreferences(
    settings: ThemeSettings,
    onUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    OverlayDropdownPreference(
        title = stringResource(R.string.settings_theme_predictive_back),
        items = PredictiveBackAnimation.entries.map { stringResource(it.labelRes) },
        selectedIndex = settings.predictiveBackAnimation.ordinal,
        onSelectedIndexChange = { index ->
            onUpdate { it.copy(predictiveBackAnimation = PredictiveBackAnimation.entries[index]) }
        },
    )
    AnimatedVisibility(visible = settings.predictiveBackAnimation == PredictiveBackAnimation.Scale) {
        OverlayDropdownPreference(
            title = stringResource(R.string.settings_theme_predictive_back_exit_direction),
            items = PredictiveBackExitDirection.entries.map { stringResource(it.labelRes) },
            selectedIndex = settings.predictiveBackExitDirection.ordinal,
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
        title = stringResource(R.string.settings_theme_monet),
        summary = stringResource(R.string.settings_theme_monet_summary),
        checked = settings.isMonetEnabled,
        onCheckedChange = { isEnabled -> onUpdate { it.copy(isMonetEnabled = isEnabled) } },
    )
    AnimatedVisibility(visible = settings.isMonetEnabled) {
        Column {
            if (PlatformCapabilities.isWallpaperColorSupported) {
                SwitchPreference(
                    title = stringResource(R.string.settings_theme_wallpaper_color),
                    summary = stringResource(R.string.settings_theme_wallpaper_color_summary),
                    checked = settings.isWallpaperColorEnabled,
                    onCheckedChange = { isEnabled -> onUpdate { it.copy(isWallpaperColorEnabled = isEnabled) } },
                )
            }
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_theme_palette_style),
                items = PaletteStyle.entries.map { stringResource(it.labelRes) },
                selectedIndex = settings.paletteStyle.ordinal,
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
    OverlayDropdownPreference(
        title = stringResource(R.string.settings_theme_color_spec),
        summary = if (isChoiceAvailable) null else stringResource(R.string.settings_theme_color_spec_only_2021),
        items = specs.map { stringResource(it.labelRes) },
        selectedIndex = specs.indexOf(settings.effectiveColorSpec),
        enabled = isChoiceAvailable,
        onSelectedIndexChange = { index -> onUpdate { it.copy(colorSpec = specs[index]) } },
    )
}

@Composable
private fun SeedColorPicker(
    selectedColor: SeedColor,
    onColorSelect: (SeedColor) -> Unit,
) {
    val hapticFeedback = LocalHapticFeedback.current

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        maxItemsInEachRow = SwatchesPerRow,
    ) {
        SeedColor.entries.forEach { color ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .selectable(
                        selected = color == selectedColor,
                        role = Role.RadioButton,
                        onClick = {
                            if (color != selectedColor) {
                                onColorSelect(color)
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.ToggleOn)
                            }
                        },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(SwatchSize)
                        .clip(CircleShape)
                        .background(color.color),
                    contentAlignment = Alignment.Center,
                ) {
                    if (color == selectedColor) {
                        Icon(
                            imageVector = MiuixIcons.Basic.Check,
                            contentDescription = null,
                            tint = if (color.color.luminance() > DarkCheckmarkMinLuminance) {
                                Color.Black
                            } else {
                                Color.White
                            },
                        )
                    }
                }
                Text(
                    text = stringResource(color.labelRes),
                    modifier = Modifier.padding(top = 6.dp),
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
        }
    }
}

@get:StringRes
private val SeedColor.labelRes: Int
    get() = when (this) {
        SeedColor.Blue -> R.string.seed_color_blue
        SeedColor.Green -> R.string.seed_color_green
        SeedColor.Purple -> R.string.seed_color_purple
        SeedColor.Yellow -> R.string.seed_color_yellow
        SeedColor.Orange -> R.string.seed_color_orange
        SeedColor.Pink -> R.string.seed_color_pink
        SeedColor.Teal -> R.string.seed_color_teal
        SeedColor.Red -> R.string.seed_color_red
    }

@get:StringRes
private val PaletteStyle.labelRes: Int
    get() = when (this) {
        PaletteStyle.TonalSpot -> R.string.palette_style_tonal_spot
        PaletteStyle.Neutral -> R.string.palette_style_neutral
        PaletteStyle.Vibrant -> R.string.palette_style_vibrant
        PaletteStyle.Expressive -> R.string.palette_style_expressive
        PaletteStyle.Rainbow -> R.string.palette_style_rainbow
        PaletteStyle.FruitSalad -> R.string.palette_style_fruit_salad
        PaletteStyle.Monochrome -> R.string.palette_style_monochrome
        PaletteStyle.Fidelity -> R.string.palette_style_fidelity
        PaletteStyle.Content -> R.string.palette_style_content
    }

@get:StringRes
private val ColorSpec.labelRes: Int
    get() = when (this) {
        ColorSpec.Spec2021 -> R.string.color_spec_2021
        ColorSpec.Spec2025 -> R.string.color_spec_2025
    }

@get:StringRes
private val PredictiveBackAnimation.labelRes: Int
    get() = when (this) {
        PredictiveBackAnimation.None -> R.string.predictive_back_animation_none
        PredictiveBackAnimation.Aosp -> R.string.predictive_back_animation_aosp
        PredictiveBackAnimation.Miuix -> R.string.predictive_back_animation_miuix
        PredictiveBackAnimation.Scale -> R.string.predictive_back_animation_scale
        PredictiveBackAnimation.Classic -> R.string.predictive_back_animation_classic
    }

@get:StringRes
private val PredictiveBackExitDirection.labelRes: Int
    get() = when (this) {
        PredictiveBackExitDirection.FollowGesture -> R.string.predictive_back_exit_direction_follow_gesture
        PredictiveBackExitDirection.AlwaysRight -> R.string.predictive_back_exit_direction_always_right
        PredictiveBackExitDirection.AlwaysLeft -> R.string.predictive_back_exit_direction_always_left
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
