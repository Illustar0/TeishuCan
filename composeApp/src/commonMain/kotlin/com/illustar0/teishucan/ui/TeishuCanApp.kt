package com.illustar0.teishucan.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.NavigationBarStyle
import com.illustar0.teishucan.domain.PredictiveBackAnimation
import com.illustar0.teishucan.domain.StartDestination
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.effectiveTimetableDisguise
import com.illustar0.teishucan.domain.toDeepLink
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.destination_home
import com.illustar0.teishucan.resources.destination_services
import com.illustar0.teishucan.resources.destination_settings
import com.illustar0.teishucan.resources.destination_timetable
import com.illustar0.teishucan.resources.logout_failed
import com.illustar0.teishucan.resources.navigation_rail_collapse
import com.illustar0.teishucan.resources.navigation_rail_expand
import com.illustar0.teishucan.resources.services_search_placeholder
import com.illustar0.teishucan.ui.classrooms.AvailableClassroomsRoute
import com.illustar0.teishucan.ui.component.FailureToasts
import com.illustar0.teishucan.ui.component.LocalGlassNavigationRailState
import com.illustar0.teishucan.ui.component.OutcomeHaptics
import com.illustar0.teishucan.ui.component.isWideWindow
import com.illustar0.teishucan.ui.component.liquid.LiquidGlassNavigationBar
import com.illustar0.teishucan.ui.component.predictiveback.predictiveBackNavTransition
import com.illustar0.teishucan.ui.home.HomeRoute
import com.illustar0.teishucan.ui.home.SignedOutHomePage
import com.illustar0.teishucan.ui.services.NativeService
import com.illustar0.teishucan.ui.services.ServicesRoute
import com.illustar0.teishucan.ui.services.UndergradEasRoute
import com.illustar0.teishucan.ui.settings.AboutRoute
import com.illustar0.teishucan.ui.settings.AccountViewModel
import com.illustar0.teishucan.ui.settings.ClassReminderSettingsRoute
import com.illustar0.teishucan.ui.settings.ElectricitySettingsRoute
import com.illustar0.teishucan.ui.settings.HyperOsWidgetsRoute
import com.illustar0.teishucan.ui.settings.LabSettingsRoute
import com.illustar0.teishucan.ui.settings.LoginSheet
import com.illustar0.teishucan.ui.settings.OpenSourceLicensesRoute
import com.illustar0.teishucan.ui.settings.SettingsRoute
import com.illustar0.teishucan.ui.settings.ThemeSettingsPage
import com.illustar0.teishucan.ui.settings.rememberDisplayedAccount
import com.illustar0.teishucan.ui.theme.BlurredBar
import com.illustar0.teishucan.ui.theme.LocalIsBlurEnabled
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import com.illustar0.teishucan.ui.timetable.TimetableRoute
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavController
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.gesture.PredictiveBackHandler
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.utils.springAnimateToPage

@Serializable
internal sealed interface Route : NavKey {
    /** 是否需要登录才能访问；未登录或会话失效时会从返回栈移除。 */
    val requiresSignIn: Boolean
        get() = false

    @Serializable
    data object Main : Route

    @Serializable
    data object ThemeSettings : Route

    @Serializable
    data object ClassReminderSettings : Route {
        override val requiresSignIn: Boolean
            get() = true
    }

    @Serializable
    data object ElectricitySettings : Route {
        override val requiresSignIn: Boolean
            get() = true
    }

    @Serializable
    data object UndergradEas : Route {
        override val requiresSignIn: Boolean
            get() = true
    }

    @Serializable
    data object AvailableClassrooms : Route {
        override val requiresSignIn: Boolean
            get() = true
    }

    @Serializable
    data object LabSettings : Route

    @Serializable
    data object HyperOsWidgets : Route

    @Serializable
    data object About : Route

    @Serializable
    data object OpenSourceLicenses : Route
}

private fun NativeService.toRoute(): Route = when (this) {
    NativeService.UndergradEas -> Route.UndergradEas
    NativeService.AvailableClassrooms -> Route.AvailableClassrooms
}

