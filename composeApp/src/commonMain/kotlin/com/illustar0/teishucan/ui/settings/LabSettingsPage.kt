package com.illustar0.teishucan.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.DisplayedAccount
import com.illustar0.teishucan.domain.PrivacyDisguise
import com.illustar0.teishucan.domain.PrivacyMask
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.disguiseOrNull
import com.illustar0.teishucan.domain.maskedWith
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.privacy_mask_appraiser_faculty
import com.illustar0.teishucan.resources.privacy_mask_appraiser_name
import com.illustar0.teishucan.resources.privacy_mask_captain_faculty
import com.illustar0.teishucan.resources.privacy_mask_captain_name
import com.illustar0.teishucan.resources.privacy_mask_doctor_faculty
import com.illustar0.teishucan.resources.privacy_mask_doctor_name
import com.illustar0.teishucan.resources.privacy_mask_endministrator_faculty
import com.illustar0.teishucan.resources.privacy_mask_endministrator_name
import com.illustar0.teishucan.resources.privacy_mask_none
import com.illustar0.teishucan.resources.privacy_mask_proxy_faculty
import com.illustar0.teishucan.resources.privacy_mask_proxy_name
import com.illustar0.teishucan.resources.privacy_mask_rover_faculty
import com.illustar0.teishucan.resources.privacy_mask_rover_name
import com.illustar0.teishucan.resources.privacy_mask_trailblazer_faculty
import com.illustar0.teishucan.resources.privacy_mask_trailblazer_name
import com.illustar0.teishucan.resources.privacy_mask_traveler_faculty
import com.illustar0.teishucan.resources.privacy_mask_traveler_name
import com.illustar0.teishucan.resources.settings_lab
import com.illustar0.teishucan.resources.settings_lab_disguise_avatar
import com.illustar0.teishucan.resources.settings_lab_disguise_avatar_summary
import com.illustar0.teishucan.resources.settings_lab_hyperos_failed
import com.illustar0.teishucan.resources.settings_lab_hyperos_sent
import com.illustar0.teishucan.resources.settings_lab_hyperos_unsupported
import com.illustar0.teishucan.resources.settings_lab_privacy_mask
import com.illustar0.teishucan.resources.settings_lab_privacy_mask_preview
import com.illustar0.teishucan.resources.settings_lab_privacy_mask_summary
import com.illustar0.teishucan.resources.settings_lab_randomize_timetable
import com.illustar0.teishucan.resources.settings_lab_randomize_timetable_summary
import com.illustar0.teishucan.resources.settings_lab_section_privacy
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlin.random.Random
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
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

@Composable
fun LabSettingsRoute(
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel = metroViewModel<LabViewModel>()
    val hyperOsState by viewModel.hyperOsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshEnvironment()
        onPauseOrDispose {}
    }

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

    LabSettingsPage(
        appPreferences = appPreferences,
        onAppPreferencesUpdate = onAppPreferencesUpdate,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        hyperOsState = hyperOsState,
        onOpenHyperOsSheet = viewModel::openSheet,
        onDismissHyperOsSheet = viewModel::dismissSheet,
        onWidgetKindChange = viewModel::selectKind,
        onInstallWidget = viewModel::requestInstall,
        onConfirmPermissionSettings = viewModel::confirmPermissionSettings,
        onDismissPermissionDialog = viewModel::dismissPermissionDialog,
    )
}

@Composable
fun LabSettingsPage(
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    hyperOsState: HyperOsLabUiState? = null,
    onOpenHyperOsSheet: () -> Unit = {},
    onDismissHyperOsSheet: () -> Unit = {},
    onWidgetKindChange: (HyperOsWidgetKind) -> Unit = {},
    onInstallWidget: () -> Unit = {},
    onConfirmPermissionSettings: () -> Unit = {},
    onDismissPermissionDialog: () -> Unit = {},
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.settings_lab),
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
            item(key = "lab_content") {
                LabSettingsContent(
                    privacyMask = appPreferences.privacyMask,
                    isAvatarMasked = appPreferences.isAvatarMasked,
                    isTimetableRandomized = appPreferences.isTimetableRandomized,
                    onPrivacyMaskChange = { selected ->
                        onAppPreferencesUpdate { it.copy(privacyMask = selected) }
                    },
                    onAvatarMaskedChange = { isEnabled ->
                        onAppPreferencesUpdate { it.copy(isAvatarMasked = isEnabled) }
                    },
                    onTimetableRandomizedChange = { isEnabled ->
                        val refreshedSeed = if (isEnabled) Random.nextLong() else null
                        onAppPreferencesUpdate { current ->
                            current.copy(
                                isTimetableRandomized = isEnabled,
                                timetableRandomSeed = refreshedSeed ?: current.timetableRandomSeed,
                            )
                        }
                    },
                )
            }
            if (hyperOsState != null) {
                item(key = "hyperos_widgets") {
                    HyperOsWidgetEntrySection(onClick = onOpenHyperOsSheet)
                }
            }
        }
        if (hyperOsState != null) {
            HyperOsWidgetBottomSheet(
                state = hyperOsState,
                onKindChange = onWidgetKindChange,
                onInstall = onInstallWidget,
                onDismissRequest = onDismissHyperOsSheet,
            )
            HyperOsPermissionDialog(
                show = hyperOsState.isPermissionDialogVisible,
                onConfirm = onConfirmPermissionSettings,
                onDismissRequest = onDismissPermissionDialog,
            )
        }
    }
}

