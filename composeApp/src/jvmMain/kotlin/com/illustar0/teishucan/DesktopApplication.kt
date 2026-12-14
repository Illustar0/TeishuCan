package com.illustar0.teishucan

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.FileLogWriter
import com.illustar0.teishucan.di.JvmAppGraph
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.platform.PlatformAppIcon
import com.illustar0.teishucan.platform.SentryLogWriter
import com.illustar0.teishucan.platform.selectedAppLanguage
import com.illustar0.teishucan.reminder.MacClassReminderNotificationDelegate
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.app_name
import com.illustar0.teishucan.ui.MainViewModel
import com.illustar0.teishucan.ui.StartupState
import com.illustar0.teishucan.ui.TeishuCanApp
import com.illustar0.teishucan.ui.component.ToastHost
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.rememberDayNightColors
import com.illustar0.teishucan.widget.widgetPaletteOf
import dev.nucleusframework.application.DecoratedWindow
import dev.nucleusframework.application.nucleusApplication
import dev.nucleusframework.core.runtime.Platform
import dev.nucleusframework.widget.ExperimentalNucleusWidgetApi
import dev.nucleusframework.widget.macos.WidgetCenter
import dev.nucleusframework.window.DecoratedWindowScope
import dev.nucleusframework.window.NucleusDecoratedWindowTheme
import dev.nucleusframework.window.TitleBar
import dev.nucleusframework.window.WindowScaffold
import dev.nucleusframework.window.styling.TitleBarColors
import dev.nucleusframework.window.styling.TitleBarMetrics
import dev.nucleusframework.window.styling.TitleBarStyle
import dev.nucleusframework.window.tao.v2.WindowBoundsProvider
import dev.nucleusframework.window.tao.v2.WindowPositionProvider
import dev.nucleusframework.window.tao.v2.WindowSizeProvider
import dev.nucleusframework.window.tao.v2.rememberWindowState
import dev.zacsweers.metro.createGraph
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 首次打开时够宽，直接用上侧边导航栏的宽屏布局。 */
private val InitialWindowSize = DpSize(1100.dp, 760.dp)
private val MinWindowSize = DpSize(380.dp, 600.dp)
private val TitleBarIconSize = 18.dp

/** 应用外要求打开的页面，主界面打开后清空。 */
private val requestedLink = MutableStateFlow<AppDeepLink?>(null)

private class DesktopBootstrap(
    val graph: JvmAppGraph,
    val fileLogWriter: FileLogWriter,
)

/** 桌面端入口，由 `:desktopApp` 的 `main` 调用；主窗口获得焦点时算作回到前台。 */
fun runDesktopApplication(args: Array<String>) {
    val isWindowFocused = MutableStateFlow(false)
    nucleusApplication(args) {
        // Nucleus 先取单实例锁再组合这里，重复启动的实例到不了这一步，不会碰共享的日志和数据文件。
        val bootstrap = remember { createDesktopBootstrap() }
        onDeepLink { uri -> AppDeepLink.parse(uri.toString())?.let { requestedLink.value = it } }
        MainWindow(
            graph = bootstrap.graph,
            onCloseRequest = ::exitApplication,
            onFocusChange = { isWindowFocused.value = it },
        )
        LaunchedEffect(bootstrap) {
            startBackgroundTasks(bootstrap, isForeground = isWindowFocused)
        }
    }
}

private fun createDesktopBootstrap(): DesktopBootstrap {
    primeMacOsAwtToolkit()
    val fileLogWriter = FileLogWriter()
    // 赶在构建依赖图之前挂载：单例一构造就可能在后台记日志，比如恢复保存的会话。
    // SentryLogWriter 在诊断开关未打开时为空操作，开启后同步接管面包屑与非致命错误上报。
    Logger.addLogWriter(fileLogWriter)
    Logger.addLogWriter(SentryLogWriter())
    return DesktopBootstrap(
        graph = createGraph<JvmAppGraph>(),
        fileLogWriter = fileLogWriter,
    )
}

@OptIn(ExperimentalNucleusWidgetApi::class)
private fun startBackgroundTasks(bootstrap: DesktopBootstrap, isForeground: Flow<Boolean>) {
    val graph = bootstrap.graph
    graph.bootstrap.start(bootstrap.fileLogWriter, isForeground)
    MacClassReminderNotificationDelegate(
        reminders = graph.classReminders,
        scope = graph.applicationScope,
        onReminderOpen = { requestedLink.value = AppDeepLink.Timetable },
    ).install()
    if (WidgetCenter.isAvailable) {
        graph.classWidgets.syncOnChanges(isForeground, selectedAppLanguage, WidgetCenter::reloadAllTimelines)
    }
}

