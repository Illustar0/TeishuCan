package com.illustar0.teishucan.ui.settings

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.AppUpdateRepository
import com.illustar0.teishucan.data.DiagnosticsController
import com.illustar0.teishucan.data.ElectricityRepository
import com.illustar0.teishucan.data.OfflineCacheRepository
import com.illustar0.teishucan.data.PortraitRepository
import com.illustar0.teishucan.ui.component.ActionOutcome
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.IOException

private val log = Logger.withTag("TeishuCan.Settings")
private val StateStopTimeout = 5.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class SettingsViewModel(
    electricity: ElectricityRepository,
    portraits: PortraitRepository,
    diagnostics: DiagnosticsController,
    updates: AppUpdateRepository,
    private val offlineCache: OfflineCacheRepository,
) : ViewModel() {
    private val cacheSizeFlow = MutableStateFlow<Long?>(null)
    private val cacheOutcomeChannel = Channel<ActionOutcome>(Channel.CONFLATED)

    val portrait: StateFlow<ImageBitmap?> = portraits.portrait

    val isDiagnosticsSupported: Boolean = diagnostics.isSupported
    val isUpdateSupported: Boolean = updates.isSupported
    val isSelfInstallUpdateSupported: Boolean = updates.isSelfInstallSupported

    val meterCount: StateFlow<Int?> = electricity.meters
        .map { it?.size }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(stopTimeout = StateStopTimeout),
            electricity.meters.value?.size,
        )

    val cacheSizeBytes: StateFlow<Long?> = cacheSizeFlow.asStateFlow()
    val cacheClearOutcomes: Flow<ActionOutcome> = cacheOutcomeChannel.receiveAsFlow()

    fun refreshCacheSize() {
        viewModelScope.launch {
            cacheSizeFlow.value = offlineCache.sizeBytes()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            try {
                offlineCache.clear()
                log.i { "Cleared offline cache" }
                cacheSizeFlow.value = offlineCache.sizeBytes()
                cacheOutcomeChannel.trySend(ActionOutcome.Succeeded)
            } catch (cause: IOException) {
                log.e(cause) { "Could not clear offline cache: $cause" }
                cacheOutcomeChannel.trySend(ActionOutcome.Failed)
            }
        }
    }
}
