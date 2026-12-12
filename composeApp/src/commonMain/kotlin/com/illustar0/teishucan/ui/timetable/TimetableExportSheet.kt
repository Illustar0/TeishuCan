package com.illustar0.teishucan.ui.timetable

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableExportReminder
import com.illustar0.teishucan.domain.TimetableExportSettings
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.destination_timetable
import com.illustar0.teishucan.resources.electricity_meter_close
import com.illustar0.teishucan.resources.electricity_meter_save
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.settings_class_reminder_permissions_section
import com.illustar0.teishucan.resources.timetable_export_calendar_color
import com.illustar0.teishucan.resources.timetable_export_calendar_import_button
import com.illustar0.teishucan.resources.timetable_export_calendar_name
import com.illustar0.teishucan.resources.timetable_export_calendar_update_button
import com.illustar0.teishucan.resources.timetable_export_custom_calendar
import com.illustar0.teishucan.resources.timetable_export_custom_calendar_settings
import com.illustar0.teishucan.resources.timetable_export_custom_calendar_summary
import com.illustar0.teishucan.resources.timetable_export_ics_button
import com.illustar0.teishucan.resources.timetable_export_local_account_summary
import com.illustar0.teishucan.resources.timetable_export_only_pinned
import com.illustar0.teishucan.resources.timetable_export_outdated_summary
import com.illustar0.teishucan.resources.timetable_export_outdated_title
import com.illustar0.teishucan.resources.timetable_export_permission_summary
import com.illustar0.teishucan.resources.timetable_export_permission_title
import com.illustar0.teishucan.resources.timetable_export_pick_device_calendar
import com.illustar0.teishucan.resources.timetable_export_reminder
import com.illustar0.teishucan.resources.timetable_export_reminder_minutes
import com.illustar0.teishucan.resources.timetable_export_reminder_none
import com.illustar0.teishucan.resources.timetable_export_remove_button
import com.illustar0.teishucan.resources.timetable_export_remove_confirm_action
import com.illustar0.teishucan.resources.timetable_export_remove_confirm_summary
import com.illustar0.teishucan.resources.timetable_export_remove_confirm_title
import com.illustar0.teishucan.resources.timetable_export_scope_summary
import com.illustar0.teishucan.resources.timetable_export_synced_summary
import com.illustar0.teishucan.resources.timetable_export_target_calendar
import com.illustar0.teishucan.resources.timetable_export_title
import com.illustar0.teishucan.ui.component.DestructiveConfirmDialog
import com.illustar0.teishucan.ui.component.SeedColorPicker
import com.illustar0.teishucan.ui.component.SheetActionButton
import com.illustar0.teishucan.ui.component.SheetPageBackHandler
import com.illustar0.teishucan.ui.component.pageSlide
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.component.sheetContentMaxHeight
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.color
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

private val SheetSectionMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
private val ColorDotSize = 10.dp
private val ColorDotSpacing = 6.dp

/** 按从外层到内层的层级顺序声明，供 [pageSlide] 根据 `ordinal` 判断前进或返回方向。 */
internal enum class ExportSheetPage { Main, CustomCalendar }

@Immutable
data class TimetableExportUiState(
    val isSheetOpen: Boolean = false,
    val isSystemCalendarSupported: Boolean = true,
    val settings: TimetableExportSettings = TimetableExportSettings(),
    val deviceCalendars: List<DeviceCalendar> = emptyList(),
    val syncedStatus: SyncedCalendarStatus? = null,
    val isSyncOutdated: Boolean = false,
    val exportedLessonCount: Int? = null,
    val hasCalendarPermission: Boolean = false,
    val isPermissionDenied: Boolean = false,
    val isBusy: Boolean = false,
)

@Stable
internal class TimetableExportSheetState(
    initialCustomName: String,
    initialColor: SeedColor,
) {
    var page by mutableStateOf(ExportSheetPage.Main)
    val customName = TextFieldState(initialCustomName)
    var customColor by mutableStateOf(initialColor)

    val canSaveCustomCalendar: Boolean
        get() = customName.text.isNotBlank()

    fun openCustomCalendar(currentName: String, currentColor: SeedColor) {
        customName.edit { replace(0, length, currentName) }
        customColor = currentColor
        page = ExportSheetPage.CustomCalendar
    }
}