@Composable
private fun LabSettingsContent(
    privacyMask: PrivacyMask,
    isAvatarMasked: Boolean,
    isTimetableRandomized: Boolean,
    onPrivacyMaskChange: (PrivacyMask) -> Unit,
    onAvatarMaskedChange: (Boolean) -> Unit,
    onTimetableRandomizedChange: (Boolean) -> Unit,
) {
    val activeDisguise = privacyMask.rememberDisguiseOrNull()
    val summary = if (activeDisguise == null) {
        stringResource(Res.string.settings_lab_privacy_mask_summary)
    } else {
        stringResource(
            Res.string.settings_lab_privacy_mask_preview,
            activeDisguise.name,
            activeDisguise.faculty,
        )
    }

    Column {
        SmallTitle(
            text = stringResource(Res.string.settings_lab_section_privacy),
            modifier = Modifier
                .padding(top = SectionTopPadding)
                .semantics { heading() },
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            GlassDropdownPreference(
                title = stringResource(Res.string.settings_lab_privacy_mask),
                summary = summary,
                items = PrivacyMask.entries.map { it.optionLabel() },
                selectedIndex = privacyMask.ordinal,
                backdrop = LocalOverlayBackdrop.current,
                onSelectedIndexChange = { index -> onPrivacyMaskChange(PrivacyMask.entries[index]) },
            )
            AnimatedVisibility(
                visible = privacyMask.isEnabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column {
                    SwitchPreference(
                        checked = isAvatarMasked,
                        onCheckedChange = onAvatarMaskedChange,
                        title = stringResource(Res.string.settings_lab_disguise_avatar),
                        summary = stringResource(Res.string.settings_lab_disguise_avatar_summary),
                    )
                    SwitchPreference(
                        checked = isTimetableRandomized,
                        onCheckedChange = onTimetableRandomizedChange,
                        title = stringResource(Res.string.settings_lab_randomize_timetable),
                        summary = stringResource(Res.string.settings_lab_randomize_timetable_summary),
                    )
                }
            }
        }
    }
}

/** 按当前界面语言、[mask] 与 [isAvatarMasked] 将已登录账号投影为展示态；未登录时返回 `null`。 */
@Composable
internal fun rememberDisplayedAccount(
    signedIn: AccountState.SignedIn?,
    mask: PrivacyMask,
    isAvatarMasked: Boolean,
): DisplayedAccount? {
    if (signedIn == null) return null
    val name = mask.roleNameRes?.let { stringResource(it) }
    val faculty = mask.roleFacultyRes?.let { stringResource(it) }
    return remember(signedIn, mask, isAvatarMasked, name, faculty) {
        signedIn.maskedWith(mask = mask, isAvatarMasked = isAvatarMasked) {
            PrivacyDisguise(name = checkNotNull(name), faculty = checkNotNull(faculty))
        }
    }
}

@Composable
private fun PrivacyMask.rememberDisguiseOrNull(): PrivacyDisguise? {
    val name = roleNameRes?.let { stringResource(it) }
    val faculty = roleFacultyRes?.let { stringResource(it) }
    return remember(this, name, faculty) {
        disguiseOrNull {
            PrivacyDisguise(name = checkNotNull(name), faculty = checkNotNull(faculty))
        }
    }
}

@Composable
private fun PrivacyMask.optionLabel(): String {
    roleNameRes?.let { return stringResource(it) }
    return disguiseOrNull { error("Role masks have roleNameRes") }?.name
        ?: stringResource(Res.string.privacy_mask_none)
}

private val PrivacyMask.roleNameRes: StringResource?
    get() = when (this) {
        PrivacyMask.None,
        PrivacyMask.Asterisks,
        PrivacyMask.Redacted,
        -> null

        PrivacyMask.Traveler -> Res.string.privacy_mask_traveler_name
        PrivacyMask.Rover -> Res.string.privacy_mask_rover_name
        PrivacyMask.Appraiser -> Res.string.privacy_mask_appraiser_name
        PrivacyMask.Trailblazer -> Res.string.privacy_mask_trailblazer_name
        PrivacyMask.Proxy -> Res.string.privacy_mask_proxy_name
        PrivacyMask.Captain -> Res.string.privacy_mask_captain_name
        PrivacyMask.Doctor -> Res.string.privacy_mask_doctor_name
        PrivacyMask.Endministrator -> Res.string.privacy_mask_endministrator_name
    }

private val PrivacyMask.roleFacultyRes: StringResource?
    get() = when (this) {
        PrivacyMask.None,
        PrivacyMask.Asterisks,
        PrivacyMask.Redacted,
        -> null

        PrivacyMask.Traveler -> Res.string.privacy_mask_traveler_faculty
        PrivacyMask.Rover -> Res.string.privacy_mask_rover_faculty
        PrivacyMask.Appraiser -> Res.string.privacy_mask_appraiser_faculty
        PrivacyMask.Trailblazer -> Res.string.privacy_mask_trailblazer_faculty
        PrivacyMask.Proxy -> Res.string.privacy_mask_proxy_faculty
        PrivacyMask.Captain -> Res.string.privacy_mask_captain_faculty
        PrivacyMask.Doctor -> Res.string.privacy_mask_doctor_faculty
        PrivacyMask.Endministrator -> Res.string.privacy_mask_endministrator_faculty
    }

@Preview(showBackground = true)
@Composable
private fun HyperOsLabSettingsPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        LabSettingsPage(
            appPreferences = AppPreferences(),
            onAppPreferencesUpdate = {},
            onBack = {},
            hyperOsState = HyperOsLabUiState(isSheetVisible = true),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LabSettingsPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        LabSettingsPage(
            appPreferences = AppPreferences(
                privacyMask = PrivacyMask.Rover,
                isAvatarMasked = true,
                isTimetableRandomized = true,
            ),
            onAppPreferencesUpdate = {},
            onBack = {},
        )
    }
}
