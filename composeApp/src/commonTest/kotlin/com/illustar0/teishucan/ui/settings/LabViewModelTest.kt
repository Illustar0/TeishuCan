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
import kotlin.test.assertNotNull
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
class LabViewModelTest {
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
    fun refreshEnvironment_unavailableFeature_keepsHyperOsStateNull() {
        val viewModel = LabViewModel(PlatformFeature.Unavailable)

        viewModel.refreshEnvironment()

        assertNull(viewModel.hyperOsState.value)
    }

    @Test
    fun refreshEnvironment_unsupportedLauncher_clearsHyperOsState() {
        val installer = FakeHyperOsWidgetInstaller(launcherSupported = false)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))

        viewModel.refreshEnvironment()

        assertNull(viewModel.hyperOsState.value)
    }

    @Test
    fun openSheetAndSelectKind_onSupportedLauncher_preservesSelectionAcrossRefresh() {
        val installer = FakeHyperOsWidgetInstaller(launcherSupported = true)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        viewModel.refreshEnvironment()
        viewModel.openSheet()
        viewModel.selectKind(HyperOsWidgetKind.TodayClasses)

        viewModel.refreshEnvironment()

        val state = assertNotNull(viewModel.hyperOsState.value)
        assertTrue(state.isSheetVisible)
        assertEquals(HyperOsWidgetKind.TodayClasses, state.selectedKind)
    }

    @Test
    fun dismissSheet_hidesBottomSheetWhileKeepingSelectedKind() {
        val installer = FakeHyperOsWidgetInstaller(launcherSupported = true)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        viewModel.refreshEnvironment()
        viewModel.openSheet()
        viewModel.selectKind(HyperOsWidgetKind.NextClassTime)

        viewModel.dismissSheet()

        val state = assertNotNull(viewModel.hyperOsState.value)
        assertFalse(state.isSheetVisible)
        assertEquals(HyperOsWidgetKind.NextClassTime, state.selectedKind)
    }

    @Test
    fun requestInstall_whenSent_closesSheetAndEmitsSentFeedback() = runTest(mainDispatcher) {
        val installer = FakeHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Sent)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        viewModel.refreshEnvironment()
        viewModel.openSheet()
        viewModel.selectKind(HyperOsWidgetKind.NextClassTime)

        viewModel.requestInstall()

        val state = assertNotNull(viewModel.hyperOsState.value)
        assertFalse(state.isSheetVisible)
        assertFalse(state.isPermissionDialogVisible)
        assertEquals(listOf(HyperOsWidgetKind.NextClassTime), installer.installedKinds)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun requestInstall_whenPermissionRequired_closesSheetAndOpensPermissionDialog() = runTest(mainDispatcher) {
        val installer = FakeHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.PermissionRequired)
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        val feedbacks = mutableListOf<HyperOsWidgetFeedback>()
        backgroundScope.launch { viewModel.feedback.collect(feedbacks::add) }
        viewModel.refreshEnvironment()
        viewModel.openSheet()

        viewModel.requestInstall()

        val state = assertNotNull(viewModel.hyperOsState.value)
        assertFalse(state.isSheetVisible)
        assertTrue(state.isPermissionDialogVisible)
        assertTrue(feedbacks.isEmpty())
    }

    @Test
    fun confirmPermissionSettings_whileInFlight_blocksDuplicateSettingsCallsUntilCompleted() = runTest(mainDispatcher) {
        val gate = CompletableDeferred<HyperOsWidgetInstallResult?>()
        val installer = FakeHyperOsWidgetInstaller(
            installResult = HyperOsWidgetInstallResult.PermissionRequired,
            pendingRetry = gate,
        )
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        viewModel.refreshEnvironment()
        viewModel.requestInstall()
        viewModel.confirmPermissionSettings()

        viewModel.confirmPermissionSettings()
        assertTrue(assertNotNull(viewModel.hyperOsState.value).isOpeningSettings)
        assertEquals(1, installer.retriedKinds.size)

        gate.complete(HyperOsWidgetInstallResult.Sent)
        assertFalse(assertNotNull(viewModel.hyperOsState.value).isOpeningSettings)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun confirmPermissionSettings_whenStillDeniedOnReturn_emitsNoFeedback() = runTest(mainDispatcher) {
        val installer = FakeHyperOsWidgetInstaller(
            installResult = HyperOsWidgetInstallResult.PermissionRequired,
            retryResult = null,
        )
        val viewModel = LabViewModel(PlatformFeature.Available(installer))
        val feedbacks = mutableListOf<HyperOsWidgetFeedback>()
        backgroundScope.launch { viewModel.feedback.collect(feedbacks::add) }
        viewModel.refreshEnvironment()
        viewModel.requestInstall()

        viewModel.confirmPermissionSettings()

        val state = assertNotNull(viewModel.hyperOsState.value)
        assertFalse(state.isOpeningSettings)
        assertFalse(state.isPermissionDialogVisible)
        assertTrue(feedbacks.isEmpty())
    }
}

private class FakeHyperOsWidgetInstaller(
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