@Immutable
data class TimetableExportSheetCallbacks(
    val onOpenSheet: () -> Unit = {},
    val onTargetCalendarSelect: (String?) -> Unit = {},
    val onSaveCustomCalendar: (name: String, color: SeedColor) -> Unit = { _, _ -> },
    val onReminderSelect: (TimetableExportReminder) -> Unit = {},
    val onOnlyPinnedChange: (Boolean) -> Unit = {},
    val onRequestCalendarPermission: () -> Unit = {},
    val onFixCalendarPermission: () -> Unit = {},
    val onExportIcs: () -> Unit = {},
    val onSyncCalendar: () -> Unit = {},
    val onRemoveSyncedEvents: () -> Unit = {},
    val onDismissRequest: () -> Unit = {},
) {
    companion object {
        val Empty = TimetableExportSheetCallbacks()
    }
}

@Composable
internal fun TimetableExportSheet(
    sheetState: TimetableExportSheetState?,
    termLabel: String,
    lessonCount: Int,
    exportState: TimetableExportUiState,
    callbacks: TimetableExportSheetCallbacks,
) {
    val focusManager = LocalFocusManager.current
    val hapticFeedback = LocalHapticFeedback.current
    val shownSheet = rememberShownContent(sheetState)
    val draft = shownSheet.value ?: return
    var isRemoveConfirmVisible by remember { mutableStateOf(false) }

    val defaultCalendarName = stringResource(Res.string.destination_timetable)
    val resolvedCustomName = exportState.settings.resolvedCustomCalendarName(defaultCalendarName)
    val isMainPage = draft.page == ExportSheetPage.Main
    val backToMainPage: () -> Unit = {
        focusManager.clearFocus()
        draft.page = ExportSheetPage.Main
    }

    GlassBottomSheet(
        show = sheetState != null,
        backdrop = LocalOverlayBackdrop.current,
        insideMargin = BottomSheetDefaults.insideMargin,
        title = stringResource(
            if (isMainPage) Res.string.timetable_export_title else Res.string.timetable_export_custom_calendar,
        ),
        startAction = {
            if (isMainPage) {
                SheetActionButton(
                    icon = MiuixIcons.Symbol.Close1,
                    contentDescription = stringResource(Res.string.electricity_meter_close),
                    enabled = !exportState.isBusy,
                    onClick = callbacks.onDismissRequest,
                )
            } else {
                SheetActionButton(
                    icon = MiuixIcons.Symbol.Back,
                    contentDescription = stringResource(Res.string.navigate_back),
                    onClick = backToMainPage,
                )
            }
        },
        endAction = {
            if (!isMainPage) {
                SheetActionButton(
                    icon = MiuixIcons.Symbol.Ok,
                    contentDescription = stringResource(Res.string.electricity_meter_save),
                    enabled = draft.canSaveCustomCalendar,
                    onClick = {
                        focusManager.clearFocus()
                        callbacks.onSaveCustomCalendar(
                            draft.customName.text.toString().trim(),
                            draft.customColor,
                        )
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                        draft.page = ExportSheetPage.Main
                    },
                )
            }
        },
        onDismissRequest = callbacks.onDismissRequest,
        onDismissFinished = shownSheet.release,
        allowDismiss = !exportState.isBusy,
    ) {
        SheetPageBackHandler(enabled = sheetState != null && !isMainPage, onBack = backToMainPage)
        AnimatedContent(
            targetState = draft.page,
            modifier = Modifier
                .fillMaxWidth()
                .sheetContentMaxHeight()
                .navigationBarsPadding()
                .padding(bottom = CardSpacing),
            transitionSpec = { pageSlide(isForward = targetState.ordinal > initialState.ordinal) },
        ) { page ->
            when (page) {
                ExportSheetPage.Main -> ExportMainContent(
                    termLabel = termLabel,
                    lessonCount = lessonCount,
                    resolvedCustomName = resolvedCustomName,
                    exportState = exportState,
                    callbacks = callbacks,
                    onOpenCustomCalendar = {
                        draft.openCustomCalendar(
                            currentName = resolvedCustomName,
                            currentColor = exportState.settings.customCalendarColor,
                        )
                    },
                    onRequestRemoveConfirm = { isRemoveConfirmVisible = true },
                )

                ExportSheetPage.CustomCalendar -> CustomCalendarForm(draft = draft)
            }
        }
    }

    val synced = exportState.syncedStatus
    DestructiveConfirmDialog(
        show = isRemoveConfirmVisible && synced != null,
        title = stringResource(Res.string.timetable_export_remove_confirm_title),
        summary = stringResource(
            Res.string.timetable_export_remove_confirm_summary,
            synced?.calendarName.orEmpty().ifEmpty { resolvedCustomName },
            synced?.eventCount ?: 0,
        ),
        confirmText = stringResource(Res.string.timetable_export_remove_confirm_action),
        onConfirm = callbacks.onRemoveSyncedEvents,
        onDismissRequest = { isRemoveConfirmVisible = false },
    )
}

