package com.illustar0.teishucan.ui

import androidx.lifecycle.ViewModel
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.CampusRefresher
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** 应用根部的状态：不属于任何页面的刷新与更新结果。 */
@HiltViewModel
class AppViewModel @Inject constructor(
    refresher: CampusRefresher,
    updates: AppUpdateRepository,
) : ViewModel() {
    val refreshFailure = refresher.refreshFailure
    val updateFailure = updates.failure
    val isUpdateAvailable: StateFlow<Boolean> = updates.isUpdateAvailable
}
