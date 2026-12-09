package com.illustar0.teishucan

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.platform.AndroidActivityHolder
import com.illustar0.teishucan.platform.requestedLink
import com.illustar0.teishucan.ui.MainViewModel
import com.illustar0.teishucan.ui.StartupState
import com.illustar0.teishucan.ui.TeishuCanApp
import com.illustar0.teishucan.ui.component.CustomTabsUriHandler
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init

class MainActivity : AppCompatActivity() {
    private val metroViewModelFactory by lazy {
        (application as TeishuCanApplication).appGraph.metroViewModelFactory
    }
    private val viewModel: MainViewModel by viewModels { metroViewModelFactory }

    /** 启动 Intent 要求打开、尚未处理的深链，例如桌面小组件、快捷方式或日历日程。 */
    private var requestedLink by mutableStateOf<AppDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        AndroidActivityHolder.attach(this)
        FileKit.init(this)
        // 状态恢复时沿用离开前的页面，不再按原来的启动 Intent 跳转。
        if (savedInstanceState == null) requestedLink = intent.requestedLink()
        val startupState = viewModel.state
        // 启动屏保持到主题、偏好和会话都就绪，避免首帧闪白或闪成错误的主题、主页与登录态。
        splashScreen.setKeepOnScreenCondition { startupState.value is StartupState.Loading }
        setContent {
            val state = startupState.collectAsStateWithLifecycle()
            ReportDrawnWhen { state.value is StartupState.Ready }
            val ready = state.value as? StartupState.Ready ?: return@setContent
            val account by viewModel.account.collectAsStateWithLifecycle()
            val isDark = ready.themeSettings.mode.isDark(isSystemInDarkTheme())
            val defaultUriHandler = LocalUriHandler.current
            val useCustomTabs = ready.appPreferences.externalLinkMode == ExternalLinkMode.InAppCustomTabs
            val uriHandler = remember(defaultUriHandler, useCustomTabs) {
                CustomTabsUriHandler(this, defaultUriHandler, useCustomTabs = useCustomTabs)
            }

            LaunchedEffect(isDark) {
                val barStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                window.isNavigationBarContrastEnforced = false
            }

            TeishuCanTheme(settings = ready.themeSettings, isDark = isDark) {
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
                        requestedLink = requestedLink,
                        onRequestedLinkOpen = { requestedLink = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedLink = intent.requestedLink()
    }

    override fun onDestroy() {
        AndroidActivityHolder.detach(this)
        super.onDestroy()
    }
}
