package com.illustar0.teishucan.platform

import com.illustar0.teishucan.widget.MiuiClassWidgetReceiver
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
    fun unsupportedLauncherReceivesNoBroadcast() {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { false } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Unsupported, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun allowedShortcutOperationSendsTheRequestedWidget() {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Allowed } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertEquals(MiuiNextClassWidgetReceiver::class.java, gateway.broadcasts.single())
    }

    @Test
    fun deniedShortcutOperationRequiresPermissionWithoutSending() {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Denied } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.PermissionRequired, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun launcherQueryFailureFailsTheInstall() {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { throw SecurityException() } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun missingAppOpMethodFailsTheInstallWithoutRequestingPermission() {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { throw NoSuchMethodException() } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun rejectedBroadcastFailsTheInstall() {
        val gateway = FakeWidgetGateway().apply { send = { throw SecurityException() } }

        val result = HyperOsWidgetRequests(gateway).requestInstall(HyperOsWidgetKind.TodayClasses)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
    }
}

class HyperOsWidgetPermissionRetryTest {
    @Test
    fun grantingPermissionInEditorInstallsTheRequestedWidget() = runTest {
        val gateway = FakeWidgetGateway().apply {
            shortcutMode = { Denied }
            editor = {
                shortcutMode = { Allowed }
                true
            }
        }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClassTime)

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertEquals(MiuiNextClassTimeWidgetReceiver::class.java, gateway.broadcasts.single())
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

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.TodayClasses)

        assertEquals(HyperOsWidgetInstallResult.Sent, result)
        assertEquals(listOf("editor", "details"), gateway.openedSettings)
        assertEquals(MiuiTodayClassesWidgetReceiver::class.java, gateway.broadcasts.single())
    }

    @Test
    fun returningWithoutPermissionDoesNotRequestItAgain() = runTest {
        val gateway = FakeWidgetGateway().apply { shortcutMode = { Denied } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)

        assertNull(result)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun detachedActivityStopsTheRetryWithoutOpeningAppDetails() = runTest {
        val gateway = FakeWidgetGateway().apply { editor = { false } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)

        assertNull(result)
        assertEquals(listOf("editor"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun missingActivityFailsBeforeOpeningSettings() = runTest {
        val gateway = FakeWidgetGateway().apply { hasActivity = false }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)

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

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertEquals(listOf("editor", "details"), gateway.openedSettings)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun unsupportedLauncherAfterReturningReceivesNoBroadcast() = runTest {
        val gateway = FakeWidgetGateway().apply { launcherCheck = { false } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Unsupported, result)
        assertTrue(gateway.broadcasts.isEmpty())
    }

    @Test
    fun rejectedBroadcastAfterReturningDoesNotTriggerFallback() = runTest {
        val gateway = FakeWidgetGateway().apply { send = { throw SecurityException() } }

        val result = HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)

        assertEquals(HyperOsWidgetInstallResult.Failed, result)
        assertEquals(listOf("editor"), gateway.openedSettings)
    }

    @Test
    fun cancellingTheEditorPropagatesWithoutOpeningAppDetails() = runTest {
        val cancellation = CancellationException("Editor cancelled")
        val gateway = FakeWidgetGateway().apply { editor = { throw cancellation } }

        val thrown = assertFailsWith<CancellationException> {
            HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)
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
            HyperOsWidgetRequests(gateway).openPermissionSettingsAndRetry(HyperOsWidgetKind.NextClass)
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
    val broadcasts = mutableListOf<Class<out MiuiClassWidgetReceiver>>()
    var send: (Class<out MiuiClassWidgetReceiver>) -> Unit = { broadcasts.add(it) }

    override fun hasExportedReceiver(): Boolean = launcherCheck()

    override fun checkAppOp(operation: Int): Int {
        assertEquals(ShortcutOperation, operation)
        return shortcutMode()
    }

    override fun sendInstall(receiver: Class<out MiuiClassWidgetReceiver>) = send(receiver)

    override suspend fun openPermissionEditor(): Boolean {
        openedSettings.add("editor")
        return editor()
    }

    override suspend fun openAppDetails(): Boolean {
        openedSettings.add("details")
        return details()
    }
}
