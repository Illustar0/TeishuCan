package com.illustar0.teishucan.platform

import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.illustar0.teishucan.widget.MiuiCampusCardWidgetReceiver
import com.illustar0.teishucan.widget.MiuiElectricityWidgetReceiver
import com.illustar0.teishucan.widget.MiuiNextClassTimeWidgetReceiver
import com.illustar0.teishucan.widget.MiuiNextClassWidgetReceiver
import com.illustar0.teishucan.widget.MiuiTodayClassesWidgetReceiver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

private const val ShortcutOperation = 10017
private const val Allowed = 0
private const val Denied = 1

class AndroidHyperOsWidgetInstallerTest {
    @Test
    fun launcherWithoutAnExportedReceiverIsUnsupported() {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { false } }

        assertFalse(HyperOsWidgetRequests(gateway).isLauncherSupported())
    }

    @Test
    fun launcherQueryFailureHidesTheFeature() {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { throw SecurityException() } }

        assertFalse(HyperOsWidgetRequests(gateway).isLauncherSupported())
    }

    @Test
    fun unavailableAppOpDoesNotReportPermissionGranted() {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { throw NoSuchMethodException() } }

        assertFalse(HyperOsWidgetRequests(gateway).isShortcutPermissionGranted())
    }

    @Test
    fun allowedShortcutOperationReportsPermissionGranted() {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Allowed } }

        assertTrue(HyperOsWidgetRequests(gateway).isShortcutPermissionGranted())
    }

    @Test
    fun unsupportedLauncherReceivesNoBroadcast() = runTest {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { false } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Unsupported, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun allowedShortcutOperationSendsTheRequestedWidget() = runTest {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Allowed } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertTrue(gateway.enqueuedMeterIds.isEmpty())
        assertEquals(MiuiNextClassWidgetReceiver::class.java, gateway.broadcasts.single())
    }

    @Test
    fun allowedShortcutOperationQueuesMeterBeforeSendingElectricityWidget() = runTest {
        val events = mutableListOf<String>()
        val gateway = FakeWidgetGateway().apply {
            shortcutMode = { Allowed }
            enqueueMeter = { meterId ->
                events += "enqueue:$meterId"
                enqueuedMeterIds += meterId
            }
            send = { receiver ->
                events += "send:${receiver.simpleName}"
                broadcasts += receiver
            }
        }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.Electricity("meter-ac"))

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertEquals(listOf("enqueue:meter-ac", "send:MiuiElectricityWidgetReceiver"), events)
        assertEquals(MiuiElectricityWidgetReceiver::class.java, gateway.broadcasts.single())
    }

    @Test
    fun deniedShortcutOperationRequiresPermissionWithoutEnqueueingOrSending() = runTest {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Denied } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.Electricity("meter-ac"))

        assertEquals(HyperOsWidgetInstallResult.PermissionRequired, result)
        assertTrue(gateway.enqueuedMeterIds.isEmpty())
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun launcherQueryFailureFailsTheInstall() = runTest {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { throw SecurityException() } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun missingAppOpMethodFailsTheInstallWithoutRequestingPermission() = runTest {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { throw NoSuchMethodException() } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun rejectedBroadcastFailsTheInstall() = runTest {
        val gateway = FakeWidgetGateway().apply { send = { throw SecurityException() } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.TodayClasses)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
    }
}

class HyperOsCampusCardWidgetInstallTest {
    @Test
    fun allowedShortcutOperationSendsCampusCardWidgetWithoutEnqueueingMeter() = runTest {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Allowed } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetRequest.CampusCard)

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertTrue(gateway.enqueuedMeterIds.isEmpty())
        assertEquals(MiuiCampusCardWidgetReceiver::class.java, gateway.broadcasts.single())
    }
}

class HyperOsWidgetPermissionRetryTest {
    @Test
    fun grantingPermissionInEditorInstallsTheRequestedElectricityWidget() = runTest {
        val gateway = FakeWidgetGateway().apply {
            shortcutMode = { Denied }
            editor = {
                shortcutMode = { Allowed }
                true
            }
        }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(
            HyperOsWidgetRequest.Electricity("meter-light"),
        )

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertEquals(listOf("meter-light"), gateway.enqueuedMeterIds)
        assertEquals(MiuiElectricityWidgetReceiver::class.java, gateway.broadcasts.single())
    }