internal enum class AppDestination(
    val labelRes: StringResource,
    val icon: ImageVector,
    val requiresSignIn: Boolean,
) {
    Home(Res.string.destination_home, MiuixIcons.Symbol.HomeScreen.toImageVector(), requiresSignIn = false),
    Timetable(Res.string.destination_timetable, MiuixIcons.Symbol.Months.toImageVector(), requiresSignIn = true),
    Services(Res.string.destination_services, MiuixIcons.Symbol.GridView.toImageVector(), requiresSignIn = true),
    Settings(Res.string.destination_settings, MiuixIcons.Symbol.Settings.toImageVector(), requiresSignIn = false),
}

internal fun StartDestination.toAppDestination(isSignedOut: Boolean): AppDestination =
    toDeepLink().toAppDestination(isSignedOut)

internal fun AppDeepLink.toAppDestination(isSignedOut: Boolean): AppDestination {
    if (isSignedOut && requiresSignIn) return AppDestination.Home
    return when (this) {
        AppDeepLink.Home,
        AppDeepLink.CampusCardRecharge,
        -> AppDestination.Home

        AppDeepLink.Timetable -> AppDestination.Timetable
        AppDeepLink.Services,
        AppDeepLink.AvailableClassrooms,
        AppDeepLink.UndergradEas,
        -> AppDestination.Services

        AppDeepLink.Settings,
        AppDeepLink.Electricity,
        -> AppDestination.Settings
    }
}

internal fun AppDeepLink.toSecondaryRoutes(isSignedOut: Boolean): List<Route> {
    if (isSignedOut && requiresSignIn) return emptyList()
    return when (this) {
        // 空闲教室隶属于本科教务，深链直达时补全父级页面，返回时顺着层级退回本科教务。
        AppDeepLink.AvailableClassrooms -> listOf(Route.UndergradEas, Route.AvailableClassrooms)
        AppDeepLink.UndergradEas -> listOf(Route.UndergradEas)
        AppDeepLink.Electricity -> listOf(Route.ElectricitySettings)
        AppDeepLink.Home,
        AppDeepLink.CampusCardRecharge,
        AppDeepLink.Timetable,
        AppDeepLink.Services,
        AppDeepLink.Settings,
        -> emptyList()
    }
}

internal fun AppDeepLink.opensCampusCardRecharge(isSignedOut: Boolean): Boolean =
    !isSignedOut && this == AppDeepLink.CampusCardRecharge

private val SignedOutDestinations = AppDestination.entries.filterNot(AppDestination::requiresSignIn)
private val FallbackCardCornerRadius = 32.dp
private const val TransitionDimAmount = 0.5f
private val GlassNavigationBarHorizontalPadding = 24.dp

