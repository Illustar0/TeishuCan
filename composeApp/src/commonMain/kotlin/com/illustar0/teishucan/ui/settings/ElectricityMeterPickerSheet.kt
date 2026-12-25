package com.illustar0.teishucan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.isLowElectricity
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.electricity_meter_close
import com.illustar0.teishucan.resources.electricity_meter_empty
import com.illustar0.teishucan.resources.electricity_meter_kilowatt_hours
import com.illustar0.teishucan.resources.electricity_widget_picker_empty_hint
import com.illustar0.teishucan.resources.electricity_widget_picker_manage_meters
import com.illustar0.teishucan.resources.electricity_widget_picker_open_app
import com.illustar0.teishucan.resources.electricity_widget_picker_title
import com.illustar0.teishucan.resources.home_login_summary
import com.illustar0.teishucan.resources.home_login_title
import com.illustar0.teishucan.resources.home_not_fetched
import com.illustar0.teishucan.ui.component.SheetActionButton
import com.illustar0.teishucan.ui.component.formatKilowattHours
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SheetBottomPadding = 12.dp
private val MaxPickerListHeight = 320.dp
private val EmptyPromptVerticalPadding = 20.dp
private val EmptyPromptHorizontalPadding = 16.dp
private val EmptyHintTopPadding = 6.dp

internal fun resolveSelectedMeterId(
    meters: List<MeterReading>,
    requestedMeterId: String?,
): String? = requestedMeterId?.takeIf { id -> meters.any { it.meter.id == id } }
    ?: meters.firstOrNull()?.meter?.id

@Composable
fun ElectricityMeterPickerSheet(
    show: Boolean,
    meters: List<MeterReading>,
    selectedMeterId: String?,
    confirmButtonText: String,
    onSelectMeter: (String) -> Unit,
    onConfirm: () -> Unit,
    onOpenElectricitySettings: () -> Unit,
    onDismissRequest: () -> Unit,
    isSignedOut: Boolean = false,
    isSubmitting: Boolean = false,
    signedOutActionText: String = stringResource(Res.string.electricity_widget_picker_open_app),
    onDismissFinished: () -> Unit = {},
) {
    val effectiveSelectedId = resolveSelectedMeterId(meters, selectedMeterId)

    GlassBottomSheet(
        show = show,
        backdrop = LocalOverlayBackdrop.current,
        insideMargin = BottomSheetDefaults.insideMargin,
        title = stringResource(Res.string.electricity_widget_picker_title),
        startAction = {
            SheetActionButton(
                icon = MiuixIcons.Symbol.Close1,
                contentDescription = stringResource(Res.string.electricity_meter_close),
                enabled = !isSubmitting,
                onClick = onDismissRequest,
            )
        },
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        allowDismiss = !isSubmitting,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = SheetBottomPadding),
            verticalArrangement = Arrangement.spacedBy(CardSpacing),
        ) {
            when {
                isSignedOut -> PickerNoticeState(
                    title = stringResource(Res.string.home_login_title),
                    summary = stringResource(Res.string.home_login_summary),
                    actionLabel = signedOutActionText,
                    onAction = onOpenElectricitySettings,
                )
                meters.isEmpty() -> PickerNoticeState(
                    title = stringResource(Res.string.electricity_meter_empty),
                    summary = stringResource(Res.string.electricity_widget_picker_empty_hint),
                    actionLabel = stringResource(Res.string.electricity_widget_picker_manage_meters),
                    onAction = onOpenElectricitySettings,
                )
                else -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = MaxPickerListHeight),
                            overscrollEffect = null,
                        ) {
                            items(meters, key = { it.meter.id }) { (meter, kilowattHours) ->
                                RadioButtonPreference(
                                    title = meter.name,
                                    selected = meter.id == effectiveSelectedId,
                                    onClick = { onSelectMeter(meter.id) },
                                    summary = meter.location.path,
                                    endActions = { PickerReadingLabel(kilowattHours = kilowattHours) },
                                    enabled = !isSubmitting,
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = effectiveSelectedId != null && !isSubmitting,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(
                            text = confirmButtonText,
                            style = MiuixTheme.textStyles.button,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerNoticeState(
    title: String,
    summary: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CardSpacing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EmptyPromptHorizontalPadding, vertical = EmptyPromptVerticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = summary,
                modifier = Modifier.padding(top = EmptyHintTopPadding),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
        Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(
                text = actionLabel,
                style = MiuixTheme.textStyles.button,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PickerReadingLabel(kilowattHours: Double?) {
    if (kilowattHours == null) {
        Text(
            text = stringResource(Res.string.home_not_fetched),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
    } else {
        val color = if (isLowElectricity(kilowattHours)) {
            MiuixTheme.colorScheme.error
        } else {
            MiuixTheme.colorScheme.onSurface
        }
        Text(
            text = stringResource(Res.string.electricity_meter_kilowatt_hours, formatKilowattHours(kilowattHours)),
            style = MiuixTheme.textStyles.headline2,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
        )
    }
}
