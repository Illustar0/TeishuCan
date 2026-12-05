package com.illustar0.teishucan

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import co.touchlab.crashkios.crashlytics.enableCrashlytics
import co.touchlab.crashkios.crashlytics.setCrashlyticsUnhandledExceptionHook
import co.touchlab.kermit.ExperimentalKermitApi
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.crashlytics.CrashlyticsLogWriter
import com.illustar0.teishucan.data.FileLogWriter
import com.illustar0.teishucan.di.IosAppGraph
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.platform.ToastHost
import com.illustar0.teishucan.platform.configureFirebaseIfAvailable
import com.illustar0.teishucan.platform.keyWindow
import com.illustar0.teishucan.platform.selectedAppLanguage
import com.illustar0.teishucan.ui.MainViewModel
import com.illustar0.teishucan.ui.StartupState
import com.illustar0.teishucan.ui.TeishuCanApp
import com.illustar0.teishucan.ui.component.SafariUriHandler
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import dev.zacsweers.metro.createGraph
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController

private lateinit var appGraph: IosAppGraph

/** 由宿主在 `App.init` 中调用一次，赶在首个界面与冷启动通知回调到来前完成日志、依赖图与后台任务初始化。 */
fun startApplication() {
    check(!::appGraph.isInitialized) { "startApplication() must be called only once" }
    val fileLogWriter = FileLogWriter()
    // 赶在构建依赖图之前挂载：单例一构造就可能在后台记日志，比如恢复保存的会话。
    Logger.addLogWriter(fileLogWriter)
    if (configureFirebaseIfAvailable()) installCrashReporting()
    val graph = createGraph<IosAppGraph>()
    appGraph = graph
    graph.notificationDelegate.install()
    val isForeground = foregroundStates()
    graph.bootstrap.start(fileLogWriter, isForeground)
    // iOS 不能在提醒阶段切换时唤醒应用，每次回到前台补排一轮，滚动续上待发通知。
    graph.applicationScope.launch {
        isForeground.filter { it }.collect { graph.classReminders.sync() }
    }
}

/**
 * 把 Kotlin 崩溃以带 Kotlin 行号的堆栈报给 Crashlytics，否则 Kotlin/Native 的未捕获异常只显示为一次看不出原因的 abort。
 *
 * 警告多是请求失败等预期内问题，只留作崩溃报告的上下文；Error 及以上才单独上报为非致命异常。
 * 本应用的崩溃钩子随后由 `AppBootstrap` 挂上，会先写崩溃日志，再转交这里安装的钩子。
 */
@OptIn(ExperimentalKermitApi::class)
private fun installCrashReporting() {
    enableCrashlytics()
    setCrashlyticsUnhandledExceptionHook()
    Logger.addLogWriter(CrashlyticsLogWriter(minCrashSeverity = Severity.Error))
}

/** 按 `WillEnterForeground` 与 `DidEnterBackground` 追踪前后台状态；弹出系统面板或下拉控制中心进入 `Inactive` 不算离开前台。 */
private fun foregroundStates(): Flow<Boolean> {
    val application = UIApplication.sharedApplication
    val states = MutableStateFlow(application.applicationState != UIApplicationState.UIApplicationStateBackground)
    val center = NSNotificationCenter.defaultCenter
    center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, null) { states.value = true }
    center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, null) { states.value = false }
    return states
}

@Suppress("FunctionName") // 供 Swift 调用的 UIKit 工厂函数，沿用 Compose Multiplatform 模板的命名。
fun MainViewController(): UIViewController = ComposeUIViewController { IosApp(appGraph) }

@Composable
private fun IosApp(graph: IosAppGraph) {
    val metroViewModelFactory = graph.metroViewModelFactory
    val viewModel: MainViewModel = viewModel(factory = metroViewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 主题、偏好和会话就绪前暂不渲染主界面，避免首帧闪成错误的主题、起始页或登录态。
    val ready = state as? StartupState.Ready ?: return
    val account by viewModel.account.collectAsStateWithLifecycle()
    val isDark = ready.themeSettings.mode.isDark(isSystemInDarkTheme())
    val defaultUriHandler = LocalUriHandler.current
    val useInAppBrowser = ready.appPreferences.externalLinkMode == ExternalLinkMode.InAppCustomTabs
    val uriHandler = remember(defaultUriHandler, useInAppBrowser) {
        SafariUriHandler(defaultUriHandler, useInAppBrowser = useInAppBrowser)
    }

    // 让状态栏文字、系统弹窗与应用内 Safari 跟随应用自己的深浅色，而不是系统设置。
    LaunchedEffect(isDark) {
        keyWindow()?.overrideUserInterfaceStyle = if (isDark) {
            UIUserInterfaceStyle.UIUserInterfaceStyleDark
        } else {
            UIUserInterfaceStyle.UIUserInterfaceStyleLight
        }
    }

    // 切换界面语言后整体重建，已组合的文字与日期格式随之换成新语言。
    key(selectedAppLanguage.value) {
        TeishuCanTheme(settings = ready.themeSettings, isDark = isDark) {
            ToastHost {
                CompositionLocalProvider(
                    LocalMetroViewModelFactory provides metroViewModelFactory,
                    LocalUriHandler provides uriHandler,
                ) {
                    TeishuCanApp(
                        themeSettings = ready.themeSettings,
                        onThemeSettingsUpdate = viewModel::updateTheme,
                        appPreferences = ready.appPreferences,
                        onAppPreferencesUpdate = viewModel::updateAppPreferences,
                        isSignedOut = account == AccountState.SignedOut,
                        requestedDestination = null,
                        onRequestedDestinationOpen = {},
                    )
                }
            }
        }
    }
}