@Composable
fun TeishuCanApp(
    themeSettings: ThemeSettings,
    onThemeSettingsUpdate: ((ThemeSettings) -> ThemeSettings) -> Unit,
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    isSignedOut: Boolean,
    requestedLink: AppDeepLink?,
    onRequestedLinkOpen: () -> Unit,
) {
    val navController = rememberNavController<Route>(Route.Main)
    var isCampusCardRechargeRequested by rememberSaveable {
        mutableStateOf(requestedLink?.opensCampusCardRecharge(isSignedOut) == true)
    }
    // 会话中途失效或恢复状态时已处于未登录态，需清退返回栈中依赖登录的页面与待展开的充值请求。
    LaunchedEffect(navController, isSignedOut) {
        if (isSignedOut) {
            isCampusCardRechargeRequested = false
            navController.backStack.removeAll { it is Route && it.requiresSignIn }
        }
    }
    // 保存在 NavDisplay 外层：冷启动时打开要求的页面或默认起始页，状态恢复或从子页面返回时留在原标签页。
    var destination by rememberSaveable {
        val initialLink = requestedLink ?: appPreferences.startDestination.toDeepLink()
        mutableStateOf(initialLink.toAppDestination(isSignedOut))
    }
    // 应用冷启动或已在前台时收到深链请求：先归位到主分页，再按层级压入目标二级页面。
    val markRequestedLinkOpen by rememberUpdatedState(onRequestedLinkOpen)
    LaunchedEffect(requestedLink, isSignedOut) {
        val requested = requestedLink ?: return@LaunchedEffect
        navController.backStack.removeAll { it != Route.Main }
        destination = requested.toAppDestination(isSignedOut)
        requested.toSecondaryRoutes(isSignedOut).forEach(navController::push)
        if (requested.opensCampusCardRecharge(isSignedOut)) {
            isCampusCardRechargeRequested = true
        }
        markRequestedLinkOpen()
    }
    val navigate: (Route) -> Unit = { route ->
        // 转场期间入口仍可点击，而返回栈不接受重复的键。
        if (navController.backStack.last() != route) {
            navController.push(route)
        }
    }
    val predictiveBackAnimation =
        themeSettings.effectivePredictiveBackAnimation(PlatformCapabilities.isPredictiveBackSupported)
    val transition = remember(predictiveBackAnimation, themeSettings.predictiveBackExitDirection) {
        predictiveBackNavTransition(
            animation = predictiveBackAnimation,
            exitDirection = themeSettings.predictiveBackExitDirection,
        )
    }
    val navCornerRadius = rememberNavSystemCornerRadius()
    val roundsAllCorners = when (predictiveBackAnimation) {
        PredictiveBackAnimation.Aosp,
        PredictiveBackAnimation.Scale,
        PredictiveBackAnimation.Classic,
        -> true

        PredictiveBackAnimation.None,
        PredictiveBackAnimation.Miuix,
        -> false
    }
    val backdropColor = MiuixTheme.colorScheme.surface
    val effects = remember(navCornerRadius, roundsAllCorners, backdropColor) {
        NavDisplayEffects(
            enableCornerClip = true,
            cornerClipRadius = if (roundsAllCorners && navCornerRadius <= 0.dp) {
                FallbackCardCornerRadius
            } else {
                navCornerRadius
            },
            cornerClipMode = if (roundsAllCorners) NavCornerClipMode.All else NavCornerClipMode.Leading,
            dimAmount = TransitionDimAmount,
            backdropColor = backdropColor,
            blockInputDuringTransition = false,
        )
    }
    val isPredictiveBackDisabled = predictiveBackAnimation == PredictiveBackAnimation.None

    OverlayHost {
        NavDisplay(
            navController = navController,
            transition = transition,
            effects = effects,
        ) {
            entry<Route.Main> {
                MainScreen(
                    themeMode = themeSettings.mode,
                    navigationBarStyle = themeSettings.effectiveNavigationBarStyle(
                        PlatformCapabilities.isShaderEffectSupported,
                    ),
                    appPreferences = appPreferences,
                    onAppPreferencesUpdate = onAppPreferencesUpdate,
                    destination = destination,
                    isCampusCardRechargeRequested = isCampusCardRechargeRequested,
                    onCampusCardRechargeRequestOpen = { isCampusCardRechargeRequested = false },
                    onNavigate = navigate,
                    onDestinationChange = { destination = it },
                )
            }
            entry<Route.ThemeSettings> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                ThemeSettingsPage(
                    settings = themeSettings,
                    onUpdate = onThemeSettingsUpdate,
                    onBack = { navController.pop() },
                )
            }
            entry<Route.ClassReminderSettings> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                ClassReminderSettingsRoute(onBack = { navController.pop() })
            }
            entry<Route.ElectricitySettings> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                ElectricitySettingsRoute(onBack = { navController.pop() })
            }
            entry<Route.UndergradEas> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                UndergradEasRoute(
                    onOpenNative = { service -> navigate(service.toRoute()) },
                    onBack = { navController.pop() },
                )
            }
            entry<Route.AvailableClassrooms> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                AvailableClassroomsRoute(onBack = { navController.pop() })
            }
            entry<Route.LabSettings> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                LabSettingsRoute(
                    appPreferences = appPreferences,
                    onAppPreferencesUpdate = onAppPreferencesUpdate,
                    onOpenHyperOsWidgets = { navigate(Route.HyperOsWidgets) },
                    onBack = { navController.pop() },
                )
            }
            entry<Route.HyperOsWidgets> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                HyperOsWidgetsRoute(
                    onBack = { navController.pop() },
                    onOpenElectricitySettings = {
                        if (isSignedOut) {
                            navController.backStack.removeAll { it != Route.Main }
                        } else {
                            navigate(Route.ElectricitySettings)
                        }
                    },
                )
            }
            entry<Route.About> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                AboutRoute(
                    appPreferences = appPreferences,
                    onAppPreferencesUpdate = onAppPreferencesUpdate,
                    onBack = { navController.pop() },
                    onOpenOpenSourceLicenses = { navigate(Route.OpenSourceLicenses) },
                )
            }
            entry<Route.OpenSourceLicenses> {
                CommitOnlyBackHandler(
                    enabled = isPredictiveBackDisabled,
                    onCommit = { navController.pop() },
                )
                OpenSourceLicensesRoute(onBack = { navController.pop() })
            }
        }
    }
}

