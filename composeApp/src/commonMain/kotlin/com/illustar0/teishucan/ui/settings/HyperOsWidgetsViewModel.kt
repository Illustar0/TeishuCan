package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.data.ElectricityRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.platform.HyperOsWidgetInstallResult
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.platform.HyperOsWidgetRequest
import com.illustar0.teishucan.platform.PlatformFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HyperOsWidgetsUiState(
    val pendingPermissionRequest: HyperOsWidgetRequest? = null,
    val isMeterPickerVisible: Boolean = false,
    val selectedMeterId: String? = null,
    val meters: List<MeterReading>? = emptyList(),
    val isSignedOut: Boolean = false,
    val isSubmitting: Boolean = false,
) {
    val isPermissionDialogVisible: Boolean
        get() = pendingPermissionRequest != null

    val shouldShowMeterPickerSheet: Boolean
        get() = isMeterPickerVisible && (isSignedOut || meters != null)
}

enum class HyperOsWidgetFeedback { Sent, Unsupported, Failed }

private data class LocalWidgetsState(
    val pendingPermissionRequest: HyperOsWidgetRequest? = null,
    val isMeterPickerVisible: Boolean = false,
    val selectedMeterId: String? = null,
    val isSubmitting: Boolean = false,
)

@ViewModelKey
@ContributesIntoMap(AppScope::class)
class HyperOsWidgetsViewModel internal constructor(
    private val widgetInstaller: PlatformFeature<HyperOsWidgetInstaller>,
    private val savedMeters: StateFlow<List<MeterReading>?> = MutableStateFlow(emptyList()),
    accountState: StateFlow<AccountState> = MutableStateFlow(AccountState.Restoring),
) : ViewModel() {
    @Inject
    constructor(
        widgetInstaller: PlatformFeature<HyperOsWidgetInstaller>,
        electricity: ElectricityRepository,
        session: ZzuSession,
    ) : this(
        widgetInstaller = widgetInstaller,
        savedMeters = electricity.meters,
        accountState = session.account,
    )

    private val installer get() = (widgetInstaller as? PlatformFeature.Available)?.api
    private val localState = MutableStateFlow(LocalWidgetsState())

    val uiState: StateFlow<HyperOsWidgetsUiState> = combine(
        localState,
        savedMeters,
        accountState,
    ) { local, meters, account ->
        HyperOsWidgetsUiState(
            pendingPermissionRequest = local.pendingPermissionRequest,
            isMeterPickerVisible = local.isMeterPickerVisible,
            selectedMeterId = resolveSelectedMeterId(meters.orEmpty(), local.selectedMeterId),
            meters = meters,
            isSignedOut = account == AccountState.SignedOut,
            isSubmitting = local.isSubmitting,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        HyperOsWidgetsUiState(
            meters = savedMeters.value,
            isSignedOut = accountState.value == AccountState.SignedOut,
        ),
    )

    private val feedbackChannel = Channel<HyperOsWidgetFeedback>(Channel.BUFFERED)
    val feedback: Flow<HyperOsWidgetFeedback> = feedbackChannel.receiveAsFlow()

    fun requestInstall(kind: HyperOsWidgetKind) {
        when (kind) {
            HyperOsWidgetKind.NextClass -> dispatchInstall(HyperOsWidgetRequest.NextClass)
            HyperOsWidgetKind.NextClassTime -> dispatchInstall(HyperOsWidgetRequest.NextClassTime)
            HyperOsWidgetKind.TodayClasses -> dispatchInstall(HyperOsWidgetRequest.TodayClasses)
            HyperOsWidgetKind.Electricity -> openMeterPicker()
            HyperOsWidgetKind.CampusCard -> dispatchInstall(HyperOsWidgetRequest.CampusCard)
        }
    }

    fun selectMeter(meterId: String) {
        localState.update { it.copy(selectedMeterId = meterId) }
    }

    fun dismissMeterPicker() {
        if (localState.value.isSubmitting) return
        localState.update { it.copy(isMeterPickerVisible = false) }
    }

    fun confirmElectricityInstall() {
        val meters = savedMeters.value.orEmpty()
        val targetId = resolveSelectedMeterId(meters, localState.value.selectedMeterId) ?: return
        dispatchInstall(
            request = HyperOsWidgetRequest.Electricity(targetId),
            selectedMeterId = targetId,
            closeMeterPicker = true,
        )
    }

    fun dismissPermissionDialog() {
        if (localState.value.isSubmitting) return
        localState.update { it.copy(pendingPermissionRequest = null) }
    }

    fun confirmPermissionSettings() {
        val api = installer ?: return
        val current = localState.value
        val targetRequest = current.pendingPermissionRequest ?: return
        if (current.isSubmitting) return
        localState.value = current.copy(
            pendingPermissionRequest = null,
            isSubmitting = true,
        )
        viewModelScope.launch {
            try {
                emitFeedback(api.openPermissionSettingsAndRetry(targetRequest))
            } finally {
                localState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    private fun openMeterPicker() {
        if (installer == null) return
        val current = localState.value
        if (current.isSubmitting || current.pendingPermissionRequest != null) return
        localState.value = current.copy(
            isMeterPickerVisible = true,
            selectedMeterId = resolveSelectedMeterId(savedMeters.value.orEmpty(), current.selectedMeterId),
        )
    }

    private fun dispatchInstall(
        request: HyperOsWidgetRequest,
        selectedMeterId: String? = localState.value.selectedMeterId,
        closeMeterPicker: Boolean = false,
    ) {
        val api = installer ?: return
        val current = localState.value
        if (current.isSubmitting || current.pendingPermissionRequest != null) return
        localState.value = current.copy(
            isMeterPickerVisible = if (closeMeterPicker) false else current.isMeterPickerVisible,
            selectedMeterId = selectedMeterId,
            isSubmitting = true,
        )
        viewModelScope.launch {
            val result = try {
                api.requestInstall(request)
            } finally {
                localState.update { it.copy(isSubmitting = false) }
            }
            if (result == HyperOsWidgetInstallResult.PermissionRequired) {
                localState.update { it.copy(pendingPermissionRequest = request) }
            } else {
                emitFeedback(result)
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
