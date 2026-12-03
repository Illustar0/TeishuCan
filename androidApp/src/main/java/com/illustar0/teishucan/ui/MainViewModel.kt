package com.illustar0.teishucan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.data.AppPreferencesRepository
import com.illustar0.teishucan.data.ThemeRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.ThemeSettings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch

sealed interface StartupState {
    data object Loading : StartupState

    data class Ready(
        val themeSettings: ThemeSettings,
        val appPreferences: AppPreferences = AppPreferences(),
    ) : StartupState
}

/**
 * 合并主题设置、应用偏好与会话恢复状态，在三者都就绪后才发出 [StartupState.Ready]。
 *
 * 会话只需完成首次恢复即可退出启动等待，之后的登录或退出不再触发根部状态重建。
 */
internal fun startupStateFlow(
    themeSettings: Flow<ThemeSettings>,
    appPreferences: Flow<AppPreferences>,
    account: Flow<AccountState>,
): Flow<StartupState> = combine(
    themeSettings,
    appPreferences,
    account.filter { it != AccountState.Restoring }.take(1),
) { theme, preferences, _ ->
    StartupState.Ready(
        themeSettings = theme,
        appPreferences = preferences,
    )
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class MainViewModel(
    private val themeRepository: ThemeRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    session: ZzuSession,
) : ViewModel() {
    val account: StateFlow<AccountState> = session.account

    val state: StateFlow<StartupState> = startupStateFlow(
        themeSettings = themeRepository.settings,
        appPreferences = appPreferencesRepository.preferences,
        account = session.account,
    ).stateIn(viewModelScope, SharingStarted.Eagerly, StartupState.Loading)

    fun updateTheme(transform: (ThemeSettings) -> ThemeSettings) {
        viewModelScope.launch { themeRepository.update(transform) }
    }

    fun updateAppPreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch { appPreferencesRepository.update(transform) }
    }
}
