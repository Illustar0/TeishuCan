package com.illustar0.teishucan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.destination_timetable
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.settings_lab_hyperos_add
import com.illustar0.teishucan.resources.settings_lab_hyperos_add_short
import com.illustar0.teishucan.resources.settings_lab_hyperos_failed
import com.illustar0.teishucan.resources.settings_lab_hyperos_page_title
import com.illustar0.teishucan.resources.settings_lab_hyperos_section_electricity
import com.illustar0.teishucan.resources.settings_lab_hyperos_sent
import com.illustar0.teishucan.resources.settings_lab_hyperos_size_electricity
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_campus_card
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_electricity
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_next
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_time
import com.illustar0.teishucan.resources.settings_lab_hyperos_tab_today
import com.illustar0.teishucan.resources.settings_lab_hyperos_unsupported
import com.illustar0.teishucan.resources.settings_login
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val SectionTopPadding = 12.dp
private val TilePadding = 12.dp
private val TileStageCornerRadius = 16.dp
private val TileStagePadding = 12.dp
private val TileFooterTopPadding = 10.dp
private val TileSubtitleTopPadding = 2.dp
private val AddPillCornerRadius = 16.dp
private val AddPillMinHeight = 32.dp
private val AddPillStartSpacing = 8.dp
private val AddPillPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
private const val TileStageTintAlpha = 0.08f
private const val SizeLabelSquare = "2×2"
private const val SizeLabelWide = "4×2"

