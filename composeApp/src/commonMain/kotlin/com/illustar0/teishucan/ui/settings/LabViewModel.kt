package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.platform.HyperOsWidgetInstallResult
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.platform.PlatformFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

@Immutable
data class HyperOsLabUiState(
    val selectedKind: HyperOsWidgetKind = HyperOsWidgetKind.NextClass,
    val isSheetVisible: Boolean = false,
    val isPermissionDialogVisible: Boolean = false,
    val isOpeningSettings: Boolean = false,
)

enum class HyperOsWidgetFeedback { Sent, Unsupported, Failed }

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class LabViewModel(private val widgetInstaller: PlatformFeature<HyperOsWidgetInstaller>) : ViewModel() {
    private val installer get() = (widgetInstaller as? PlatformFeature.Available)?.api
    private val mutableState = MutableStateFlow<HyperOsLabUiState?>(null)
    val hyperOsState = mutableState.asStateFlow()

    private val feedbackChannel = Channel<HyperOsWidgetFeedback>(Channel.BUFFERED)
    val feedback: Flow<HyperOsWidgetFeedback> = feedbackChannel.receiveAsFlow()

    fun refreshEnvironment() {
        val api = installer
        mutableState.value = if (api != null && api.isLauncherSupported()) {
            mutableState.value ?: HyperOsLabUiState()
        } else {
            null
        }
    }

    fun openSheet() {
        val state = mutableState.value ?: return
        if (state.isOpeningSettings || state.isPermissionDialogVisible) return
        mutableState.value = state.copy(isSheetVisible = true)
    }

    fun dismissSheet() {
        val state = mutableState.value ?: return
        if (state.isOpeningSettings) return
        mutableState.value = state.copy(isSheetVisible = false)
    }

    fun selectKind(kind: HyperOsWidgetKind) {
        val state = mutableState.value ?: return
        if (state.isOpeningSettings || state.isPermissionDialogVisible) return
        mutableState.value = state.copy(selectedKind = kind)
    }

    fun requestInstall() {
        val api = installer ?: return
        val state = mutableState.value ?: return
        if (state.isOpeningSettings || state.isPermissionDialogVisible) return
        val result = api.requestInstall(state.selectedKind)
        if (result == HyperOsWidgetInstallResult.PermissionRequired) {
            mutableState.value = state.copy(isSheetVisible = false, isPermissionDialogVisible = true)
            return
        }
        mutableState.value = state.copy(isSheetVisible = false)
        finishInstall(result)
    }

    fun dismissPermissionDialog() {
        mutableState.value = mutableState.value?.copy(isPermissionDialogVisible = false)
    }

    fun confirmPermissionSettings() {
        val api = installer ?: return
        val state = mutableState.value ?: return
        if (!state.isPermissionDialogVisible || state.isOpeningSettings) return
        mutableState.value = state.copy(
            isSheetVisible = false,
            isPermissionDialogVisible = false,
            isOpeningSettings = true,
        )
        viewModelScope.launch {
            try {
                finishInstall(api.openPermissionSettingsAndRetry(state.selectedKind))
            } finally {
                mutableState.value = mutableState.value?.copy(isOpeningSettings = false)
            }
        }
    }

    private fun finishInstall(result: HyperOsWidgetInstallResult?) {
        refreshEnvironment()
        val event = when (result) {
            HyperOsWidgetInstallResult.Sent -> HyperOsWidgetFeedback.Sent
            HyperOsWidgetInstallResult.Unsupported -> HyperOsWidgetFeedback.Unsupported
            HyperOsWidgetInstallResult.Failed -> HyperOsWidgetFeedback.Failed
            HyperOsWidgetInstallResult.PermissionRequired, null -> return
        }
        feedbackChannel.trySend(event)
    }
}
