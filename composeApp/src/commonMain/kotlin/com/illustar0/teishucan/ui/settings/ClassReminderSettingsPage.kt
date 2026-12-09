package com.illustar0.teishucan.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.reminder.ClassReminderAccess
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.settings_class_reminder
import com.illustar0.teishucan.resources.settings_class_reminder_enable
import com.illustar0.teishucan.resources.settings_class_reminder_entry_summary
import com.illustar0.teishucan.resources.settings_class_reminder_exact_alarms
import com.illustar0.teishucan.resources.settings_class_reminder_exact_alarms_summary
import com.illustar0.teishucan.resources.settings_class_reminder_lead_minutes
import com.illustar0.teishucan.resources.settings_class_reminder_lead_time
import com.illustar0.teishucan.resources.settings_class_reminder_live_updates
import com.illustar0.teishucan.resources.settings_class_reminder_live_updates_summary
import com.illustar0.teishucan.resources.settings_class_reminder_notifications
import com.illustar0.teishucan.resources.settings_class_reminder_notifications_summary
import com.illustar0.teishucan.resources.settings_class_reminder_permissions_section
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun ClassReminderSettingsRoute(onBack: () -> Unit) {
    val viewModel = metroViewModel<ClassReminderViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val localeTag = LocalLocale.current.toLanguageTag()
    LifecycleResumeEffect(viewModel, localeTag) {
        viewModel.checkEnvironment(localeTag)
        onPauseOrDispose {}
    }

    ClassReminderSettingsPage(
        state = state,
        onEnabledChange = viewModel::setEnabled,
        onLeadTimeChange = viewModel::setLeadTime,
        onFixAccess = viewModel::openAccessSettings,
        onBack = onBack,
    )
}

@Composable
fun ClassReminderSettingsPage(
    state: ClassReminderSettingsState?,
    onEnabledChange: (Boolean) -> Unit,
    onLeadTimeChange: (ClassReminderLeadTime) -> Unit,
    onFixAccess: (ClassReminderAccess) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.settings_class_reminder),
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
            if (state != null) {
                item(key = "class_reminder_content") {
                    ClassReminderSettingsContent(
                        state = state,
                        onEnabledChange = onEnabledChange,
                        onLeadTimeChange = onLeadTimeChange,
                        onFixAccess = onFixAccess,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassReminderSettingsContent(
    state: ClassReminderSettingsState,
    onEnabledChange: (Boolean) -> Unit,
    onLeadTimeChange: (ClassReminderLeadTime) -> Unit,
    onFixAccess: (ClassReminderAccess) -> Unit,
) {
    Column(modifier = Modifier.padding(bottom = CardSpacing)) {
        Card(modifier = Modifier.padding(start = CardSpacing, end = CardSpacing, top = CardSpacing)) {
            SwitchPreference(
                checked = state.isEnabled,
                onCheckedChange = onEnabledChange,
                title = stringResource(Res.string.settings_class_reminder_enable),
                summary = stringResource(Res.string.settings_class_reminder_entry_summary),
            )
            AnimatedVisibility(visible = state.isEnabled) {
                GlassDropdownPreference(
                    title = stringResource(Res.string.settings_class_reminder_lead_time),
                    items = ClassReminderLeadTime.entries.map { lead ->
                        stringResource(Res.string.settings_class_reminder_lead_minutes, lead.minutes)
                    },
                    selectedIndex = state.leadTime.ordinal,
                    backdrop = LocalOverlayBackdrop.current,
                    onSelectedIndexChange = { index -> onLeadTimeChange(ClassReminderLeadTime.entries[index]) },
                )
            }
        }
        AnimatedVisibility(visible = state.isEnabled && state.missingAccess.isNotEmpty()) {
            Column {
                SmallTitle(
                    text = stringResource(Res.string.settings_class_reminder_permissions_section),
                    modifier = Modifier.padding(top = 12.dp),
                )
                Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
                    for (access in state.missingAccess) {
                        ArrowPreference(
                            title = stringResource(access.titleRes),
                            summary = stringResource(access.summaryRes),
                            onClick = { onFixAccess(access) },
                        )
                    }
                }
            }
        }
    }
}

private val ClassReminderAccess.titleRes: StringResource
    get() = when (this) {
        ClassReminderAccess.Notifications -> Res.string.settings_class_reminder_notifications
        ClassReminderAccess.LiveUpdates -> Res.string.settings_class_reminder_live_updates
        ClassReminderAccess.ExactAlarms -> Res.string.settings_class_reminder_exact_alarms
    }

private val ClassReminderAccess.summaryRes: StringResource
    get() = when (this) {
        ClassReminderAccess.Notifications -> Res.string.settings_class_reminder_notifications_summary
        ClassReminderAccess.LiveUpdates -> Res.string.settings_class_reminder_live_updates_summary
        ClassReminderAccess.ExactAlarms -> Res.string.settings_class_reminder_exact_alarms_summary
    }

@Preview(showBackground = true)
@Composable
private fun ClassReminderSettingsPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        ClassReminderSettingsPage(
            state = ClassReminderSettingsState(
                isEnabled = true,
                leadTime = ClassReminderLeadTime.Minutes30,
                missingAccess = listOf(ClassReminderAccess.LiveUpdates, ClassReminderAccess.ExactAlarms),
            ),
            onEnabledChange = {},
            onLeadTimeChange = {},
            onFixAccess = {},
            onBack = {},
        )
    }
}
