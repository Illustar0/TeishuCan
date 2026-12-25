package com.illustar0.teishucan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.electricity_meter_close
import com.illustar0.teishucan.resources.settings_lab_hyperos_add
import com.illustar0.teishucan.resources.settings_lab_hyperos_entry_count
import com.illustar0.teishucan.resources.settings_lab_hyperos_entry_summary
import com.illustar0.teishucan.resources.settings_lab_hyperos_entry_title
import com.illustar0.teishucan.resources.settings_lab_hyperos_spec_caption
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_next
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_time
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_today
import com.illustar0.teishucan.resources.settings_lab_section_hyperos
import com.illustar0.teishucan.ui.component.SheetActionButton
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SectionTopPadding = 12.dp
private val SheetBottomPadding = 12.dp
private val StageCornerRadius = 20.dp
private val StageInnerPadding = 12.dp
private const val StageTintAlpha = 0.12f

@Composable
internal fun HyperOsWidgetEntrySection(onClick: () -> Unit) {
    Column {
        SmallTitle(
            text = stringResource(Res.string.settings_lab_section_hyperos),
            modifier = Modifier
                .padding(top = SectionTopPadding)
                .semantics { heading() },
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            ArrowPreference(
                title = stringResource(Res.string.settings_lab_hyperos_entry_title),
                summary = stringResource(Res.string.settings_lab_hyperos_entry_summary),
                endActions = {
                    Text(
                        text = stringResource(Res.string.settings_lab_hyperos_entry_count),
                        modifier = Modifier.align(Alignment.CenterVertically),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                onClick = onClick,
            )
        }
    }
}

@Composable
internal fun HyperOsWidgetBottomSheet(
    state: HyperOsLabUiState,
    onKindChange: (HyperOsWidgetKind) -> Unit,
    onInstall: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    GlassBottomSheet(
        show = state.isSheetVisible,
        backdrop = LocalOverlayBackdrop.current,
        insideMargin = BottomSheetDefaults.insideMargin,
        title = stringResource(Res.string.settings_lab_hyperos_entry_title),
        startAction = {
            SheetActionButton(
                icon = MiuixIcons.Symbol.Close1,
                contentDescription = stringResource(Res.string.electricity_meter_close),
                enabled = !state.isOpeningSettings,
                onClick = onDismissRequest,
            )
        },
        onDismissRequest = onDismissRequest,
        allowDismiss = !state.isOpeningSettings,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = SheetBottomPadding),
            verticalArrangement = Arrangement.spacedBy(CardSpacing),
        ) {
            WidgetPreviewStage(
                selectedKind = state.selectedKind,
                onKindChange = onKindChange,
            )
            Button(
                onClick = onInstall,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isOpeningSettings,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = stringResource(Res.string.settings_lab_hyperos_add),
                    style = MiuixTheme.textStyles.button,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun WidgetPreviewStage(
    selectedKind: HyperOsWidgetKind,
    onKindChange: (HyperOsWidgetKind) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val isWide = selectedKind == HyperOsWidgetKind.TodayClasses
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .squircleSurface(
                color = scheme.primary.copy(alpha = StageTintAlpha),
                cornerRadius = StageCornerRadius,
            )
            .padding(StageInnerPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TabRowWithContour(
            tabs = listOf(
                stringResource(Res.string.settings_lab_hyperos_tab_next),
                stringResource(Res.string.settings_lab_hyperos_tab_time),
                stringResource(Res.string.settings_lab_hyperos_tab_today),
            ),
            selectedTabIndex = selectedKind.ordinal,
            onTabSelected = { onKindChange(HyperOsWidgetKind.entries[it]) },
            colors = TabRowDefaults.tabRowColors(
                backgroundColor = scheme.surfaceContainer,
                contentColor = scheme.onSurfaceVariantSummary,
                selectedBackgroundColor = scheme.tertiaryContainer,
                selectedContentColor = scheme.onTertiaryContainer,
            ),
        )
        HyperOsWidgetPreviewCard(
            kind = selectedKind,
            referenceWidth = PreviewWideWidth,
        )
        Text(
            text = stringResource(Res.string.settings_lab_hyperos_spec_caption, if (isWide) "4×2" else "2×2"),
            modifier = Modifier.padding(bottom = 2.dp),
            color = scheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
            textAlign = TextAlign.Center,
        )
    }
}
