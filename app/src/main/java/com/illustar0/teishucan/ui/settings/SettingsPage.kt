package com.illustar0.teishucan.ui.settings

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.BuildConfig
import com.illustar0.teishucan.R
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.StartDestination
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.isValidCustomProxyUrl
import com.illustar0.teishucan.reminder.missingClassReminderAccess
import com.illustar0.teishucan.ui.component.LabeledDetailRow
import com.illustar0.teishucan.ui.component.OutcomeHaptics
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.BlurredBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.InlineBadgeSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val AccountAvatarSize = 46.dp
private val AccountCardVerticalPadding = 15.dp
private val AccountCardHorizontalPadding = 16.dp
private val IdentityTagCornerRadius = 6.dp
private val IdentityTagHorizontalPadding = 7.dp
private val IdentityTagVerticalPadding = 2.dp
private val SectionTopPadding = 12.dp
private val SheetBottomPadding = 12.dp
private val ArrowWidth = 10.dp
private val ArrowHeight = 16.dp
private const val IdeographTwoCharMin = 3
private const val IdeographTwoCharMax = 4
private const val AvatarMaxChars = 2

@Immutable
data class SignedInAccountSummary(
    val account: String,
    val profile: StudentProfile,
    val portrait: ImageBitmap? = null,
)

@Composable
fun SettingsRoute(
    signedIn: AccountState.SignedIn?,
    themeMode: ThemeMode,
    appPreferences: AppPreferences,
    isUpdateAvailable: Boolean,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onLoginClick: () -> Unit,
    onLogout: () -> Unit,
    onOpenClassReminderSettings: () -> Unit,
    onOpenElectricitySettings: () -> Unit,
    onOpenThemeSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    bottomPadding: Dp,
) {
    // 切换语言会重建 Activity，因此每个组合周期读取一次就够了。
    val appLanguage = remember { currentAppLanguage() }
    val settingsViewModel = hiltViewModel<SettingsViewModel>()
    val classReminderViewModel = hiltViewModel<ClassReminderViewModel>()
    val meterCount by settingsViewModel.meterCount.collectAsStateWithLifecycle()
    val cacheSizeBytes by settingsViewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val classReminder by classReminderViewModel.state.collectAsStateWithLifecycle()
    val portrait by settingsViewModel.portrait.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val snackbarHostState = remember { SnackbarHostState() }
    val cacheClearedMessage = stringResource(R.string.settings_cache_cleared)

    // 用户可能刚从二级页或系统设置回来，同步提醒权限状态与最新缓存体积。
    LifecycleResumeEffect(settingsViewModel, classReminderViewModel, context, locale) {
        settingsViewModel.refreshCacheSize()
        classReminderViewModel.onEnvironmentChecked(missingClassReminderAccess(context), locale)
        onPauseOrDispose {}
    }

    OutcomeHaptics(
        outcomes = settingsViewModel.cacheClearOutcomes,
        onSucceed = { snackbarHostState.showSnackbar(cacheClearedMessage) },
    )

    val formattedCacheSize = remember(context, locale, cacheSizeBytes) {
        cacheSizeBytes?.let { bytes -> Formatter.formatShortFileSize(context, bytes) }
    }
    val accountSummary = remember(signedIn, portrait) {
        signedIn?.let {
            SignedInAccountSummary(account = it.account, profile = it.profile, portrait = portrait?.asImageBitmap())
        }
    }

    SettingsPage(
        signedIn = accountSummary,
        themeMode = themeMode,
        appPreferences = appPreferences,
        isUpdateAvailable = isUpdateAvailable,
        onAppPreferencesUpdate = onAppPreferencesUpdate,
        appLanguage = appLanguage,
        onAppLanguageChange = ::applyAppLanguage,
        classReminder = classReminder,
        meterCount = meterCount,
        cacheSizeText = formattedCacheSize,
        onClearCache = settingsViewModel::clearCache,
        onLoginClick = onLoginClick,
        onLogout = onLogout,
        onOpenClassReminderSettings = onOpenClassReminderSettings,
        onOpenElectricitySettings = onOpenElectricitySettings,
        onOpenThemeSettings = onOpenThemeSettings,
        onOpenAbout = onOpenAbout,
        snackbarHostState = snackbarHostState,
        bottomPadding = bottomPadding,
    )
}

