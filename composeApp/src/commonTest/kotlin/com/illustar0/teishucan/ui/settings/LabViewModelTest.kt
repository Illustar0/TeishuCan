package com.illustar0.teishucan.ui.settings

import com.illustar0.teishucan.platform.HyperOsWidgetInstallResult
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.platform.PlatformFeature
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabViewModelTest {
    @Test
    fun refreshEnvironment_unavailableFeature_reportsUnsupported() {
        val viewModel = LabViewModel(PlatformFeature.Unavailable)

        viewModel.refreshEnvironment()

        assertFalse(viewModel.isHyperOsSupported.value)
    }

    @Test
    fun refreshEnvironment_supportedLauncher_reportsSupported() {
        val installer = StubHyperOsWidgetInstaller(launcherSupported = true)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))

        viewModel.refreshEnvironment()

        assertTrue(viewModel.isHyperOsSupported.value)
    }

    @Test
    fun refreshEnvironment_whenLauncherChangesToUnsupported_clearsSupportState() {
        val installer = StubHyperOsWidgetInstaller(launcherSupported = true)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        viewModel.refreshEnvironment()
        installer.launcherSupported = false

        viewModel.refreshEnvironment()

        assertFalse(viewModel.isHyperOsSupported.value)
    }
}

private class StubHyperOsWidgetInstaller(var launcherSupported: Boolean) : HyperOsWidgetInstaller {
    override fun isLauncherSupported(): Boolean = launcherSupported

    override fun isShortcutPermissionGranted(): Boolean = false

    override fun requestInstall(kind: HyperOsWidgetKind): HyperOsWidgetInstallResult =
        HyperOsWidgetInstallResult.Unsupported

    override suspend fun openPermissionSettingsAndRetry(kind: HyperOsWidgetKind): HyperOsWidgetInstallResult? = null
}