/**
 * 在 Tao 已接管 `NSApplication` 的 macOS 主线程上先行初始化 AWT `Toolkit`。
 *
 * Compose Desktop 首帧布局（`SwingDispatcher`）、剪贴板与外部链接打开仍会调用 `Toolkit.getDefaultToolkit()`；
 * 若任意后台线程抢先调用，`LWCToolkit` 会在持有 `Toolkit.class` 锁时等待主线程 RunLoop，与主线程后续的
 * `Toolkit` 访问形成死锁。在主线程先行触发即可无阻塞走完内嵌模式初始化，切勿移至 `nucleusApplication` 之前。
 */
private fun primeMacOsAwtToolkit() {
    if (Platform.Current == Platform.MacOS && !GraphicsEnvironment.isHeadless()) {
        Toolkit.getDefaultToolkit()
    }
}

@OptIn(ExperimentalComposeUiApi::class) // 按初始尺寸和位置创建窗口的 v2 窗口状态
@Composable
private fun MainWindow(
    graph: JvmAppGraph,
    onCloseRequest: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    val windowState = rememberWindowState(
        initialBoundsProvider = WindowBoundsProvider(
            sizeProvider = WindowSizeProvider.Fixed(InitialWindowSize.width, InitialWindowSize.height),
            positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center),
        ),
    )
    // 应用根组合不在 DecoratedWindow 内，没有 LocalLifecycleOwner，直接 collectAsState 监听进程级语言状态。
    val appLanguage by selectedAppLanguage.collectAsState()
    val windowTitle = key(appLanguage) { stringResource(Res.string.app_name) }
    // 应用主题就绪前，窗口底色先跟随系统外观。
    NucleusDecoratedWindowTheme(isDark = isSystemInDarkTheme()) {
        DecoratedWindow(
            onCloseRequest = onCloseRequest,
            state = windowState,
            title = windowTitle,
            minSize = MinWindowSize,
        ) {
            val windowInfo = LocalWindowInfo.current
            LaunchedEffect(windowInfo) {
                snapshotFlow { windowInfo.isWindowFocused }.collect(onFocusChange)
            }
            MainWindowContent(graph)
        }
    }
}

@Composable
private fun DecoratedWindowScope.MainWindowContent(graph: JvmAppGraph) {
    val metroViewModelFactory = graph.metroViewModelFactory
    val viewModel: MainViewModel = viewModel(factory = metroViewModelFactory)
    val startupState by viewModel.state.collectAsStateWithLifecycle()
    // 主题、偏好和会话就绪前暂不渲染主界面，避免首帧闪成错误的主题、起始页或登录态。
    val ready = startupState as? StartupState.Ready ?: return
    val account by viewModel.account.collectAsStateWithLifecycle()
    val pendingLink by requestedLink.collectAsStateWithLifecycle()
    val appLanguage by selectedAppLanguage.collectAsStateWithLifecycle()
    val isDark = ready.themeSettings.mode.isDark(isSystemInDarkTheme())

    val (widgetLightColors, widgetDarkColors) = ready.themeSettings.rememberDayNightColors()
    val widgetPalette = remember(widgetLightColors, widgetDarkColors) {
        widgetPaletteOf(widgetLightColors, widgetDarkColors)
    }
    LaunchedEffect(widgetPalette) {
        graph.classWidgets.updatePalette(widgetPalette)
    }

    // 切换界面语言后整体重建，已组合的文字与日期格式随之换成新语言。
    key(appLanguage) {
        TeishuCanTheme(settings = ready.themeSettings, isDark = isDark) {
            WindowScaffold(
                modifier = Modifier.background(MiuixTheme.colorScheme.surface),
                titleBar = if (state.isFullscreen) null else ({ MainTitleBar() }),
            ) { padding ->
                ToastHost {
                    CompositionLocalProvider(LocalMetroViewModelFactory provides metroViewModelFactory) {
                        Box(Modifier.padding(padding)) {
                            TeishuCanApp(
                                themeSettings = ready.themeSettings,
                                onThemeSettingsUpdate = viewModel::updateTheme,
                                appPreferences = ready.appPreferences,
                                onAppPreferencesUpdate = viewModel::updateAppPreferences,
                                isSignedOut = account == AccountState.SignedOut,
                                requestedLink = pendingLink,
                                onRequestedLinkOpen = { requestedLink.value = null },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 标题栏与界面同色，左侧放应用图标和名称，沿用 Miuix 桌面示例的样式。 */
@Composable
private fun DecoratedWindowScope.MainTitleBar() {
    val colorScheme = MiuixTheme.colorScheme
    val style = TitleBarStyle(
        colors = TitleBarColors(
            background = colorScheme.surface,
            inactiveBackground = colorScheme.surface,
            content = colorScheme.onSurface,
            border = Color.Transparent,
        ),
        metrics = TitleBarMetrics(),
    )
    TitleBar(style = style) {
        Row(
            modifier = Modifier.align(Alignment.Start),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(10.dp))
            PlatformAppIcon(Modifier.size(TitleBarIconSize))
            Spacer(Modifier.width(8.dp))
            Text(text = stringResource(Res.string.app_name), style = MiuixTheme.textStyles.body2)
        }
    }
}
