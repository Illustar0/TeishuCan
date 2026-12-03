package com.illustar0.teishucan.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.R
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.ui.theme.color
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val SwatchesPerRow = 4
private val SwatchSize = 44.dp

/** 色块亮度高于此值时勾选标记用黑色，否则用白色。 */
private const val DarkCheckmarkMinLuminance = 0.4f

@Composable
fun SeedColorPicker(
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
val SeedColor.labelRes: Int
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
