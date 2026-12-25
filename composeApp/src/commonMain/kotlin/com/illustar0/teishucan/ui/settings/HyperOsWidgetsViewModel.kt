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
data class HyperOsWidgetsUiState(
    val pendingPermissionKind: HyperOsWidgetKind? = null,
    val isOpeningSettings: Boolean = false,
) {
    val isPermissionDialogVisible: Boolean
        get() = pendingPermissionKind != null
}

enum class HyperOsWidgetFeedback { Sent, Unsupported, Failed }

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class HyperOsWidgetsViewModel(
    private val widgetInstaller: PlatformFeature<HyperOsWidgetInstaller>,
) : ViewModel() {
    private val installer get() = (widgetInstaller as? PlatformFeature.Available)?.api
    private val mutableState = MutableStateFlow(HyperOsWidgetsUiState())
    val uiState = mutableState.asStateFlow()

    private val feedbackChannel = Channel<HyperOsWidgetFeedback>(Channel.BUFFERED)
    val feedback: Flow<HyperOsWidgetFeedback> = feedbackChannel.receiveAsFlow()

    fun requestInstall(kind: HyperOsWidgetKind) {
        val api = installer ?: return
        val state = mutableState.value
        if (state.isOpeningSettings || state.isPermissionDialogVisible) return
        val result = api.requestInstall(kind)
        if (result == HyperOsWidgetInstallResult.PermissionRequired) {
            mutableState.value = state.copy(pendingPermissionKind = kind)
            return
        }
        emitFeedback(result)
    }

    fun dismissPermissionDialog() {
        val state = mutableState.value
        if (state.isOpeningSettings) return
        mutableState.value = state.copy(pendingPermissionKind = null)
    }

    fun confirmPermissionSettings() {
        val api = installer ?: return
        val state = mutableState.value
        val targetKind = state.pendingPermissionKind ?: return
        if (state.isOpeningSettings) return
        mutableState.value = HyperOsWidgetsUiState(
            pendingPermissionKind = null,
            isOpeningSettings = true,
        )
        viewModelScope.launch {
            try {
                emitFeedback(api.openPermissionSettingsAndRetry(targetKind))
            } finally {
                mutableState.value = mutableState.value.copy(isOpeningSettings = false)
            }
        }
    }

    private fun emitFeedback(result: HyperOsWidgetInstallResult?) {
        val event = when (result) {
            HyperOsWidgetInstallResult.Sent -> HyperOsWidgetFeedback.Sent
            HyperOsWidgetInstallResult.Unsupported -> HyperOsWidgetFeedback.Unsupported
            HyperOsWidgetInstallResult.Failed -> HyperOsWidgetFeedback.Failed
            HyperOsWidgetInstallResult.PermissionRequired, null -> return
        }
        feedbackChannel.trySend(event)
    }
}
