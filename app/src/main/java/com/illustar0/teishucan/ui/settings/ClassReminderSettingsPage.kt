package com.illustar0.teishucan.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.R
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.reminder.ClassReminderAccess
import com.illustar0.teishucan.reminder.missingClassReminderAccess
import com.illustar0.teishucan.reminder.openSettings
import com.illustar0.teishucan.ui.theme.BlurredBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun ClassReminderSettingsRoute(onBack: () -> Unit) {
    val viewModel = hiltViewModel<ClassReminderViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val checkEnvironment = {
        viewModel.onEnvironmentChecked(missingClassReminderAccess(context), locale)
    }
    LifecycleResumeEffect(viewModel, context, locale) {
        checkEnvironment()
        onPauseOrDispose {}
    }
    val notificationPermission = rememberLauncherForActivityResult(RequestPermission()) {
        checkEnvironment()
    }

    ClassReminderSettingsPage(
        state = state,
        onEnabledChange = { isEnabled ->
            viewModel.setEnabled(isEnabled)
            val needsPermissionPrompt = PlatformCapabilities.isNotificationPermissionRequired &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            if (isEnabled && needsPermissionPrompt) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onLeadTimeChange = viewModel::setLeadTime,
        onFixAccess = { access -> access.openSettings(context) },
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
            BlurredBar(backdrop) { containerColor ->
                TopAppBar(
                    title = stringResource(R.string.settings_class_reminder),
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
                title = stringResource(R.string.settings_class_reminder_enable),
                summary = stringResource(R.string.settings_class_reminder_entry_summary),
            )
            AnimatedVisibility(visible = state.isEnabled) {
                OverlayDropdownPreference(
                    title = stringResource(R.string.settings_class_reminder_lead_time),
                    items = ClassReminderLeadTime.entries.map { lead ->
                        stringResource(R.string.settings_class_reminder_lead_minutes, lead.minutes)
                    },
                    selectedIndex = state.leadTime.ordinal,
                    onSelectedIndexChange = { index -> onLeadTimeChange(ClassReminderLeadTime.entries[index]) },
                )
            }
        }
        AnimatedVisibility(visible = state.isEnabled && state.missingAccess.isNotEmpty()) {
            Column {
                SmallTitle(
                    text = stringResource(R.string.settings_class_reminder_permissions_section),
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

@get:StringRes
private val ClassReminderAccess.titleRes: Int
    get() = when (this) {
        ClassReminderAccess.Notifications -> R.string.settings_class_reminder_notifications
        ClassReminderAccess.LiveUpdates -> R.string.settings_class_reminder_live_updates
        ClassReminderAccess.ExactAlarms -> R.string.settings_class_reminder_exact_alarms
    }

@get:StringRes
private val ClassReminderAccess.summaryRes: Int
    get() = when (this) {
        ClassReminderAccess.Notifications -> R.string.settings_class_reminder_notifications_summary
        ClassReminderAccess.LiveUpdates -> R.string.settings_class_reminder_live_updates_summary
        ClassReminderAccess.ExactAlarms -> R.string.settings_class_reminder_exact_alarms_summary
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
