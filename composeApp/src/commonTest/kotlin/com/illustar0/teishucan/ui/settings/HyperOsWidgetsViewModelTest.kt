package com.illustar0.teishucan.ui.settings

import com.illustar0.teishucan.platform.HyperOsWidgetInstallResult
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.platform.PlatformFeature
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class HyperOsWidgetsViewModelTest {
    private val mainDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun requestInstall_unavailableFeature_keepsIdleWithoutFeedback() = runTest(mainDispatcher) {
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Unavailable)
        val feedbacks = mutableListOf<HyperOsWidgetFeedback>()
        backgroundScope.launch { viewModel.feedback.collect(feedbacks::add) }

        viewModel.requestInstall(HyperOsWidgetKind.NextClass)

        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertTrue(feedbacks.isEmpty())
    }

    @Test
    fun requestInstall_whenSent_dispatchesRequestedKindAndEmitsSentFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Sent)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))

        viewModel.requestInstall(HyperOsWidgetKind.TodayClasses)

        assertEquals(listOf(HyperOsWidgetKind.TodayClasses), installer.installedKinds)
        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun requestInstall_whenUnsupported_emitsUnsupportedFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Unsupported)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))

        viewModel.requestInstall(HyperOsWidgetKind.NextClassTime)

        assertEquals(HyperOsWidgetFeedback.Unsupported, viewModel.feedback.first())
    }

    @Test
    fun requestInstall_whenFailed_emitsFailedFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Failed)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))

        viewModel.requestInstall(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetFeedback.Failed, viewModel.feedback.first())
    }

    @Test
    fun requestInstall_whenPermissionRequired_recordsPendingKindWithoutFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.PermissionRequired)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))
        val feedbacks = mutableListOf<HyperOsWidgetFeedback>()
        backgroundScope.launch { viewModel.feedback.collect(feedbacks::add) }

        viewModel.requestInstall(HyperOsWidgetKind.NextClassTime)

        assertTrue(viewModel.uiState.value.isPermissionDialogVisible)
        assertEquals(HyperOsWidgetKind.NextClassTime, viewModel.uiState.value.pendingPermissionKind)
        assertTrue(feedbacks.isEmpty())
    }

    @Test
    fun dismissPermissionDialog_clearsPendingPermissionKind() {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.PermissionRequired)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))
        viewModel.requestInstall(HyperOsWidgetKind.TodayClasses)

        viewModel.dismissPermissionDialog()

        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertNull(viewModel.uiState.value.pendingPermissionKind)
    }

    @Test
    fun confirmPermissionSettings_retriesExactPendingKindAndEmitsSentFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(
            installResult = HyperOsWidgetInstallResult.PermissionRequired,
            retryResult = HyperOsWidgetInstallResult.Sent,
        )
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))
        viewModel.requestInstall(HyperOsWidgetKind.TodayClasses)

        viewModel.confirmPermissionSettings()

        assertEquals(listOf(HyperOsWidgetKind.TodayClasses), installer.retriedKinds)
        assertFalse(viewModel.uiState.value.isOpeningSettings)
        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun confirmPermissionSettings_whileInFlight_blocksDuplicateActionsUntilCompleted() = runTest(mainDispatcher) {
        val gate = CompletableDeferred<HyperOsWidgetInstallResult?>()
        val installer = RecordingHyperOsWidgetInstaller(
            installResult = HyperOsWidgetInstallResult.PermissionRequired,
            pendingRetry = gate,
        )
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))
        viewModel.requestInstall(HyperOsWidgetKind.NextClassTime)
        viewModel.confirmPermissionSettings()

        viewModel.requestInstall(HyperOsWidgetKind.NextClass)
        viewModel.confirmPermissionSettings()

        assertTrue(viewModel.uiState.value.isOpeningSettings)
        assertEquals(listOf(HyperOsWidgetKind.NextClassTime), installer.installedKinds)
        assertEquals(listOf(HyperOsWidgetKind.NextClassTime), installer.retriedKinds)

        gate.complete(HyperOsWidgetInstallResult.Sent)
        assertFalse(viewModel.uiState.value.isOpeningSettings)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun confirmPermissionSettings_whenStillDeniedOnReturn_resetsStateWithoutFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(
            installResult = HyperOsWidgetInstallResult.PermissionRequired,
            retryResult = null,
        )
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))
        val feedbacks = mutableListOf<HyperOsWidgetFeedback>()
        backgroundScope.launch { viewModel.feedback.collect(feedbacks::add) }
        viewModel.requestInstall(HyperOsWidgetKind.NextClass)

        viewModel.confirmPermissionSettings()

        assertFalse(viewModel.uiState.value.isOpeningSettings)
        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertTrue(feedbacks.isEmpty())
    }
}

private class RecordingHyperOsWidgetInstaller(
    private val launcherSupported: Boolean = true,
    private val shortcutGranted: Boolean = true,
    private val installResult: HyperOsWidgetInstallResult = HyperOsWidgetInstallResult.Sent,
    private val retryResult: HyperOsWidgetInstallResult? = HyperOsWidgetInstallResult.Sent,
    private val pendingRetry: CompletableDeferred<HyperOsWidgetInstallResult?>? = null,
) : HyperOsWidgetInstaller {
    val installedKinds = mutableListOf<HyperOsWidgetKind>()
    val retriedKinds = mutableListOf<HyperOsWidgetKind>()

    override fun isLauncherSupported(): Boolean = launcherSupported

    override fun isShortcutPermissionGranted(): Boolean = shortcutGranted

    override fun requestInstall(kind: HyperOsWidgetKind): HyperOsWidgetInstallResult {
        installedKinds += kind
        return installResult
    }

    override suspend fun openPermissionSettingsAndRetry(kind: HyperOsWidgetKind): HyperOsWidgetInstallResult? {
        retriedKinds += kind
        return pendingRetry?.await() ?: retryResult
    }
}
