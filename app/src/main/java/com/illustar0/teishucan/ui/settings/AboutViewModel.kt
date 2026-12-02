package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.UpdateDownloadEvent
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.UpdateDownload
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val log = Logger.withTag("TeishuCan.Update")

@Immutable
data class AboutUpdateUiState(
    val isChecking: Boolean = false,
    val isUpdateAvailable: Boolean = false,
    val dialogRelease: AppRelease? = null,
    val isDialogOpen: Boolean = false,
    val download: UpdateDownload? = null,
)

sealed interface AboutUpdateEvent {
    data object UpToDate : AboutUpdateEvent
    data object CheckFailed : AboutUpdateEvent
    data object AssetUnavailable : AboutUpdateEvent
    data class DownloadFailed(val detail: String) : AboutUpdateEvent
}

@HiltViewModel
class AboutViewModel @Inject constructor(
    private val updates: AppUpdateRepository,
) : ViewModel() {
    private val isChecking = MutableStateFlow(false)
    private val isUpdateAvailable = MutableStateFlow(false)
    private val dialogRelease = MutableStateFlow<AppRelease?>(null)
    private val isDialogOpen = MutableStateFlow(false)

    private val mutableEvents = MutableSharedFlow<AboutUpdateEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<AboutUpdateEvent> = mutableEvents.asSharedFlow()

    val state: StateFlow<AboutUpdateUiState> = combine(
        isChecking,
        isUpdateAvailable,
        dialogRelease,
        isDialogOpen,
        updates.downloadState,
    ) { checking, available, release, dialogOpen, download ->
        AboutUpdateUiState(
            isChecking = checking,
            isUpdateAvailable = available,
            dialogRelease = release,
            isDialogOpen = dialogOpen,
            download = download,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AboutUpdateUiState())

    init {
        viewModelScope.launch {
            updates.downloadEvents.collect { event ->
                when (event) {
                    is UpdateDownloadEvent.Finished -> Unit
                    UpdateDownloadEvent.AssetUnavailable -> mutableEvents.emit(AboutUpdateEvent.AssetUnavailable)
                    is UpdateDownloadEvent.Failed -> {
                        val detail = event.cause.message ?: event.cause.javaClass.simpleName
                        mutableEvents.emit(AboutUpdateEvent.DownloadFailed(detail))
                    }
                }
            }
        }
    }

    /** 关于页导航转场完成后触发：读取当日缓存，每天最多静默检查一次。 */
    fun onPageSettled(today: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            isUpdateAvailable.value = updates.cachedUpdateAvailable(today)
            if (updates.claimAutomaticCheck(today)) {
                check(isManual = false, date = today)
            }
        }
    }

    fun checkManually(today: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            check(isManual = true, date = today)
        }
    }

    fun startDownload() {
        val release = dialogRelease.value ?: return
        updates.startDownload(release)
    }

    fun dismissUpdateDialog() {
        isDialogOpen.value = false
    }

    fun onUpdateDialogDismissFinished() {
        if (!isDialogOpen.value) {
            dialogRelease.value = null
        }
    }

    private suspend fun check(isManual: Boolean, date: LocalDate) {
        if (isChecking.value) return
        isChecking.value = true
        try {
            val release = updates.checkForUpdate()
            val available = release != null
            isUpdateAvailable.value = available
            updates.cacheAvailability(date, available)
            if (isManual) {
                if (release == null) {
                    mutableEvents.emit(AboutUpdateEvent.UpToDate)
                } else {
                    dialogRelease.value = release
                    isDialogOpen.value = true
                }
            }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            log.w(cause) { "Update check failed: $cause" }
            isUpdateAvailable.value = false
            updates.cacheAvailability(date, isAvailable = false)
            if (isManual) {
                mutableEvents.emit(AboutUpdateEvent.CheckFailed)
            }
        } finally {
            isChecking.value = false
        }
    }
}
