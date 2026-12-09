package com.illustar0.teishucan.ui.settings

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
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.illustar0.teishucan.platform.GeneratedAppBuildInfo
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.clear_cache_confirm
import com.illustar0.teishucan.resources.clear_cache_summary
import com.illustar0.teishucan.resources.clear_cache_title
import com.illustar0.teishucan.resources.destination_home
import com.illustar0.teishucan.resources.destination_services
import com.illustar0.teishucan.resources.destination_settings
import com.illustar0.teishucan.resources.destination_timetable
import com.illustar0.teishucan.resources.dialog_cancel
import com.illustar0.teishucan.resources.external_links_in_app
import com.illustar0.teishucan.resources.external_links_system_browser
import com.illustar0.teishucan.resources.home_profile_faculty
import com.illustar0.teishucan.resources.home_profile_identity
import com.illustar0.teishucan.resources.home_profile_name
import com.illustar0.teishucan.resources.language_chinese
import com.illustar0.teishucan.resources.language_english
import com.illustar0.teishucan.resources.language_system
import com.illustar0.teishucan.resources.logout_summary
import com.illustar0.teishucan.resources.logout_title
import com.illustar0.teishucan.resources.settings_about
import com.illustar0.teishucan.resources.settings_about_custom_proxy
import com.illustar0.teishucan.resources.settings_about_custom_proxy_invalid
import com.illustar0.teishucan.resources.settings_about_custom_proxy_placeholder
import com.illustar0.teishucan.resources.settings_about_custom_proxy_save
import com.illustar0.teishucan.resources.settings_about_custom_proxy_unset
import com.illustar0.teishucan.resources.settings_about_summary
import com.illustar0.teishucan.resources.settings_about_update_channel
import com.illustar0.teishucan.resources.settings_about_updates_section
import com.illustar0.teishucan.resources.settings_account_id
import com.illustar0.teishucan.resources.settings_account_sheet_title
import com.illustar0.teishucan.resources.settings_auto_check_update
import com.illustar0.teishucan.resources.settings_auto_check_update_summary
import com.illustar0.teishucan.resources.settings_cache_cleared
import com.illustar0.teishucan.resources.settings_class_reminder
import com.illustar0.teishucan.resources.settings_class_reminder_entry_summary
import com.illustar0.teishucan.resources.settings_class_reminder_lead_minutes
import com.illustar0.teishucan.resources.settings_class_reminder_missing_permission
import com.illustar0.teishucan.resources.settings_class_reminder_off
import com.illustar0.teishucan.resources.settings_clear_cache
import com.illustar0.teishucan.resources.settings_clear_cache_summary
import com.illustar0.teishucan.resources.settings_diagnostics
import com.illustar0.teishucan.resources.settings_diagnostics_summary
import com.illustar0.teishucan.resources.settings_diagnostics_summary_local_build
import com.illustar0.teishucan.resources.settings_electricity
import com.illustar0.teishucan.resources.settings_electricity_count
import com.illustar0.teishucan.resources.settings_electricity_summary
import com.illustar0.teishucan.resources.settings_external_links
import com.illustar0.teishucan.resources.settings_language
import com.illustar0.teishucan.resources.settings_login
import com.illustar0.teishucan.resources.settings_login_summary
import com.illustar0.teishucan.resources.settings_logout
import com.illustar0.teishucan.resources.settings_requires_login
import com.illustar0.teishucan.resources.settings_section_campus
import com.illustar0.teishucan.resources.settings_section_data
import com.illustar0.teishucan.resources.settings_section_general
import com.illustar0.teishucan.resources.settings_section_other
import com.illustar0.teishucan.resources.settings_show_update_badge
import com.illustar0.teishucan.resources.settings_show_update_badge_summary
import com.illustar0.teishucan.resources.settings_start_destination
import com.illustar0.teishucan.resources.settings_theme
import com.illustar0.teishucan.resources.settings_theme_follow_system
import com.illustar0.teishucan.resources.settings_theme_summary
import com.illustar0.teishucan.resources.theme_mode_dark
import com.illustar0.teishucan.resources.theme_mode_light
import com.illustar0.teishucan.resources.update_channel_custom
import com.illustar0.teishucan.resources.update_channel_official
import com.illustar0.teishucan.resources.update_channel_proxy_7ed
import com.illustar0.teishucan.ui.component.DestructiveConfirmDialog
import com.illustar0.teishucan.ui.component.LabeledDetailRow
import com.illustar0.teishucan.ui.component.OutcomeHaptics
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.component.formatByteSize
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.InlineBadgeSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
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
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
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