@Composable
private fun ExportMainContent(
    termLabel: String,
    lessonCount: Int,
    resolvedCustomName: String,
    exportState: TimetableExportUiState,
    callbacks: TimetableExportSheetCallbacks,
    onOpenCustomCalendar: () -> Unit,
    onRequestRemoveConfirm: () -> Unit,
) {
    val settings = exportState.settings
    val selectedDeviceCalendar = exportState.deviceCalendars.find { it.id == settings.targetCalendarId }
    val isCustomSelected = selectedDeviceCalendar == null
    val canExport = !exportState.isBusy && lessonCount > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .overScrollVertical()
            .verticalScroll(rememberScrollState()),
    ) {
        AnimatedVisibility(visible = exportState.isSystemCalendarSupported && exportState.isPermissionDenied) {
            Column(modifier = Modifier.padding(bottom = CardSpacing)) {
                SmallTitle(
                    text = stringResource(Res.string.settings_class_reminder_permissions_section),
                    insideMargin = SheetSectionMargin,
                )
                GlassCard {
                    ArrowPreference(
                        title = stringResource(Res.string.timetable_export_permission_title),
                        summary = stringResource(Res.string.timetable_export_permission_summary),
                        onClick = callbacks.onFixCalendarPermission,
                    )
                }
            }
        }

        AnimatedVisibility(visible = exportState.isSystemCalendarSupported && exportState.isSyncOutdated) {
            GlassCard(modifier = Modifier.padding(bottom = CardSpacing)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(Res.string.timetable_export_outdated_title),
                        style = MiuixTheme.textStyles.headline1,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(Res.string.timetable_export_outdated_summary),
                        modifier = Modifier.padding(top = 4.dp),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        GlassCard {
            if (exportState.isSystemCalendarSupported) {
                TargetCalendarDropdown(
                    exportState = exportState,
                    selectedDeviceCalendar = selectedDeviceCalendar,
                    onTargetCalendarSelect = callbacks.onTargetCalendarSelect,
                    onRequestCalendarPermission = callbacks.onRequestCalendarPermission,
                )
            }
            AnimatedVisibility(visible = !exportState.isSystemCalendarSupported || isCustomSelected) {
                ArrowPreference(
                    title = stringResource(Res.string.timetable_export_custom_calendar_settings),
                    enabled = !exportState.isBusy,
                    endActions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ColorDotSpacing),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(ColorDotSize)
                                    .clip(CircleShape)
                                    .background(settings.customCalendarColor.color),
                            )
                            Text(
                                text = resolvedCustomName,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onClick = onOpenCustomCalendar,
                )
            }
            // 弹层位于玻璃底板之内，传 null 改用不透明回退，避免穿透采样到底板后的主页面。
            GlassDropdownPreference(
                title = stringResource(Res.string.timetable_export_reminder),
                items = TimetableExportReminder.entries.map { reminderLabel(it) },
                selectedIndex = settings.reminder.ordinal,
                backdrop = null,
                enabled = !exportState.isBusy,
                onSelectedIndexChange = { index ->
                    callbacks.onReminderSelect(TimetableExportReminder.entries[index])
                },
            )
            SwitchPreference(
                title = stringResource(Res.string.timetable_export_only_pinned),
                summary = scopeOrSyncedSummary(
                    termLabel = termLabel,
                    lessonCount = lessonCount,
                    resolvedCustomName = resolvedCustomName,
                    syncedStatus = exportState.syncedStatus,
                ),
                checked = settings.onlyPinned,
                enabled = !exportState.isBusy,
                onCheckedChange = callbacks.onOnlyPinnedChange,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = CardSpacing),
            horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
        ) {
            TextButton(
                text = stringResource(Res.string.timetable_export_ics_button),
                onClick = callbacks.onExportIcs,
                modifier = Modifier.weight(1f),
                enabled = canExport,
                colors = if (exportState.isSystemCalendarSupported) {
                    ButtonDefaults.textButtonColors()
                } else {
                    ButtonDefaults.textButtonColorsPrimary()
                },
            )
            if (exportState.isSystemCalendarSupported) {
                TextButton(
                    text = stringResource(
                        if (exportState.syncedStatus != null) {
                            Res.string.timetable_export_calendar_update_button
                        } else {
                            Res.string.timetable_export_calendar_import_button
                        },
                    ),
                    onClick = callbacks.onSyncCalendar,
                    modifier = Modifier.weight(1f),
                    enabled = canExport,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }

        if (exportState.isSystemCalendarSupported && exportState.syncedStatus != null) {
            TextButton(
                text = stringResource(Res.string.timetable_export_remove_button),
                onClick = onRequestRemoveConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = CardSpacing),
                enabled = !exportState.isBusy,
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
            )
        }
    }
}

@Composable
private fun TargetCalendarDropdown(
    exportState: TimetableExportUiState,
    selectedDeviceCalendar: DeviceCalendar?,
    onTargetCalendarSelect: (String?) -> Unit,
    onRequestCalendarPermission: () -> Unit,
) {
    val customLabel = stringResource(Res.string.timetable_export_custom_calendar)
    val customSummary = stringResource(Res.string.timetable_export_custom_calendar_summary)
    val localAccountSummary = stringResource(Res.string.timetable_export_local_account_summary)
    val pickExistingLabel = stringResource(Res.string.timetable_export_pick_device_calendar)

    val duplicateNames = remember(exportState.deviceCalendars) {
        exportState.deviceCalendars
            .groupingBy { it.displayName }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    }
    val items = buildList {
        add(customLabel)
        if (exportState.hasCalendarPermission) {
            exportState.deviceCalendars.forEach { cal ->
                val label = if (cal.displayName in duplicateNames) {
                    "${cal.displayName} (${cal.accountName.ifEmpty { localAccountSummary }})"
                } else {
                    cal.displayName
                }
                add(label)
            }
        } else {
            add(pickExistingLabel)
        }
    }
    val selectedIndex = if (selectedDeviceCalendar == null) {
        0
    } else {
        exportState.deviceCalendars.indexOfFirst { it.id == selectedDeviceCalendar.id }
            .let { index -> if (index >= 0) index + 1 else 0 }
    }
    val summaryText = if (selectedDeviceCalendar == null) {
        customSummary
    } else {
        selectedDeviceCalendar.accountName.ifEmpty { localAccountSummary }
    }

    GlassDropdownPreference(
        title = stringResource(Res.string.timetable_export_target_calendar),
        summary = summaryText,
        items = items,
        selectedIndex = selectedIndex,
        backdrop = null,
        enabled = !exportState.isBusy,
        onSelectedIndexChange = { index ->
            when {
                index == 0 -> onTargetCalendarSelect(null)
                !exportState.hasCalendarPermission -> onRequestCalendarPermission()
                else -> exportState.deviceCalendars.getOrNull(index - 1)?.let { cal ->
                    onTargetCalendarSelect(cal.id)
                }
            }
        },
    )
}

@Composable
private fun CustomCalendarForm(draft: TimetableExportSheetState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .overScrollVertical()
            .verticalScroll(rememberScrollState()),
    ) {
        GlassTextField(
            state = draft.customName,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.timetable_export_calendar_name),
            lineLimits = TextFieldLineLimits.SingleLine,
        )
        SmallTitle(
            text = stringResource(Res.string.timetable_export_calendar_color),
            modifier = Modifier.padding(top = CardSpacing),
            insideMargin = SheetSectionMargin,
        )
        GlassCard {
            SeedColorPicker(
                selectedColor = draft.customColor,
                onColorSelect = { draft.customColor = it },
            )
        }
    }
}

@Composable
private fun reminderLabel(reminder: TimetableExportReminder): String =
    reminder.minutes?.let { minutes ->
        stringResource(Res.string.timetable_export_reminder_minutes, minutes)
    } ?: stringResource(Res.string.timetable_export_reminder_none)

@Composable
private fun scopeOrSyncedSummary(
    termLabel: String,
    lessonCount: Int,
    resolvedCustomName: String,
    syncedStatus: SyncedCalendarStatus?,
): String = if (syncedStatus != null) {
    stringResource(
        Res.string.timetable_export_synced_summary,
        syncedStatus.calendarName.ifEmpty { resolvedCustomName },
        lessonCount,
    )
} else {
    stringResource(Res.string.timetable_export_scope_summary, termLabel, lessonCount)
}