    @Test
    fun inaccessibleEditorFallsBackToAppDetailsAndRetriesAfterGrant() = runTest {
        val gateway = FakeWidgetGateway().apply {
            shortcutMode = { Denied }
            editor = { throw SecurityException() }
            details = {
                shortcutMode = { Allowed }
                true
            }
        }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.TodayClasses)

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertEquals(listOf("editor", "details"), gateway.openedSettings)
        assertEquals(MiuiTodayClassesWidgetReceiver::class.java, gateway.broadcasts.single())
    }

    @Test
    fun returningWithoutPermissionDoesNotRequestItAgain() = runTest {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Denied } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClassTime)

        assertNull(result)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun detachedActivityStopsTheRetryWithoutOpeningAppDetails() = runTest {
        val gateway = FakeWidgetGateway().apply { editor = { false } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)

        assertNull(result)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun missingActivityFailsBeforeOpeningSettings() = runTest {
        val gateway = FakeWidgetGateway().apply { hasActivity = false }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertTrue(gateway.openedSettings.isEmpty())
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun inaccessibleEditorAndAppDetailsFailTheRetry() = runTest {
        val gateway = FakeWidgetGateway().apply {
            editor = { throw SecurityException() }
            details = { throw IllegalStateException("App details unavailable") }
        }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertEquals(listOf("editor", "details"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun unsupportedLauncherAfterReturningReceivesNoBroadcast() = runTest {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { false } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Unsupported, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun rejectedBroadcastAfterReturningDoesNotTriggerFallback() = runTest {
        val gateway = FakeWidgetGateway().apply { send = { throw SecurityException() } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertEquals(listOf("editor"), gateway.openedSettings)
    }

    @Test
    fun cancellingTheEditorPropagatesWithoutOpeningAppDetails() = runTest {
        val cancellation = CancellationException("Editor cancelled")
        val gateway = FakeWidgetGateway().apply { editor = { throw cancellation } }

        val thrown = assertFailsWith<CancellationException> {
            HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)
        }

        assertSame(cancellation, thrown)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun cancellingAppDetailsPropagatesWithoutSending() = runTest {
        val cancellation = CancellationException("App details cancelled")
        val gateway = FakeWidgetGateway().apply {
            editor = { throw SecurityException() }
            details = { throw cancellation }
        }

        val thrown = assertFailsWith<CancellationException> {
            HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetRequest.NextClass)
        }

        assertSame(cancellation, thrown)
        assertTrue(gateway.broadcasts.isEmpty())
    }
}

private class FakeWidgetGateway : HyperOsWidgetGateway {
    override var hasActivity = true
    var launcherCheck = { true }
    var shortcutMode = { Allowed }
    var editor = { true }
    var details = { true }
    val openedSettings = mutableListOf<String>()
    val enqueuedMeterIds = mutableListOf<String>()
    val broadcasts = mutableListOf<Class<out GlanceAppWidgetReceiver>>()
    var enqueueMeter: (String) -> Unit = { enqueuedMeterIds.add(it) }
    var send: (Class<out GlanceAppWidgetReceiver>) -> Unit = { broadcasts.add(it) }

    override fun hasExportedReceiver(): Boolean = launcherCheck()

    override fun checkAppOp(operation: Int): Int {
        assertEquals(ShortcutOperation, operation)
        return shortcutMode()
    }

    override suspend fun enqueueElectricityMeter(meterId: String) = enqueueMeter(meterId)

    override fun sendInstall(receiver: Class<out GlanceAppWidgetReceiver>) = send(receiver)

    override suspend fun openPermissionEditor(): Boolean {
        openedSettings.add("editor")
        return editor()
    }

    override suspend fun openAppDetails(): Boolean {
        openedSettings.add("details")
        return details()
    }
}