/** Next 符号的箭头只占符号框的一部分；与 ArrowPreference 一样，占位保持 [ArrowWidth] × [ArrowHeight]，按这个更大的框绘制。 */
private val ArrowSymbolSize = DpSize(width = 12.dp, height = 32.dp)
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
    // 切换语言会触发宿主重建根组合，进入组合时读取一次即可。
    val appLanguage = remember { currentAppLanguage() }
    val settingsViewModel = metroViewModel<SettingsViewModel>()
    val classReminderViewModel = metroViewModel<ClassReminderViewModel>()
    val meterCount by settingsViewModel.meterCount.collectAsStateWithLifecycle()
    val cacheSizeBytes by settingsViewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val classReminder by classReminderViewModel.state.collectAsStateWithLifecycle()
    val portrait by settingsViewModel.portrait.collectAsStateWithLifecycle()
    val localeTag = LocalLocale.current.toLanguageTag()
    val snackbarHostState = remember { SnackbarHostState() }
    val cacheClearedMessage = stringResource(Res.string.settings_cache_cleared)

    // 用户可能刚从二级页或系统设置回来，同步提醒权限状态与最新缓存体积。
    LifecycleResumeEffect(settingsViewModel, classReminderViewModel, localeTag) {
        settingsViewModel.refreshCacheSize()
        classReminderViewModel.checkEnvironment(localeTag)
        onPauseOrDispose {}
    }

    OutcomeHaptics(
        outcomes = settingsViewModel.cacheClearOutcomes,
        onSucceed = { snackbarHostState.showSnackbar(cacheClearedMessage) },
    )

    val formattedCacheSize = remember(cacheSizeBytes) {
        cacheSizeBytes?.let(::formatByteSize)
    }
    val accountSummary = remember(signedIn, portrait) {
        signedIn?.let {
            SignedInAccountSummary(account = it.account, profile = it.profile, portrait = portrait)
        }
    }

    SettingsPage(
        signedIn = accountSummary,
        themeMode = themeMode,
        appPreferences = appPreferences,
        isUpdateAvailable = isUpdateAvailable,
        isUpdateSupported = settingsViewModel.isUpdateSupported,
        isSelfInstallUpdateSupported = settingsViewModel.isSelfInstallUpdateSupported,
        onAppPreferencesUpdate = onAppPreferencesUpdate,
        appLanguage = appLanguage,
        onAppLanguageChange = ::applyAppLanguage,
        isClassReminderSupported = classReminderViewModel.isSupported,
        classReminder = classReminder,
        meterCount = meterCount,
        isDiagnosticsSupported = settingsViewModel.isDiagnosticsSupported,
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
    isUpdateSupported: Boolean,
    isSelfInstallUpdateSupported: Boolean,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    appLanguage: AppLanguage,
    onAppLanguageChange: (AppLanguage) -> Unit,
    isClassReminderSupported: Boolean,
    classReminder: ClassReminderSettingsState?,
    meterCount: Int?,
    isDiagnosticsSupported: Boolean,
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
    val displayVersion = GeneratedAppBuildInfo.VERSION_NAME.substringBefore('+')

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.destination_settings),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
            )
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
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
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
                    isClassReminderSupported = isClassReminderSupported,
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
                    isDiagnosticsSupported = isDiagnosticsSupported,
                    isDiagnosticsEnabled = appPreferences.isDiagnosticsEnabled,
                    cacheSizeText = cacheSizeText,
                    onDiagnosticsChange = { isEnabled ->
                        onAppPreferencesUpdate { it.copy(isDiagnosticsEnabled = isEnabled) }
                    },
                    onClearCache = { isClearCacheVisible = true },
                )
            }
            if (isUpdateSupported) {
                item(key = "updates") {
                    UpdateSettingsSection(
                        appPreferences = appPreferences,
                        isSelfInstallUpdateSupported = isSelfInstallUpdateSupported,
                        onAppPreferencesUpdate = onAppPreferencesUpdate,
                        onOpenCustomProxyDialog = { isCustomProxyDialogVisible = true },
                    )
                }
            }
            item(key = "other") {
                SettingsSection(title = Res.string.settings_section_other) {
                    ValueArrowPreference(
                        title = stringResource(Res.string.settings_about),
                        summary = stringResource(Res.string.settings_about_summary),
                        value = displayVersion,
                        showBadge = isUpdateSupported && isUpdateAvailable && appPreferences.isUpdateBadgeEnabled,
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
            title = stringResource(Res.string.logout_title),
            summary = stringResource(Res.string.logout_summary),
            confirmText = stringResource(Res.string.settings_logout),
            onConfirm = onLogout,
            onDismissRequest = { isLogoutVisible = false },
        )
        DestructiveConfirmDialog(
            show = isClearCacheVisible,
            title = stringResource(Res.string.clear_cache_title),
            summary = stringResource(Res.string.clear_cache_summary),
            confirmText = stringResource(Res.string.clear_cache_confirm),
            onConfirm = onClearCache,
            onDismissRequest = { isClearCacheVisible = false },
        )
        if (isUpdateSupported && isSelfInstallUpdateSupported) {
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
                        text = stringResource(Res.string.settings_login),
                        style = MiuixTheme.textStyles.headline1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                    )
                    Text(
                        text = stringResource(Res.string.settings_login_summary),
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
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ContactsCircle),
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
        painter = rememberSymbolPainter(MiuixIcons.Symbol.Next, weight = SymbolWeights.Light),
        contentDescription = null,
        modifier = Modifier
            .size(width = ArrowWidth, height = ArrowHeight)
            .wrapContentSize(unbounded = true)
            .size(ArrowSymbolSize)
            .then(if (isRtl) Modifier.graphicsLayer { scaleX = -1f } else Modifier),
        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantActions),
    )
}

