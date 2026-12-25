package com.illustar0.teishucan.ui.settings

import androidx.lifecycle.ViewModel
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.PlatformFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class LabViewModel(private val widgetInstaller: PlatformFeature<HyperOsWidgetInstaller>) : ViewModel() {
    private val installer get() = (widgetInstaller as? PlatformFeature.Available)?.api
    private val mutableIsHyperOsSupported = MutableStateFlow(false)
    val isHyperOsSupported = mutableIsHyperOsSupported.asStateFlow()

    fun refreshEnvironment() {
        mutableIsHyperOsSupported.value = installer?.isLauncherSupported() == true
    }
}
