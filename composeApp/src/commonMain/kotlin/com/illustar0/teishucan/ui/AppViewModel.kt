package com.illustar0.teishucan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.CampusRefresher
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** 供主界面顶层订阅的全局刷新失败、更新失败与新版本提示状态。 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AppViewModel(
    refresher: CampusRefresher,
    updates: AppUpdateRepository,
) : ViewModel() {
    val refreshFailure = refresher.refreshFailure
    val updateFailure = updates.failure
    val isUpdateAvailable: StateFlow<Boolean> = updates.state
        .map { it.offer != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, updates.state.value.offer != null)
}