@Composable
private fun SettingsSection(
    title: StringResource,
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
    isClassReminderSupported: Boolean,
    classReminder: ClassReminderSettingsState?,
    meterCount: Int?,
    onOpenClassReminderSettings: () -> Unit,
    onOpenElectricitySettings: () -> Unit,
) {
    SettingsSection(title = Res.string.settings_section_campus) {
        if (isClassReminderSupported) {
            val reminderSummary = when {
                !isSignedIn -> stringResource(Res.string.settings_requires_login)
                classReminder != null && classReminder.isEnabled && classReminder.missingAccess.isNotEmpty() ->
                    stringResource(Res.string.settings_class_reminder_missing_permission)
                else -> stringResource(Res.string.settings_class_reminder_entry_summary)
            }
            val reminderValue = when {
                !isSignedIn || classReminder == null -> null
                classReminder.isEnabled ->
                    stringResource(Res.string.settings_class_reminder_lead_minutes, classReminder.leadTime.minutes)
                else -> stringResource(Res.string.settings_class_reminder_off)
            }
            ValueArrowPreference(
                title = stringResource(Res.string.settings_class_reminder),
                summary = reminderSummary,
                value = reminderValue,
                enabled = isSignedIn,
                onClick = onOpenClassReminderSettings,
            )
        }

        val electricitySummary = if (isSignedIn) {
            stringResource(Res.string.settings_electricity_summary)
        } else {
            stringResource(Res.string.settings_requires_login)
        }
        val electricityValue = if (isSignedIn && meterCount != null && meterCount > 0) {
            stringResource(Res.string.settings_electricity_count, meterCount)
        } else {
            null
        }
        ValueArrowPreference(
            title = stringResource(Res.string.settings_electricity),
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
    val overlayBackdrop = LocalOverlayBackdrop.current
    SettingsSection(title = Res.string.settings_section_general) {
        ValueArrowPreference(
            title = stringResource(Res.string.settings_theme),
            summary = stringResource(Res.string.settings_theme_summary),
            value = stringResource(themeMode.settingsLabelRes),
            onClick = onOpenThemeSettings,
        )
        GlassDropdownPreference(
            title = stringResource(Res.string.settings_start_destination),
            items = StartDestination.entries.map { stringResource(it.labelRes) },
            selectedIndex = appPreferences.startDestination.ordinal,
            backdrop = overlayBackdrop,
            onSelectedIndexChange = { index ->
                onAppPreferencesUpdate { it.copy(startDestination = StartDestination.entries[index]) }
            },
        )
        GlassDropdownPreference(
            title = stringResource(Res.string.settings_language),
            items = AppLanguage.entries.map { stringResource(it.labelRes) },
            selectedIndex = appLanguage.ordinal,
            backdrop = overlayBackdrop,
            onSelectedIndexChange = { index -> onAppLanguageChange(AppLanguage.entries[index]) },
        )
        if (PlatformCapabilities.isInAppBrowserSupported) {
            GlassDropdownPreference(
                title = stringResource(Res.string.settings_external_links),
                items = ExternalLinkMode.entries.map { stringResource(it.labelRes) },
                selectedIndex = appPreferences.externalLinkMode.ordinal,
                backdrop = overlayBackdrop,
                onSelectedIndexChange = { index ->
                    onAppPreferencesUpdate { it.copy(externalLinkMode = ExternalLinkMode.entries[index]) }
                },
            )
        }
    }
}

@Composable
private fun DataSettingsSection(
    isDiagnosticsSupported: Boolean,
    isDiagnosticsEnabled: Boolean,
    cacheSizeText: String?,
    onDiagnosticsChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
) {
    SettingsSection(title = Res.string.settings_section_data) {
        if (isDiagnosticsSupported) {
            // 非官方构建从不上报，开关锁定为关，不改动已保存的偏好。
            val isOfficialBuild = GeneratedAppBuildInfo.IS_OFFICIAL_BUILD
            SwitchPreference(
                checked = isDiagnosticsEnabled && isOfficialBuild,
                onCheckedChange = onDiagnosticsChange,
                title = stringResource(Res.string.settings_diagnostics),
                summary = stringResource(
                    if (isOfficialBuild) {
                        Res.string.settings_diagnostics_summary
                    } else {
                        Res.string.settings_diagnostics_summary_local_build
                    },
                ),
                enabled = isOfficialBuild,
            )
        }
        ValueArrowPreference(
            title = stringResource(Res.string.settings_clear_cache),
            summary = stringResource(Res.string.settings_clear_cache_summary),
            value = cacheSizeText,
            onClick = onClearCache,
        )
    }
}

@Composable
private fun UpdateSettingsSection(
    appPreferences: AppPreferences,
    isSelfInstallUpdateSupported: Boolean,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onOpenCustomProxyDialog: () -> Unit,
) {
    SettingsSection(title = Res.string.settings_about_updates_section) {
        SwitchPreference(
            checked = appPreferences.isAutoUpdateCheckEnabled,
            onCheckedChange = { isEnabled ->
                onAppPreferencesUpdate { it.copy(isAutoUpdateCheckEnabled = isEnabled) }
            },
            title = stringResource(Res.string.settings_auto_check_update),
            summary = stringResource(Res.string.settings_auto_check_update_summary),
        )
        SwitchPreference(
            checked = appPreferences.isUpdateBadgeEnabled,
            onCheckedChange = { isEnabled ->
                onAppPreferencesUpdate { it.copy(isUpdateBadgeEnabled = isEnabled) }
            },
            title = stringResource(Res.string.settings_show_update_badge),
            summary = stringResource(Res.string.settings_show_update_badge_summary),
        )
        if (isSelfInstallUpdateSupported) {
            GlassDropdownPreference(
                title = stringResource(Res.string.settings_about_update_channel),
                items = GithubUpdateChannel.entries.map { stringResource(it.labelRes) },
                selectedIndex = appPreferences.githubUpdateChannel.ordinal,
                backdrop = LocalOverlayBackdrop.current,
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
                    title = stringResource(Res.string.settings_about_custom_proxy),
                    summary = appPreferences.customGithubProxyUrl.ifBlank {
                        stringResource(Res.string.settings_about_custom_proxy_unset)
                    },
                    onClick = onOpenCustomProxyDialog,
                )
            }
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

    GlassDialog(
        show = show,
        backdrop = LocalOverlayBackdrop.current,
        title = stringResource(Res.string.settings_about_custom_proxy),
        onDismissRequest = onDismissRequest,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CardSpacing)) {
            GlassTextField(
                state = inputState,
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(Res.string.settings_about_custom_proxy_placeholder),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            if (hasValidationError) {
                Text(
                    text = stringResource(Res.string.settings_about_custom_proxy_invalid),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
            ) {
                GlassDialogButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(Res.string.dialog_cancel), style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val trimmed = inputState.text.toString().trim()
                        if (trimmed.isEmpty() || isValidCustomProxyUrl(trimmed)) {
                            onSave(trimmed)
                        } else {
                            hasValidationError = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(
                        text = stringResource(Res.string.settings_about_custom_proxy_save),
                        style = MiuixTheme.textStyles.button,
                    )
                }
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

    GlassBottomSheet(
        show = signedIn != null,
        backdrop = LocalOverlayBackdrop.current,
        insideMargin = BottomSheetDefaults.insideMargin,
        title = stringResource(Res.string.settings_account_sheet_title),
        onDismissRequest = onDismissRequest,
        onDismissFinished = sheet.release,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = SheetBottomPadding),
        ) {
            GlassCard {
                LabeledDetailRow(
                    label = stringResource(Res.string.home_profile_name),
                    value = shown.profile.name,
                )
                LabeledDetailRow(
                    label = stringResource(Res.string.settings_account_id),
                    value = shown.account,
                )
                LabeledDetailRow(
                    label = stringResource(Res.string.home_profile_faculty),
                    value = shown.profile.faculty,
                )
                LabeledDetailRow(
                    label = stringResource(Res.string.home_profile_identity),
                    value = shown.profile.identityType,
                )
            }
            Spacer(modifier = Modifier.height(CardSpacing))
            TextButton(
                text = stringResource(Res.string.settings_logout),
                onClick = onRequestLogout,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
            )
        }
    }
}

internal fun avatarShortName(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""
    val isCompactIdeographs = trimmed.length in IdeographTwoCharMin..IdeographTwoCharMax &&
        trimmed.all(Char::isHanIdeograph)
    return when {
        isCompactIdeographs -> trimmed.takeLast(AvatarMaxChars)
        trimmed.length <= AvatarMaxChars -> trimmed
        else -> trimmed.take(1).uppercase()
    }
}

private fun Char.isHanIdeograph(): Boolean =
    this in '\u4E00'..'\u9FFF' || this in '\u3400'..'\u4DBF' || this in '\uF900'..'\uFAFF' || this == '\u3007'

private val ThemeMode.settingsLabelRes: StringResource
    get() = when (this) {
        ThemeMode.System -> Res.string.settings_theme_follow_system
        ThemeMode.Light -> Res.string.theme_mode_light
        ThemeMode.Dark -> Res.string.theme_mode_dark
    }

private val StartDestination.labelRes: StringResource
    get() = when (this) {
        StartDestination.Home -> Res.string.destination_home
        StartDestination.Timetable -> Res.string.destination_timetable
        StartDestination.Services -> Res.string.destination_services
    }

private val ExternalLinkMode.labelRes: StringResource
    get() = when (this) {
        ExternalLinkMode.InAppCustomTabs -> Res.string.external_links_in_app
        ExternalLinkMode.SystemBrowser -> Res.string.external_links_system_browser
    }

private val GithubUpdateChannel.labelRes: StringResource
    get() = when (this) {
        GithubUpdateChannel.Official -> Res.string.update_channel_official
        GithubUpdateChannel.Proxy7ed -> Res.string.update_channel_proxy_7ed
        GithubUpdateChannel.Custom -> Res.string.update_channel_custom
    }

private val AppLanguage.labelRes: StringResource
    get() = when (this) {
        AppLanguage.System -> Res.string.language_system
        AppLanguage.English -> Res.string.language_english
        AppLanguage.Chinese -> Res.string.language_chinese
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
            isUpdateSupported = true,
            isSelfInstallUpdateSupported = true,
            onAppPreferencesUpdate = {},
            appLanguage = AppLanguage.System,
            onAppLanguageChange = {},
            isClassReminderSupported = true,
            classReminder = ClassReminderSettingsState(
                isEnabled = true,
                leadTime = ClassReminderLeadTime.Minutes30,
                missingAccess = emptyList(),
            ),
            meterCount = 2,
            isDiagnosticsSupported = true,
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
