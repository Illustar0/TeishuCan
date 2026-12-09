package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.data.AppLogRepository
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.LogExportException
import com.illustar0.teishucan.data.UpdateCheckException
import com.illustar0.teishucan.data.UpdateRateLimitedException
import com.illustar0.teishucan.domain.UpdateOffer
import com.illustar0.teishucan.platform.DocumentExporter
import com.illustar0.teishucan.platform.UpdateInstallException
import com.illustar0.teishucan.platform.UpdateInstallResult
import com.illustar0.teishucan.platform.UpdateVerificationException
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val log = Logger.withTag("TeishuCan.Update")
private val logsLog = Logger.withTag("TeishuCan.Logs")

enum class AboutNotice {
    UpToDate,
    EmptyLogs,
    InstallPermissionRequired,
}

@Immutable
data class AboutUpdateUiState(
    val isUpdateSupported: Boolean = true,
    val isChecking: Boolean = false,
    val offer: UpdateOffer? = null,
    val isDialogVisible: Boolean = false,
    val isExportingLogs: Boolean = false,
    val isSelfInstallSupported: Boolean = false,
) {
    val dialogOffer: UpdateOffer?
        get() = offer.takeIf { isDialogVisible }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AboutViewModel(
    private val updates: AppUpdateRepository,
    private val logs: AppLogRepository,
    private val documentExporter: DocumentExporter,
) : ViewModel() {
    private val isDialogVisible = MutableStateFlow(false)
    private val isExportingLogs = MutableStateFlow(false)
    private val noticeChannel = Channel<AboutNotice>(Channel.CONFLATED)

    private val updateFailure: PendingFailure = updates.failure

    val logExportFailure = PendingFailure()
    val notices: Flow<AboutNotice> = noticeChannel.receiveAsFlow()

    val state: StateFlow<AboutUpdateUiState> = combine(
        updates.state,
        isDialogVisible,
        isExportingLogs,
    ) { update, dialogVisible, exportingLogs ->
        AboutUpdateUiState(
            isUpdateSupported = updates.isSupported,
            isChecking = update.isChecking,
            offer = update.offer,
            isDialogVisible = dialogVisible && update.offer != null,
            isExportingLogs = exportingLogs,
            isSelfInstallSupported = updates.isSelfInstallSupported,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AboutUpdateUiState(
            isUpdateSupported = updates.isSupported,
            isSelfInstallSupported = updates.isSelfInstallSupported,
        ),
    )

    fun onUpdateClick() {
        if (updates.state.value.offer != null) {
            isDialogVisible.value = true
            return
        }
        checkManually()
    }

    fun checkManually() {
        if (updates.state.value.isChecking) return
        log.i { "Started manual update check" }
        viewModelScope.launch {
            try {
                val release = updates.checkForUpdate()
                if (release == null) {
                    noticeChannel.trySend(AboutNotice.UpToDate)
                } else {
                    isDialogVisible.value = true
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                val reported = cause as? UpdateRateLimitedException ?: UpdateCheckException(cause)
                updateFailure.capture { throw reported }
            }
        }
    }

    fun startDownload() {
        updates.startDownload()
    }

    fun installUpdate() {
        try {
            when (updates.install()) {
                UpdateInstallResult.PermissionRequired -> {
                    noticeChannel.trySend(AboutNotice.InstallPermissionRequired)
                }

                UpdateInstallResult.InstallerOpened -> Unit
            }
        } catch (cause: UpdateVerificationException) {
            log.w(cause) { "Rejected invalid update package: $cause" }
            viewModelScope.launch { updateFailure.capture { throw cause } }
        } catch (cause: Exception) {
            log.e(cause) { "Could not start update installer: $cause" }
            viewModelScope.launch { updateFailure.capture { throw UpdateInstallException(cause) } }
        }
    }

    fun dismissUpdateDialog() {
        isDialogVisible.value = false
    }

    fun exportLogs() {
        if (isExportingLogs.value) return
        isExportingLogs.value = true
        viewModelScope.launch {
            try {
                val exportedFile = logs.export()
                if (exportedFile == null) {
                    noticeChannel.trySend(AboutNotice.EmptyLogs)
                } else {
                    documentExporter.shareFile(exportedFile)
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                val exportFailure = cause as? LogExportException ?: run {
                    logsLog.e(cause) { "Could not share exported logs: $cause" }
                    LogExportException(cause)
                }
                logExportFailure.capture { throw exportFailure }
            } finally {
                isExportingLogs.value = false
            }
        }
    }
}