/**
 * 最外层的 Scaffold，承载所有页面的弹层与对话框，并把 [content] 录成 [LocalOverlayBackdrop] 供玻璃弹层采样。
 * 弹层宿主在录制的 Box 之外，弹层采样不到自己。
 */
@Composable
private fun OverlayHost(content: @Composable () -> Unit) {
    val overlayBackdrop = rememberBlurBackdrop()
    Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0)) {
        Box(modifier = Modifier.fillMaxSize().blurSource(overlayBackdrop)) {
            CompositionLocalProvider(LocalOverlayBackdrop provides overlayBackdrop, content = content)
        }
    }
}

/** 关闭预测性返回时覆盖 [NavDisplay] 的手势处理：滑动期间页面不跟手，仅在手势确认返回时出栈。 */
@Composable
private fun CommitOnlyBackHandler(enabled: Boolean, onCommit: () -> Unit) {
    PredictiveBackHandler(
        enabled = enabled,
        onProgress = { events -> events.collect() },
        onCommit = onCommit,
        onCancel = {},
    )
}

@Composable
private fun MainScreen(
    themeMode: ThemeMode,
    navigationBarStyle: NavigationBarStyle,
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    destination: AppDestination,
    isCampusCardRechargeRequested: Boolean,
    onCampusCardRechargeRequestOpen: () -> Unit,
    onNavigate: (Route) -> Unit,
    onDestinationChange: (AppDestination) -> Unit,
) {
    val appViewModel = metroViewModel<AppViewModel>()
    val accountViewModel = metroViewModel<AccountViewModel>()
    val isUpdateAvailable by appViewModel.isUpdateAvailable.collectAsStateWithLifecycle()
    val showUpdateBadge = isUpdateAvailable && appPreferences.isUpdateBadgeEnabled
    // 启动屏等到会话恢复完才放行，这里不会再看到 Restoring。
    val account by accountViewModel.account.collectAsStateWithLifecycle()
    val signedIn = account as? AccountState.SignedIn
    val displayedAccount = rememberDisplayedAccount(
        signedIn = signedIn,
        mask = appPreferences.privacyMask,
        isAvatarMasked = appPreferences.isAvatarMasked,
    )
    val timetableDisguise = appPreferences.effectiveTimetableDisguise
    val onLoginClick = accountViewModel::startLogin
    // 用 State 持有最新分页列表，确保 LaunchedEffect 与 Pager 回调在登录态切换时始终读取最新列表，避免越界。
    val destinations by rememberUpdatedState(
        if (signedIn == null) SignedOutDestinations else AppDestination.entries,
    )
    val pagerState = rememberPagerState(
        initialPage = destinations.indexOf(destination).coerceAtLeast(0),
        pageCount = { destinations.size },
    )
    val recordDestination by rememberUpdatedState(onDestinationChange)
    LaunchedEffect(pagerState) {
        snapshotFlow { destinations[pagerState.settledPage.coerceAtMost(destinations.lastIndex)] }
            .collect { recordDestination(it) }
    }
    // 分页停稳后会记成 destination，这里只在外部改了 destination 时才跳过去。
    LaunchedEffect(pagerState, destination) {
        val page = destinations.indexOf(destination)
        if (page >= 0 && page != pagerState.settledPage) pagerState.scrollToPage(page)
    }
    val coroutineScope = rememberCoroutineScope()
    // 退出登录导致分页减少时，pagerState.targetPage 要到布局阶段才会收敛到新范围内，组合阶段需先截断防越界。
    val selectedDestination = destinations[pagerState.targetPage.coerceAtMost(destinations.lastIndex)]
    var isServiceSearchExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedDestination, signedIn) {
        if (selectedDestination != AppDestination.Services || signedIn == null) {
            isServiceSearchExpanded = false
        }
    }
    val isPagerSwipeEnabled = !(selectedDestination == AppDestination.Services && isServiceSearchExpanded)
    // 液态玻璃底栏在宽屏上也悬浮在底部，其余样式在宽屏上改用侧边导航。
    val isWideWindow = isWideWindow()
    val useGlassRail = isWideWindow && navigationBarStyle == NavigationBarStyle.Glass
    val useClassicRail = isWideWindow && navigationBarStyle == NavigationBarStyle.Classic
    val useNavigationRail = useGlassRail || useClassicRail
    val useGlassBottomBar = !useNavigationRail && navigationBarStyle == NavigationBarStyle.Glass
    val onDestinationSelect: (AppDestination) -> Unit = { destination ->
        val page = destinations.indexOf(destination)
        coroutineScope.launch {
            if (useNavigationRail) pagerState.scrollToPage(page) else pagerState.springAnimateToPage(page)
        }
    }
    // 底栏和玻璃侧栏盖在内容之上，采样这一层；经典侧边导航在内容旁边，不需要。
    val backdrop = rememberBlurBackdrop(LocalIsBlurEnabled.current && !useClassicRail)
    val railState = rememberNavigationRailState()
    val glassRailState = rememberGlassNavigationRailState()

    Scaffold(
        bottomBar = {
            if (!useNavigationRail) {
                AppBottomBar(
                    destinations = destinations,
                    selectedDestination = selectedDestination,
                    onDestinationSelect = onDestinationSelect,
                    style = navigationBarStyle,
                    showUpdateBadge = showUpdateBadge,
                    backdrop = backdrop,
                    isGlassVisible = !isServiceSearchExpanded,
                    onTrailingSearchClick = if (selectedDestination == AppDestination.Services) {
                        { isServiceSearchExpanded = true }
                    } else {
                        null
                    },
                )
            }
        },
    ) { innerPadding ->
        val bottomPadding = innerPadding.calculateBottomPadding()

        Row(modifier = Modifier.fillMaxSize().blurSource(backdrop)) {
            if (useClassicRail) {
                NavigationRail(
                    state = railState,
                    expandContentDescription = stringResource(Res.string.navigation_rail_expand),
                    collapseContentDescription = stringResource(Res.string.navigation_rail_collapse),
                ) {
                    destinations.forEach { destination ->
                        NavigationRailItem(
                            selected = destination == selectedDestination,
                            onClick = { onDestinationSelect(destination) },
                            icon = destination.icon,
                            label = stringResource(destination.labelRes),
                            badge = destination.updateBadgeOrNull(showUpdateBadge),
                        )
                    }
                }
            }
            AppPager(
                pagerState = pagerState,
                destinationAt = { page -> destinations[page] },
                isUserScrollEnabled = isPagerSwipeEnabled,
                glassRailState = glassRailState.takeIf { useGlassRail },
                modifier = Modifier
                    .weight(1f)
                    // 侧边导航覆盖起始侧安全区，显式消费掉避免子页面顶栏重复避让。
                    .then(
                        if (useClassicRail) {
                            Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                        } else {
                            Modifier
                        },
                    )
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            if (useClassicRail) WindowInsetsSides.End else WindowInsetsSides.Horizontal,
                        ),
                    )
                    .then(if (useGlassRail) Modifier.clearOfGlassRail(glassRailState) else Modifier),
            ) { destination ->
                when (destination) {
                    AppDestination.Home -> if (displayedAccount == null) {
                        SignedOutHomePage(onLoginClick = onLoginClick, bottomPadding = bottomPadding)
                    } else {
                        HomeRoute(
                            profile = displayedAccount.profile,
                            onOpenElectricitySettings = { onNavigate(Route.ElectricitySettings) },
                            bottomPadding = bottomPadding,
                            timetableDisguise = timetableDisguise,
                            isRechargeRequested = isCampusCardRechargeRequested,
                            onRechargeRequestOpen = onCampusCardRechargeRequestOpen,
                        )
                    }

                    AppDestination.Timetable -> TimetableRoute(
                        bottomPadding = bottomPadding,
                        timetableDisguise = timetableDisguise,
                    )

                    AppDestination.Services -> ServicesRoute(
                        onOpenNative = { service -> onNavigate(service.toRoute()) },
                        bottomPadding = bottomPadding,
                        isSearchExpanded = isServiceSearchExpanded,
                        onSearchExpandedChange = { isServiceSearchExpanded = it },
                        showTopBarSearchButton = !useGlassBottomBar,
                    )

                    AppDestination.Settings -> SettingsRoute(
                        signedIn = displayedAccount,
                        themeMode = themeMode,
                        appPreferences = appPreferences,
                        isUpdateAvailable = isUpdateAvailable,
                        onAppPreferencesUpdate = onAppPreferencesUpdate,
                        onLoginClick = onLoginClick,
                        onLogout = accountViewModel::logout,
                        onOpenClassReminderSettings = { onNavigate(Route.ClassReminderSettings) },
                        onOpenElectricitySettings = { onNavigate(Route.ElectricitySettings) },
                        onOpenThemeSettings = { onNavigate(Route.ThemeSettings) },
                        onOpenLabSettings = { onNavigate(Route.LabSettings) },
                        onOpenAbout = { onNavigate(Route.About) },
                        bottomPadding = bottomPadding,
                    )
                }
            }
        }
        if (useGlassRail) {
            GlassNavigationRail(
                items = destinations.toGlassNavigationItems(showUpdateBadge),
                selectedIndex = destinations.indexOf(selectedDestination),
                onSelect = { index -> onDestinationSelect(destinations[index]) },
                backdrop = backdrop,
                state = glassRailState,
                expandContentDescription = stringResource(Res.string.navigation_rail_expand),
                collapseContentDescription = stringResource(Res.string.navigation_rail_collapse),
            )
        }
        FailureToasts(appViewModel.refreshFailure)
        FailureToasts(appViewModel.updateFailure)
        FailureToasts(accountViewModel.logoutFailure, fallbackMessage = Res.string.logout_failed)
        // 放在分页器之上，因为登录成功后打开它的页面会被替换。
        OutcomeHaptics(accountViewModel.loginOutcomes)
        LoginSheet(
            attempt = accountViewModel.login,
            passwordSave = accountViewModel.pendingPasswordSave,
            isSystemPasswordManagerSupported = accountViewModel.isSystemPasswordManagerSupported,
            onSavePassword = accountViewModel::savePendingPassword,
            onSubmitCredentials = accountViewModel::submitCredentials,
            onChooseSavedPassword = accountViewModel::chooseSavedPassword,
            onSendMfaCode = accountViewModel::sendMfaCode,
            onVerifyMfa = accountViewModel::verifyMfa,
            onLeaveMfa = accountViewModel::leaveMfa,
            onDismissRequest = accountViewModel::cancelLogin,
        )
    }
}

