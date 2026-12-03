package com.illustar0.teishucan.ui

import androidx.lifecycle.ViewModel
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.CampusRefresher
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.StateFlow

/** 应用根部的状态：不属于任何页面的刷新与更新结果。 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AppViewModel(
    refresher: CampusRefresher,
    updates: AppUpdateRepository,
) : ViewModel() {
    val refreshFailure = refresher.refreshFailure
    val updateFailure = updates.failure
    val isUpdateAvailable: StateFlow<Boolean> = updates.isUpdateAvailable
}
