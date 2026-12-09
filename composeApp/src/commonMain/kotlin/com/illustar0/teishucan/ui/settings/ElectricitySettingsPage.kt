package com.illustar0.teishucan.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.ElectricityMeter
import com.illustar0.teishucan.domain.MeterLocation
import com.illustar0.teishucan.domain.MeterOption
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.electricity_meter_add
import com.illustar0.teishucan.resources.electricity_meter_empty
import com.illustar0.teishucan.resources.electricity_meter_empty_hint
import com.illustar0.teishucan.resources.electricity_meter_kilowatt_hours
import com.illustar0.teishucan.resources.home_not_fetched
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.settings_electricity
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.component.RefreshContainer
import com.illustar0.teishucan.ui.component.TopBarRefreshButton
import com.illustar0.teishucan.ui.component.formatKilowattHours
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import com.illustar0.zzu.Decimal
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun ElectricitySettingsPage(
    meters: List<MeterReading>?,
    campusCardBalanceYuan: Decimal?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    editor: MeterEditorState?,
    onOpenEditor: (ElectricityMeter?) -> Unit,
    onDismissEditor: () -> Unit,
    onSaveMeter: () -> Unit,
    onDeleteMeter: () -> Unit,
    onSubmitRecharge: () -> Unit,
    onLoadMeterOptions: (List<MeterOption>) -> Unit,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.settings_electricity),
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
                    if (!PlatformCapabilities.isPullToRefreshSupported) {
                        TopBarRefreshButton(isRefreshing = isRefreshing, onRefresh = onRefresh)
                    }
                },
                actions = {
                    GlassIconButton(onClick = { onOpenEditor(null) }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            contentDescription = stringResource(Res.string.electricity_meter_add),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        RefreshContainer(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            scrollBehavior = scrollBehavior,
            contentPadding = innerPadding,
            modifier = Modifier.fillMaxSize().blurSource(backdrop),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = innerPadding,
                overscrollEffect = null,
            ) {
                item(key = "meters") {
                    when {
                        meters == null -> Unit
                        meters.isEmpty() -> MeterListEmptyState()
                        else -> Card(
                            modifier = Modifier.padding(start = CardSpacing, end = CardSpacing, top = CardSpacing),
                        ) {
                            meters.forEach { (meter, kilowattHours) ->
                                ArrowPreference(
                                    title = meter.name,
                                    summary = meter.location.path,
                                    endActions = { MeterReadingText(kilowattHours = kilowattHours) },
                                    onClick = { onOpenEditor(meter) },
                                )
                            }
                        }
                    }
                }
            }
        }
        MeterEditorSheet(
            editor = editor,
            meters = meters,
            campusCardBalanceYuan = campusCardBalanceYuan,
            onLoadOptions = onLoadMeterOptions,
            onSave = onSaveMeter,
            onDelete = onDeleteMeter,
            onSubmitRecharge = onSubmitRecharge,
            onDismissRequest = onDismissEditor,
        )
    }
}

@Composable
private fun MeterListEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.electricity_meter_empty),
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = stringResource(Res.string.electricity_meter_empty_hint),
            modifier = Modifier.padding(top = 6.dp),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
fun MeterReadingText(kilowattHours: Double?) {
    if (kilowattHours == null) {
        Text(
            text = stringResource(Res.string.home_not_fetched),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    } else {
        Text(
            text = stringResource(Res.string.electricity_meter_kilowatt_hours, formatKilowattHours(kilowattHours)),
            style = MiuixTheme.textStyles.headline2,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ElectricitySettingsPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        ElectricitySettingsPage(
            meters = listOf(
                MeterReading(
                    ElectricityMeter("1", "Air conditioning", MeterLocation("a", "Campus / A / 3 / 301")),
                    42.5,
                ),
                MeterReading(ElectricityMeter("2", "Lighting", MeterLocation("b", "Campus / A / 3 / 302")), 123.45),
            ),
            campusCardBalanceYuan = Decimal.parse("56.78"),
            isRefreshing = false,
            onRefresh = {},
            editor = null,
            onOpenEditor = {},
            onDismissEditor = {},
            onSaveMeter = {},
            onDeleteMeter = {},
            onSubmitRecharge = {},
            onLoadMeterOptions = {},
            snackbarHostState = SnackbarHostState(),
            onBack = {},
        )
    }
}