@Composable
private fun AppBottomBar(
    destinations: List<AppDestination>,
    selectedDestination: AppDestination,
    onDestinationSelect: (AppDestination) -> Unit,
    style: NavigationBarStyle,
    showUpdateBadge: Boolean,
    backdrop: LayerBackdrop?,
    isGlassVisible: Boolean,
    onTrailingSearchClick: (() -> Unit)?,
) {
    when (style) {
        NavigationBarStyle.Glass -> GlassNavigationBar(
            items = destinations.toGlassNavigationItems(showUpdateBadge),
            selectedIndex = destinations.indexOf(selectedDestination),
            onSelect = { index -> onDestinationSelect(destinations[index]) },
            backdrop = backdrop,
            visible = isGlassVisible,
            trailingAction = if (onTrailingSearchClick != null) {
                {
                    GlassIconButton(
                        onClick = onTrailingSearchClick,
                        backdrop = backdrop,
                        material = GlassNavigationBarDefaults.material(),
                        size = GlassNavigationBarDefaults.Height,
                        fill = MiuixTheme.colorScheme.surfaceContainer,
                        stroke = GlassNavigationBarDefaults.stroke(),
                        shadow = GlassShadows.Float,
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                            contentDescription = stringResource(Res.string.services_search_placeholder),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GlassNavigationBarHorizontalPadding),
        )

        NavigationBarStyle.Classic -> BlurredBar(backdrop) { containerColor ->
            NavigationBar(color = containerColor) {
                destinations.forEach { destination ->
                    NavigationBarItem(
                        selected = destination == selectedDestination,
                        onClick = { onDestinationSelect(destination) },
                        icon = destination.icon,
                        label = stringResource(destination.labelRes),
                        badge = destination.updateBadgeOrNull(showUpdateBadge),
                    )
                }
            }
        }

        // 底栏只在自身尺寸变化时重新计算标签宽度，标签数变化需要新建底栏。
        NavigationBarStyle.LiquidGlass -> key(destinations.size) {
            LiquidGlassNavigationBar(
                items = destinations.map { NavigationItem(stringResource(it.labelRes), it.icon) },
                selectedIndex = destinations.indexOf(selectedDestination),
                onItemClick = { index -> onDestinationSelect(destinations[index]) },
                backdrop = backdrop,
                isLiquidGlass = backdrop != null,
                badge = { index -> destinations[index].updateBadgeOrNull(showUpdateBadge) },
            )
        }
    }
}

private val UpdateDotBadge: @Composable () -> Unit = { Badge() }

private fun AppDestination.updateBadgeOrNull(showUpdateBadge: Boolean): (@Composable () -> Unit)? =
    if (this == AppDestination.Settings && showUpdateBadge) UpdateDotBadge else null

@Composable
private fun List<AppDestination>.toGlassNavigationItems(showUpdateBadge: Boolean): List<GlassNavigationItem> =
    map { destination ->
        GlassNavigationItem(
            icon = destination.icon,
            label = stringResource(destination.labelRes),
            badge = destination.updateBadgeOrNull(showUpdateBadge),
        )
    }

@Composable
private fun AppPager(
    pagerState: PagerState,
    destinationAt: (page: Int) -> AppDestination,
    isUserScrollEnabled: Boolean,
    glassRailState: GlassNavigationRailState?,
    modifier: Modifier = Modifier,
    pageContent: @Composable (AppDestination) -> Unit,
) {
    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = PagerNavigationSpringSpec,
    )
    HorizontalPager(
        state = pagerState,
        modifier = modifier.pagerGestureOverride(
            pagerState = pagerState,
            flingBehavior = flingBehavior,
            enabled = isUserScrollEnabled,
        ),
        verticalAlignment = Alignment.Top,
        userScrollEnabled = false,
        flingBehavior = flingBehavior,
        pageNestedScrollConnection = PagerGestureNestedScrollConnection,
        overscrollEffect = null,
        // 登录或退出改变导航项时，让用户留在同一页。
        key = destinationAt,
    ) { page ->
        CompositionLocalProvider(LocalGlassNavigationRailState provides glassRailState) {
            pageContent(destinationAt(page))
        }
    }
}

/** 让出展开的玻璃侧栏占据的起始侧宽度。形变进度在布局阶段读取，形变时只重新布局，不重组页面。 */
private fun Modifier.clearOfGlassRail(state: GlassNavigationRailState): Modifier = layout { measurable, constraints ->
    val panelWidth = GlassNavigationRailDefaults.Margin + GlassNavigationRailDefaults.ExpandedWidth
    val start = (panelWidth * state.progress).roundToPx().coerceIn(0, constraints.maxWidth)
    val placeable = measurable.measure(constraints.offset(horizontal = -start))
    layout(placeable.width + start, placeable.height) {
        placeable.placeRelative(start, 0)
    }
}
