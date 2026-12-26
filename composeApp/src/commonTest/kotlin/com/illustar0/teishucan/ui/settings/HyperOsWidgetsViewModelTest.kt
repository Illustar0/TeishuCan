package com.illustar0.teishucan.ui.settings

import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.ElectricityMeter
import com.illustar0.teishucan.domain.MeterLocation
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.platform.HyperOsWidgetInstallResult
import com.illustar0.teishucan.platform.HyperOsWidgetInstaller
import com.illustar0.teishucan.platform.HyperOsWidgetKind
import com.illustar0.teishucan.platform.HyperOsWidgetRequest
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val SavedAcMeter = MeterReading(
    meter = ElectricityMeter(
        id = "meter-ac",
        name = "空调",
        location = MeterLocation(meterId = "room-301", path = "柳园 / 12号楼 / 3层 / 301"),
    ),
    kilowattHours = 42.5,
)

private val SavedLightMeter = MeterReading(
    meter = ElectricityMeter(
        id = "meter-light",
        name = "照明",
        location = MeterLocation(meterId = "room-302", path = "柳园 / 12号楼 / 3层 / 302"),
    ),
    kilowattHours = 9.4,
)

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
        viewModel.requestInstall(HyperOsWidgetKind.Electricity)

        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertFalse(viewModel.uiState.value.isMeterPickerVisible)
        assertTrue(feedbacks.isEmpty())
    }

    @Test
    fun requestInstall_whenSent_dispatchesRequestedClassWidgetAndEmitsSentFeedback() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Sent)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))

        viewModel.requestInstall(HyperOsWidgetKind.TodayClasses)

        assertEquals(listOf<HyperOsWidgetRequest>(HyperOsWidgetRequest.TodayClasses), installer.installedRequests)
        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun requestInstall_campusCard_dispatchesDirectlyWithoutOpeningMeterPicker() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Sent)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))

        viewModel.requestInstall(HyperOsWidgetKind.CampusCard)

        assertEquals(listOf<HyperOsWidgetRequest>(HyperOsWidgetRequest.CampusCard), installer.installedRequests)
        assertFalse(viewModel.uiState.value.isMeterPickerVisible)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun requestInstall_electricity_opensMeterPickerWithFirstMeterSelectedBeforeInstalling() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Sent)
        val meters = MutableStateFlow<List<MeterReading>?>(listOf(SavedAcMeter, SavedLightMeter))
        val viewModel = HyperOsWidgetsViewModel(
            widgetInstaller = PlatformFeature.Available(installer),
            savedMeters = meters,
        )

        viewModel.requestInstall(HyperOsWidgetKind.Electricity)

        assertTrue(viewModel.uiState.value.shouldShowMeterPickerSheet)
        assertEquals("meter-ac", viewModel.uiState.value.selectedMeterId)
        assertTrue(installer.installedRequests.isEmpty())
    }

    @Test
    fun confirmElectricityInstall_dispatchesChosenMeterIdAndClosesPicker() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.Sent)
        val meters = MutableStateFlow<List<MeterReading>?>(listOf(SavedAcMeter, SavedLightMeter))
        val viewModel = HyperOsWidgetsViewModel(
            widgetInstaller = PlatformFeature.Available(installer),
            savedMeters = meters,
        )
        viewModel.requestInstall(HyperOsWidgetKind.Electricity)
        viewModel.selectMeter("meter-light")

        viewModel.confirmElectricityInstall()

        assertFalse(viewModel.uiState.value.isMeterPickerVisible)
        assertEquals(
            listOf<HyperOsWidgetRequest>(HyperOsWidgetRequest.Electricity("meter-light")),
            installer.installedRequests,
        )
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun confirmElectricityInstall_whenPermissionRequired_retriesSameChosenMeterAfterGrant() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(
            installResult = HyperOsWidgetInstallResult.PermissionRequired,
            retryResult = HyperOsWidgetInstallResult.Sent,
        )
        val meters = MutableStateFlow<List<MeterReading>?>(listOf(SavedAcMeter, SavedLightMeter))
        val viewModel = HyperOsWidgetsViewModel(
            widgetInstaller = PlatformFeature.Available(installer),
            savedMeters = meters,
        )
        viewModel.requestInstall(HyperOsWidgetKind.Electricity)
        viewModel.selectMeter("meter-light")
        viewModel.confirmElectricityInstall()

        assertFalse(viewModel.uiState.value.isMeterPickerVisible)
        assertTrue(viewModel.uiState.value.isPermissionDialogVisible)
        assertEquals(HyperOsWidgetRequest.Electricity("meter-light"), viewModel.uiState.value.pendingPermissionRequest)

        viewModel.confirmPermissionSettings()

        assertEquals(
            listOf<HyperOsWidgetRequest>(HyperOsWidgetRequest.Electricity("meter-light")),
            installer.retriedRequests,
        )
        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertEquals(HyperOsWidgetFeedback.Sent, viewModel.feedback.first())
    }

    @Test
    fun meterPicker_waitsForSavedMetersToFinishLoadingUnlessSignedOut() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller()
        val meters = MutableStateFlow<List<MeterReading>?>(null)
        val account = MutableStateFlow<AccountState>(AccountState.Restoring)
        val viewModel = HyperOsWidgetsViewModel(
            widgetInstaller = PlatformFeature.Available(installer),
            savedMeters = meters,
            accountState = account,
        )

        viewModel.requestInstall(HyperOsWidgetKind.Electricity)
        assertFalse(viewModel.uiState.value.shouldShowMeterPickerSheet)

        meters.value = listOf(SavedAcMeter)
        assertTrue(viewModel.uiState.value.shouldShowMeterPickerSheet)
        assertEquals("meter-ac", viewModel.uiState.value.selectedMeterId)

        viewModel.dismissMeterPicker()
        assertFalse(viewModel.uiState.value.shouldShowMeterPickerSheet)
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
    fun dismissPermissionDialog_clearsPendingPermissionRequest() = runTest(mainDispatcher) {
        val installer = RecordingHyperOsWidgetInstaller(installResult = HyperOsWidgetInstallResult.PermissionRequired)
        val viewModel = HyperOsWidgetsViewModel(PlatformFeature.Available(installer))
        viewModel.requestInstall(HyperOsWidgetKind.TodayClasses)

        viewModel.dismissPermissionDialog()

        assertFalse(viewModel.uiState.value.isPermissionDialogVisible)
        assertNull(viewModel.uiState.value.pendingPermissionRequest)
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
        viewModel.requestInstall(HyperOsWidgetKind.Electricity)
        viewModel.confirmPermissionSettings()

        assertTrue(viewModel.uiState.value.isSubmitting)
        assertFalse(viewModel.uiState.value.isMeterPickerVisible)
        assertEquals(listOf<HyperOsWidgetRequest>(HyperOsWidgetRequest.NextClassTime), installer.installedRequests)
        assertEquals(listOf<HyperOsWidgetRequest>(HyperOsWidgetRequest.NextClassTime), installer.retriedRequests)

        gate.complete(HyperOsWidgetInstallResult.Sent)
        assertFalse(viewModel.uiState.value.isSubmitting)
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

        assertFalse(viewModel.uiState.value.isSubmitting)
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
    val installedRequests = mutableListOf<HyperOsWidgetRequest>()
    val retriedRequests = mutableListOf<HyperOsWidgetRequest>()

    override fun isLauncherSupported(): Boolean = launcherSupported

    override fun isShortcutPermissionGranted(): Boolean = shortcutGranted

    override suspend fun requestInstall(request: HyperOsWidgetRequest): HyperOsWidgetInstallResult {
        installedRequests += request
        return installResult
    }

    override suspend fun openPermissionSettingsAndRetry(
        request: HyperOsWidgetRequest,
    ): HyperOsWidgetInstallResult? {
        retriedRequests += request
        return pendingRetry?.await() ?: retryResult
    }
}