@Composable
fun SettingsPage(
    signedIn: SignedInAccountSummary?,
    themeMode: ThemeMode,
    appPreferences: AppPreferences,
    isUpdateAvailable: Boolean,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    appLanguage: AppLanguage,
    onAppLanguageChange: (AppLanguage) -> Unit,
    classReminder: ClassReminderSettingsState?,
    meterCount: Int?,
    cacheSizeText: String?,
    onClearCache: () -> Unit,
    onLoginClick: () -> Unit,
    onLogout: () -> Unit,
    onOpenClassReminderSettings: () -> Unit,
    onOpenElectricitySettings: () -> Unit,
    onOpenThemeSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    snackbarHostState: SnackbarHostState,
    bottomPadding: Dp,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()
    var isAccountSheetVisible by remember { mutableStateOf(false) }
    var isLogoutVisible by remember { mutableStateOf(false) }
    var isClearCacheVisible by remember { mutableStateOf(false) }
    var isCustomProxyDialogVisible by remember { mutableStateOf(false) }
    val displayVersion = remember { BuildConfig.VERSION_NAME.substringBefore('+') }

    Scaffold(
        topBar = {
            BlurredBar(backdrop) { containerColor ->
                TopAppBar(
                    title = stringResource(R.string.destination_settings),
                    color = containerColor,
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // 主分页的底栏画在外层 Scaffold 里，这一层看不到它；把它的高度算作底部边距，Snackbar 才会出现在底栏之上。
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .union(WindowInsets(bottom = bottomPadding)),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .blurSource(backdrop)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = bottomPadding + CardSpacing,
            ),
            overscrollEffect = null,
        ) {
            item(key = "account") {
                AccountHeaderCard(
                    signedIn = signedIn,
                    onClick = {
                        if (signedIn == null) {
                            onLoginClick()
                        } else {
                            isAccountSheetVisible = true
                        }
                    },
                )
            }
            item(key = "campus") {
                CampusSettingsSection(
                    isSignedIn = signedIn != null,
                    classReminder = classReminder,
                    meterCount = meterCount,
                    onOpenClassReminderSettings = onOpenClassReminderSettings,
                    onOpenElectricitySettings = onOpenElectricitySettings,
                )
            }
            item(key = "general") {
                GeneralSettingsSection(
                    themeMode = themeMode,
                    appPreferences = appPreferences,
                    onAppPreferencesUpdate = onAppPreferencesUpdate,
                    appLanguage = appLanguage,
                    onAppLanguageChange = onAppLanguageChange,
                    onOpenThemeSettings = onOpenThemeSettings,
                )
            }
            item(key = "data") {
                DataSettingsSection(
                    isDiagnosticsEnabled = appPreferences.isDiagnosticsEnabled,
                    cacheSizeText = cacheSizeText,
                    onDiagnosticsChange = { isEnabled ->
                        onAppPreferencesUpdate { it.copy(isDiagnosticsEnabled = isEnabled) }
                    },
                    onClearCache = { isClearCacheVisible = true },
                )
            }
            item(key = "updates") {
                UpdateSettingsSection(
                    appPreferences = appPreferences,
                    onAppPreferencesUpdate = onAppPreferencesUpdate,
                    onOpenCustomProxyDialog = { isCustomProxyDialogVisible = true },
                )
            }
            item(key = "other") {
                SettingsSection(title = R.string.settings_section_other) {
                    ValueArrowPreference(
                        title = stringResource(R.string.settings_about),
                        summary = stringResource(R.string.settings_about_summary),
                        value = displayVersion,
                        showBadge = isUpdateAvailable && appPreferences.isUpdateBadgeEnabled,
                        onClick = onOpenAbout,
                    )
                }
            }
        }
        AccountDetailSheet(
            signedIn = signedIn.takeIf { isAccountSheetVisible },
            onDismissRequest = { isAccountSheetVisible = false },
            onRequestLogout = {
                isAccountSheetVisible = false
                isLogoutVisible = true
            },
        )
        DestructiveConfirmDialog(
            show = isLogoutVisible,
            title = stringResource(R.string.logout_title),
            summary = stringResource(R.string.logout_summary),
            confirmText = stringResource(R.string.settings_logout),
            onConfirm = onLogout,
            onDismissRequest = { isLogoutVisible = false },
        )
        DestructiveConfirmDialog(
            show = isClearCacheVisible,
            title = stringResource(R.string.clear_cache_title),
            summary = stringResource(R.string.clear_cache_summary),
            confirmText = stringResource(R.string.clear_cache_confirm),
            onConfirm = onClearCache,
            onDismissRequest = { isClearCacheVisible = false },
        )
        CustomProxyDialog(
            show = isCustomProxyDialogVisible,
            initialUrl = appPreferences.customGithubProxyUrl,
            onSave = { url ->
                onAppPreferencesUpdate { it.copy(customGithubProxyUrl = url) }
                isCustomProxyDialogVisible = false
            },
            onDismissRequest = { isCustomProxyDialogVisible = false },
        )
    }
}

@Composable
private fun AccountHeaderCard(
    signedIn: SignedInAccountSummary?,
    onClick: () -> Unit,
) {
    val cardColors = if (signedIn == null) {
        CardDefaults.defaultColors(color = MiuixTheme.colorScheme.tertiaryContainer)
    } else {
        CardDefaults.defaultColors()
    }
    Card(
        modifier = Modifier.padding(start = CardSpacing, end = CardSpacing, top = CardSpacing),
        colors = cardColors,
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AccountCardHorizontalPadding, vertical = AccountCardVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            AccountAvatar(signedIn = signedIn)
            Column(modifier = Modifier.weight(1f)) {
                if (signedIn == null) {
                    Text(
                        text = stringResource(R.string.settings_login),
                        style = MiuixTheme.textStyles.headline1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                    )
                    Text(
                        text = stringResource(R.string.settings_login_summary),
                        modifier = Modifier.padding(top = 3.dp),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = signedIn.profile.name,
                            modifier = Modifier.weight(1f, fill = false),
                            style = MiuixTheme.textStyles.headline1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurfaceContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (signedIn.profile.identityType.isNotBlank()) {
                            IdentityTag(text = signedIn.profile.identityType)
                        }
                    }
                    Text(
                        text = signedIn.profile.faculty,
                        modifier = Modifier.padding(top = 3.dp),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TrailingChevron()
        }
    }
}

@Composable
private fun AccountAvatar(signedIn: SignedInAccountSummary?) {
    val avatarModifier = Modifier
        .size(AccountAvatarSize)
        .clip(CircleShape)
    when {
        signedIn == null -> Box(
            modifier = avatarModifier.background(MiuixTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.ContactsCircle,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onPrimary,
            )
        }

        signedIn.portrait != null -> Image(
            bitmap = signedIn.portrait,
            contentDescription = null,
            modifier = avatarModifier,
            contentScale = ContentScale.Crop,
        )

        else -> {
            val label = remember(signedIn.profile.name) { avatarShortName(signedIn.profile.name) }
            Box(
                modifier = avatarModifier.background(MiuixTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.headline1,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun IdentityTag(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(IdentityTagCornerRadius))
            .background(MiuixTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = IdentityTagHorizontalPadding, vertical = IdentityTagVerticalPadding),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onTertiaryContainer,
            maxLines = 1,
        )
    }
}

@Composable
private fun TrailingChevron() {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Image(
        imageVector = MiuixIcons.Basic.ArrowRight,
        contentDescription = null,
        modifier = Modifier
            .size(width = ArrowWidth, height = ArrowHeight)
            .then(if (isRtl) Modifier.graphicsLayer { scaleX = -1f } else Modifier),
        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantActions),
    )
}

@Composable
private fun SettingsSection(
    @StringRes title: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        SmallTitle(
            text = stringResource(title),
            modifier = Modifier.padding(top = SectionTopPadding),
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing), content = content)
    }
}

@Composable
private fun CampusSettingsSection(
    isSignedIn: Boolean,
    classReminder: ClassReminderSettingsState?,
    meterCount: Int?,
    onOpenClassReminderSettings: () -> Unit,
    onOpenElectricitySettings: () -> Unit,
) {
    SettingsSection(title = R.string.settings_section_campus) {
        val reminderSummary = when {
            !isSignedIn -> stringResource(R.string.settings_requires_login)
            classReminder != null && classReminder.isEnabled && classReminder.missingAccess.isNotEmpty() ->
                stringResource(R.string.settings_class_reminder_missing_permission)
            else -> stringResource(R.string.settings_class_reminder_entry_summary)
        }
        val reminderValue = when {
            !isSignedIn || classReminder == null -> null
            classReminder.isEnabled ->
                stringResource(R.string.settings_class_reminder_lead_minutes, classReminder.leadTime.minutes)
            else -> stringResource(R.string.settings_class_reminder_off)
        }
        ValueArrowPreference(
            title = stringResource(R.string.settings_class_reminder),
            summary = reminderSummary,
            value = reminderValue,
            enabled = isSignedIn,
            onClick = onOpenClassReminderSettings,
        )

        val electricitySummary = if (isSignedIn) {
            stringResource(R.string.settings_electricity_summary)
        } else {
            stringResource(R.string.settings_requires_login)
        }
        val electricityValue = if (isSignedIn && meterCount != null && meterCount > 0) {
            stringResource(R.string.settings_electricity_count, meterCount)
        } else {
            null
        }
        ValueArrowPreference(
            title = stringResource(R.string.settings_electricity),
            summary = electricitySummary,
            value = electricityValue,
            enabled = isSignedIn,
            onClick = onOpenElectricitySettings,
        )
    }
}

@Composable
private fun GeneralSettingsSection(
    themeMode: ThemeMode,
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    appLanguage: AppLanguage,
    onAppLanguageChange: (AppLanguage) -> Unit,
    onOpenThemeSettings: () -> Unit,
) {
    SettingsSection(title = R.string.settings_section_general) {
        ValueArrowPreference(
            title = stringResource(R.string.settings_theme),
            summary = stringResource(R.string.settings_theme_summary),
            value = stringResource(themeMode.settingsLabelRes),
            onClick = onOpenThemeSettings,
        )
        OverlayDropdownPreference(
            title = stringResource(R.string.settings_start_destination),
            items = StartDestination.entries.map { stringResource(it.labelRes) },
            selectedIndex = appPreferences.startDestination.ordinal,
            onSelectedIndexChange = { index ->
                onAppPreferencesUpdate { it.copy(startDestination = StartDestination.entries[index]) }
            },
        )
        OverlayDropdownPreference(
            title = stringResource(R.string.settings_language),
            items = AppLanguage.entries.map { stringResource(it.labelRes) },
            selectedIndex = appLanguage.ordinal,
            onSelectedIndexChange = { index -> onAppLanguageChange(AppLanguage.entries[index]) },
        )
        OverlayDropdownPreference(
            title = stringResource(R.string.settings_external_links),
            items = ExternalLinkMode.entries.map { stringResource(it.labelRes) },
            selectedIndex = appPreferences.externalLinkMode.ordinal,
            onSelectedIndexChange = { index ->
                onAppPreferencesUpdate { it.copy(externalLinkMode = ExternalLinkMode.entries[index]) }
            },
        )
    }
}

@Composable
private fun DataSettingsSection(
    isDiagnosticsEnabled: Boolean,
    cacheSizeText: String?,
    onDiagnosticsChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
) {
    SettingsSection(title = R.string.settings_section_data) {
        SwitchPreference(
            checked = isDiagnosticsEnabled,
            onCheckedChange = onDiagnosticsChange,
            title = stringResource(R.string.settings_diagnostics),
            summary = stringResource(R.string.settings_diagnostics_summary),
        )
        ValueArrowPreference(
            title = stringResource(R.string.settings_clear_cache),
            summary = stringResource(R.string.settings_clear_cache_summary),
            value = cacheSizeText,
            onClick = onClearCache,
        )
    }
}

@Composable
private fun UpdateSettingsSection(
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onOpenCustomProxyDialog: () -> Unit,
) {
    SettingsSection(title = R.string.settings_about_updates_section) {
        SwitchPreference(
            checked = appPreferences.isAutoUpdateCheckEnabled,
            onCheckedChange = { isEnabled ->
                onAppPreferencesUpdate { it.copy(isAutoUpdateCheckEnabled = isEnabled) }
            },
            title = stringResource(R.string.settings_auto_check_update),
            summary = stringResource(R.string.settings_auto_check_update_summary),
        )
        SwitchPreference(
            checked = appPreferences.isUpdateBadgeEnabled,
            onCheckedChange = { isEnabled ->
                onAppPreferencesUpdate { it.copy(isUpdateBadgeEnabled = isEnabled) }
            },
            title = stringResource(R.string.settings_show_update_badge),
            summary = stringResource(R.string.settings_show_update_badge_summary),
        )
        OverlayDropdownPreference(
            title = stringResource(R.string.settings_about_update_channel),
            items = GithubUpdateChannel.entries.map { stringResource(it.labelRes) },
            selectedIndex = appPreferences.githubUpdateChannel.ordinal,
            onSelectedIndexChange = { index ->
                val selected = GithubUpdateChannel.entries[index]
                onAppPreferencesUpdate { it.copy(githubUpdateChannel = selected) }
            },
        )
        AnimatedVisibility(
            visible = appPreferences.githubUpdateChannel == GithubUpdateChannel.Custom,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            ArrowPreference(
                title = stringResource(R.string.settings_about_custom_proxy),
                summary = appPreferences.customGithubProxyUrl.ifBlank {
                    stringResource(R.string.settings_about_custom_proxy_unset)
                },
                onClick = onOpenCustomProxyDialog,
            )
        }
    }
}

@Composable
private fun CustomProxyDialog(
    show: Boolean,
    initialUrl: String,
    onSave: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val inputState = rememberTextFieldState(initialText = initialUrl)
    var hasValidationError by remember { mutableStateOf(false) }

    LaunchedEffect(show, initialUrl) {
        if (show) {
            inputState.edit { replace(0, length, initialUrl) }
            hasValidationError = false
        }
    }

    OverlayDialog(
        show = show,
        title = stringResource(R.string.settings_about_custom_proxy),
        onDismissRequest = onDismissRequest,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CardSpacing)) {
            TextField(
                state = inputState,
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.settings_about_custom_proxy_placeholder),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            if (hasValidationError) {
                Text(
                    text = stringResource(R.string.settings_about_custom_proxy_invalid),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
            ) {
                TextButton(
                    text = stringResource(R.string.dialog_cancel),
                    onClick = onDismissRequest,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.settings_about_custom_proxy_save),
                    onClick = {
                        val trimmed = inputState.text.toString().trim()
                        if (trimmed.isEmpty() || isValidCustomProxyUrl(trimmed)) {
                            onSave(trimmed)
                        } else {
                            hasValidationError = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
private fun ValueArrowPreference(
    title: String,
    summary: String? = null,
    value: String? = null,
    showBadge: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    if (value == null && !showBadge) {
        ArrowPreference(
            title = title,
            summary = summary,
            enabled = enabled,
            onClick = onClick,
        )
    } else {
        ArrowPreference(
            title = title,
            summary = summary,
            enabled = enabled,
            endActions = {
                if (showBadge) {
                    Badge(modifier = Modifier.align(Alignment.CenterVertically))
                    if (value != null) {
                        Spacer(modifier = Modifier.width(InlineBadgeSpacing))
                    }
                }
                if (value != null) {
                    Text(
                        text = value,
                        modifier = Modifier.align(Alignment.CenterVertically),
                        style = MiuixTheme.textStyles.body2,
                        color = if (enabled) {
                            MiuixTheme.colorScheme.onSurfaceVariantActions
                        } else {
                            MiuixTheme.colorScheme.disabledOnSecondaryVariant
                        },
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            onClick = onClick,
        )
    }
}

@Composable
private fun AccountDetailSheet(
    signedIn: SignedInAccountSummary?,
    onDismissRequest: () -> Unit,
    onRequestLogout: () -> Unit,
) {
    val sheet = rememberShownContent(signedIn)
    val shown = sheet.value ?: return

    OverlayBottomSheet(
        show = signedIn != null,
        title = stringResource(R.string.settings_account_sheet_title),
        onDismissRequest = onDismissRequest,
        onDismissFinished = sheet.release,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = SheetBottomPadding),
        ) {
            Card(colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer)) {
                LabeledDetailRow(
                    label = stringResource(R.string.home_profile_name),
                    value = shown.profile.name,
                )
                LabeledDetailRow(
                    label = stringResource(R.string.settings_account_id),
                    value = shown.account,
                )
                LabeledDetailRow(
                    label = stringResource(R.string.home_profile_faculty),
                    value = shown.profile.faculty,
                )
                LabeledDetailRow(
                    label = stringResource(R.string.home_profile_identity),
                    value = shown.profile.identityType,
                )
            }
            Spacer(modifier = Modifier.height(CardSpacing))
            TextButton(
                text = stringResource(R.string.settings_logout),
                onClick = onRequestLogout,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
            )
        }
    }
}

@Composable
private fun DestructiveConfirmDialog(
    show: Boolean,
    title: String,
    summary: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismissRequest,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
        ) {
            TextButton(
                text = stringResource(R.string.dialog_cancel),
                onClick = onDismissRequest,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = confirmText,
                onClick = {
                    onConfirm()
                    onDismissRequest()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
            )
        }
    }
}

internal fun avatarShortName(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""
    val isCompactIdeographs = trimmed.length in IdeographTwoCharMin..IdeographTwoCharMax &&
        trimmed.all { Character.isIdeographic(it.code) }
    return when {
        isCompactIdeographs -> trimmed.takeLast(AvatarMaxChars)
        trimmed.length <= AvatarMaxChars -> trimmed
        else -> trimmed.take(1).uppercase()
    }
}

@get:StringRes
private val ThemeMode.settingsLabelRes: Int
    get() = when (this) {
        ThemeMode.System -> R.string.settings_theme_follow_system
        ThemeMode.Light -> R.string.theme_mode_light
        ThemeMode.Dark -> R.string.theme_mode_dark
    }

@get:StringRes
private val StartDestination.labelRes: Int
    get() = when (this) {
        StartDestination.Home -> R.string.destination_home
        StartDestination.Timetable -> R.string.destination_timetable
        StartDestination.Services -> R.string.destination_services
    }

@get:StringRes
private val ExternalLinkMode.labelRes: Int
    get() = when (this) {
        ExternalLinkMode.InAppCustomTabs -> R.string.external_links_in_app
        ExternalLinkMode.SystemBrowser -> R.string.external_links_system_browser
    }

@get:StringRes
private val GithubUpdateChannel.labelRes: Int
    get() = when (this) {
        GithubUpdateChannel.Official -> R.string.update_channel_official
        GithubUpdateChannel.Proxy7ed -> R.string.update_channel_proxy_7ed
        GithubUpdateChannel.Custom -> R.string.update_channel_custom
    }

@get:StringRes
private val AppLanguage.labelRes: Int
    get() = when (this) {
        AppLanguage.System -> R.string.language_system
        AppLanguage.Japanese -> R.string.language_japanese
        AppLanguage.Chinese -> R.string.language_chinese
    }

@Preview(showBackground = true)
@Composable
private fun SettingsPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        SettingsPage(
            signedIn = SignedInAccountSummary(
                account = "202300140821",
                profile = StudentProfile(
                    name = "林知夏",
                    faculty = "计算机与人工智能学院",
                    identityType = "本科生",
                ),
            ),
            themeMode = ThemeMode.System,
            appPreferences = AppPreferences(),
            isUpdateAvailable = false,
            onAppPreferencesUpdate = {},
            appLanguage = AppLanguage.System,
            onAppLanguageChange = {},
            classReminder = ClassReminderSettingsState(
                isEnabled = true,
                leadTime = ClassReminderLeadTime.Minutes30,
                missingAccess = emptyList(),
            ),
            meterCount = 2,
            cacheSizeText = "4.2 MB",
            onClearCache = {},
            onLoginClick = {},
            onLogout = {},
            onOpenClassReminderSettings = {},
            onOpenElectricitySettings = {},
            onOpenThemeSettings = {},
            onOpenAbout = {},
            snackbarHostState = remember { SnackbarHostState() },
            bottomPadding = 0.dp,
        )
    }
}