@Composable
fun HyperOsWidgetsRoute(
    onBack: () -> Unit,
    onOpenElectricitySettings: () -> Unit = {},
) {
    val viewModel = metroViewModel<HyperOsWidgetsViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val sent = stringResource(Res.string.settings_lab_hyperos_sent)
    val unsupported = stringResource(Res.string.settings_lab_hyperos_unsupported)
    val failed = stringResource(Res.string.settings_lab_hyperos_failed)
    LaunchedEffect(viewModel, sent, unsupported, failed) {
        viewModel.feedback.collect { event ->
            val message = when (event) {
                HyperOsWidgetFeedback.Sent -> sent
                HyperOsWidgetFeedback.Unsupported -> unsupported
                HyperOsWidgetFeedback.Failed -> failed
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    HyperOsWidgetsPage(
        onBack = onBack,
        state = state,
        onInstallWidget = viewModel::requestInstall,
        onSelectMeter = viewModel::selectMeter,
        onConfirmElectricityInstall = viewModel::confirmElectricityInstall,
        onDismissMeterPicker = viewModel::dismissMeterPicker,
        onOpenElectricitySettings = {
            viewModel.dismissMeterPicker()
            onOpenElectricitySettings()
        },
        onConfirmPermissionSettings = viewModel::confirmPermissionSettings,
        onDismissPermissionDialog = viewModel::dismissPermissionDialog,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun HyperOsWidgetsPage(
    onBack: () -> Unit,
    state: HyperOsWidgetsUiState = HyperOsWidgetsUiState(),
    onInstallWidget: (HyperOsWidgetKind) -> Unit = {},
    onSelectMeter: (String) -> Unit = {},
    onConfirmElectricityInstall: () -> Unit = {},
    onDismissMeterPicker: () -> Unit = {},
    onOpenElectricitySettings: () -> Unit = {},
    onConfirmPermissionSettings: () -> Unit = {},
    onDismissPermissionDialog: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()
    val isActionEnabled = !state.isSubmitting

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.settings_lab_hyperos_page_title),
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .blurSource(backdrop)
                .scrollEndHaptic()
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = innerPadding + PaddingValues(bottom = CardSpacing),
            overscrollEffect = null,
        ) {
            item(key = "timetable_header") {
                SmallTitle(
                    text = stringResource(Res.string.destination_timetable),
                    modifier = Modifier
                        .padding(top = SectionTopPadding)
                        .semantics { heading() },
                )
            }
            item(key = "next_class_pair") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CardSpacing),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing),
                ) {
                    HyperOsWidgetTile(
                        kind = HyperOsWidgetKind.NextClass,
                        title = stringResource(Res.string.settings_lab_hyperos_tab_next),
                        sizeLabel = SizeLabelSquare,
                        isActionEnabled = isActionEnabled,
                        onInstall = { onInstallWidget(HyperOsWidgetKind.NextClass) },
                        modifier = Modifier.weight(1f),
                    )
                    HyperOsWidgetTile(
                        kind = HyperOsWidgetKind.NextClassTime,
                        title = stringResource(Res.string.settings_lab_hyperos_tab_time),
                        sizeLabel = SizeLabelSquare,
                        isActionEnabled = isActionEnabled,
                        onInstall = { onInstallWidget(HyperOsWidgetKind.NextClassTime) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item(key = "today_classes") {
                HyperOsWidgetTile(
                    kind = HyperOsWidgetKind.TodayClasses,
                    title = stringResource(Res.string.settings_lab_hyperos_tab_today),
                    sizeLabel = SizeLabelWide,
                    isActionEnabled = isActionEnabled,
                    onInstall = { onInstallWidget(HyperOsWidgetKind.TodayClasses) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = CardSpacing, end = CardSpacing, top = CardSpacing),
                )
            }
            item(key = "electricity_header") {
                SmallTitle(
                    text = stringResource(Res.string.settings_lab_hyperos_section_electricity),
                    modifier = Modifier
                        .padding(top = SectionTopPadding)
                        .semantics { heading() },
                )
            }
            item(key = "electricity_pair") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CardSpacing),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing),
                ) {
                    HyperOsWidgetTile(
                        kind = HyperOsWidgetKind.Electricity,
                        title = stringResource(Res.string.settings_lab_hyperos_tab_electricity),
                        sizeLabel = stringResource(Res.string.settings_lab_hyperos_size_electricity),
                        isActionEnabled = isActionEnabled,
                        onInstall = { onInstallWidget(HyperOsWidgetKind.Electricity) },
                        modifier = Modifier.weight(1f),
                    )
                    HyperOsWidgetTile(
                        kind = HyperOsWidgetKind.CampusCard,
                        title = stringResource(Res.string.settings_lab_hyperos_tab_campus_card),
                        sizeLabel = SizeLabelSquare,
                        isActionEnabled = isActionEnabled,
                        onInstall = { onInstallWidget(HyperOsWidgetKind.CampusCard) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        ElectricityMeterPickerSheet(
            show = state.shouldShowMeterPickerSheet,
            meters = state.meters.orEmpty(),
            selectedMeterId = state.selectedMeterId,
            confirmButtonText = stringResource(Res.string.settings_lab_hyperos_add),
            onSelectMeter = onSelectMeter,
            onConfirm = onConfirmElectricityInstall,
            onOpenElectricitySettings = onOpenElectricitySettings,
            onDismissRequest = onDismissMeterPicker,
            isSignedOut = state.isSignedOut,
            isSubmitting = state.isSubmitting,
            signedOutActionText = stringResource(Res.string.settings_login),
        )
        HyperOsPermissionDialog(
            show = state.isPermissionDialogVisible,
            onConfirm = onConfirmPermissionSettings,
            onDismissRequest = onDismissPermissionDialog,
        )
    }
}

@Composable
private fun HyperOsWidgetTile(
    kind: HyperOsWidgetKind,
    title: String,
    sizeLabel: String,
    isActionEnabled: Boolean,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    Card(
        modifier = modifier,
        insideMargin = PaddingValues(TilePadding),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .squircleSurface(
                    color = scheme.primary.copy(alpha = TileStageTintAlpha),
                    cornerRadius = TileStageCornerRadius,
                )
                .padding(TileStagePadding),
            contentAlignment = Alignment.Center,
        ) {
            HyperOsWidgetPreviewCard(kind = kind)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TileFooterTopPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sizeLabel,
                    modifier = Modifier.padding(top = TileSubtitleTopPadding),
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
            TextButton(
                text = stringResource(Res.string.settings_lab_hyperos_add_short),
                onClick = onInstall,
                modifier = Modifier.padding(start = AddPillStartSpacing),
                enabled = isActionEnabled,
                cornerRadius = AddPillCornerRadius,
                minWidth = 0.dp,
                minHeight = AddPillMinHeight,
                colors = ButtonDefaults.textButtonColors(
                    color = scheme.tertiaryContainer,
                    textColor = scheme.onTertiaryContainer,
                ),
                insideMargin = AddPillPadding,
                textStyle = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HyperOsWidgetsPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        HyperOsWidgetsPage(onBack = {})
    }
}
