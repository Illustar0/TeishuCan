package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.UpdateCheckException
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.UpdateDownload
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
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

@Immutable
data class AboutUpdateUiState(
    val isChecking: Boolean = false,
    val isUpdateAvailable: Boolean = false,
    val dialogRelease: AppRelease? = null,
    val download: UpdateDownload? = null,
)

@HiltViewModel
class AboutViewModel @Inject constructor(
    private val updates: AppUpdateRepository,
) : ViewModel() {
    private val isChecking = MutableStateFlow(false)
    private val isUpdateAvailable = MutableStateFlow(false)
    private val dialogRelease = MutableStateFlow<AppRelease?>(null)
    private val upToDateChannel = Channel<Unit>(Channel.CONFLATED)

    val failure: PendingFailure = updates.failure
    val upToDateNotices: Flow<Unit> = upToDateChannel.receiveAsFlow()

    val state: StateFlow<AboutUpdateUiState> = combine(
        isChecking,
        isUpdateAvailable,
        dialogRelease,
        updates.downloadState,
    ) { checking, available, release, download ->
        AboutUpdateUiState(
            isChecking = checking,
            isUpdateAvailable = available,
            dialogRelease = release,
            download = download,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AboutUpdateUiState())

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
        if (release.asset == null) return
        updates.startDownload(release)
    }

    fun dismissUpdateDialog() {
        dialogRelease.value = null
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
                    upToDateChannel.trySend(Unit)
                } else {
                    dialogRelease.value = release
                }
            }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            log.w(cause) { "Update check failed: $cause" }
            isUpdateAvailable.value = false
            updates.cacheAvailability(date, isAvailable = false)
            if (isManual) {
                failure.capture { throw UpdateCheckException(cause) }
            }
        } finally {
            isChecking.value = false
        }
    }
}
