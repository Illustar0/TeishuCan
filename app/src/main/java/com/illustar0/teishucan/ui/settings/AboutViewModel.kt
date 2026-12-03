package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.data.AppLogRepository
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.UpdateCheckException
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.UpdateDownload
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import java.io.File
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

sealed interface LogExportEvent {
    data class Ready(val file: File) : LogExportEvent

    data object Empty : LogExportEvent
}

@Immutable
data class AboutUpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppRelease? = null,
    val isDialogVisible: Boolean = false,
    val download: UpdateDownload? = null,
    val isExportingLogs: Boolean = false,
) {
    val dialogRelease: AppRelease?
        get() = availableRelease.takeIf { isDialogVisible }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AboutViewModel(
    private val updates: AppUpdateRepository,
    private val logs: AppLogRepository,
) : ViewModel() {
    private val isDialogVisible = MutableStateFlow(false)
    private val isExportingLogs = MutableStateFlow(false)
    private val upToDateChannel = Channel<Unit>(Channel.CONFLATED)
    private val logExportChannel = Channel<LogExportEvent>(Channel.CONFLATED)

    val failure: PendingFailure = updates.failure
    val upToDateNotices: Flow<Unit> = upToDateChannel.receiveAsFlow()
    val logExportEvents: Flow<LogExportEvent> = logExportChannel.receiveAsFlow()

    val state: StateFlow<AboutUpdateUiState> = combine(
        updates.isChecking,
        updates.availableRelease,
        isDialogVisible,
        updates.downloadState,
        isExportingLogs,
    ) { checking, release, dialogVisible, download, exportingLogs ->
        AboutUpdateUiState(
            isChecking = checking,
            availableRelease = release,
            isDialogVisible = dialogVisible && release != null,
            download = download,
            isExportingLogs = exportingLogs,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AboutUpdateUiState())

    /** 已有后台检查出的新版本时直接展开详情弹窗，否则发起一次联网核对。 */
    fun onUpdateClick() {
        if (updates.availableRelease.value != null) {
            isDialogVisible.value = true
            return
        }
        checkManually()
    }

    fun checkManually() {
        if (updates.isChecking.value) return
        log.i { "Started manual update check" }
        viewModelScope.launch {
            try {
                val release = updates.checkForUpdate()
                if (release == null) {
                    upToDateChannel.trySend(Unit)
                } else {
                    isDialogVisible.value = true
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                failure.capture { throw UpdateCheckException(cause) }
            }
        }
    }

    fun startDownload() {
        val release = updates.availableRelease.value ?: return
        updates.startDownload(release)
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
                val event = if (exportedFile == null) LogExportEvent.Empty else LogExportEvent.Ready(exportedFile)
                logExportChannel.trySend(event)
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                failure.capture { throw cause }
            } finally {
                isExportingLogs.value = false
            }
        }
    }
}
