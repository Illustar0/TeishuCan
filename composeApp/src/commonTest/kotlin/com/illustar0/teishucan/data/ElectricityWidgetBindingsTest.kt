package com.illustar0.teishucan.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

private val BaseInstant = Instant.parse("2026-12-25T10:00:00Z")

@OptIn(ExperimentalCoroutinesApi::class)
class ElectricityWidgetBindingsTest {
    private fun TestScope.createBindings(): ElectricityWidgetBindings {
        val stores = JsonDataStoreFactory(
            datastoreDir = "/datastore".toPath(),
            fileSystem = FakeFileSystem(),
            applicationScope = backgroundScope,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        return ElectricityWidgetBindings(stores)
    }

    @Test
    fun bindAndUnbind_updatesIndividualWidgetMappingsWithoutAffectingSiblings() = runTest {
        val bindings = createBindings()

        bindings.bind(appWidgetId = 11, meterId = "meter-ac")
        bindings.bind(appWidgetId = 12, meterId = "meter-light")
        assertEquals(mapOf(11 to "meter-ac", 12 to "meter-light"), bindings.bindings.first())

        bindings.unbind(intArrayOf(11))
        assertEquals(mapOf(12 to "meter-light"), bindings.bindings.first())
    }

    @Test
    fun restore_remapsOldBackupIdsToNewLauncherIds() = runTest {
        val bindings = createBindings()
        bindings.bind(appWidgetId = 101, meterId = "meter-ac")
        bindings.bind(appWidgetId = 102, meterId = "meter-light")

        val restored = bindings.restore(
            oldWidgetIds = intArrayOf(101, 999),
            newWidgetIds = intArrayOf(201, 209),
            now = BaseInstant,
        )

        assertTrue(restored)
        assertEquals(mapOf(201 to "meter-ac", 102 to "meter-light"), bindings.bindings.first())
    }

    @Test
    fun restore_recoversBindingWhenSourceHostDeletesOldWidgetBeforeTargetHostRemaps() = runTest {
        val bindings = createBindings()
        bindings.bind(appWidgetId = 177, meterId = "meter-ac")
        bindings.unbind(intArrayOf(177), now = BaseInstant)
        assertEquals(emptyMap(), bindings.bindings.first())

        val restored = bindings.restore(
            oldWidgetIds = intArrayOf(177),
            newWidgetIds = intArrayOf(178),
            now = BaseInstant + 2.seconds,
        )

        assertTrue(restored)
        assertEquals(mapOf(178 to "meter-ac"), bindings.bindings.first())
    }

    @Test
    fun restore_doesNotResurrectUnboundWidgetAfterGraceWindowExpires() = runTest {
        val bindings = createBindings()
        bindings.bind(appWidgetId = 177, meterId = "meter-ac")
        bindings.unbind(intArrayOf(177), now = BaseInstant)

        val restored = bindings.restore(
            oldWidgetIds = intArrayOf(177),
            newWidgetIds = intArrayOf(178),
            now = BaseInstant + PendingWidgetClaimTtl + 1.seconds,
        )

        assertFalse(restored)
        assertEquals(emptyMap(), bindings.bindings.first())
    }

    @Test
    fun claimPendingInstalls_assignsQueuedMetersInFifoOrderSkippingAlreadyBoundWidgets() = runTest {
        val bindings = createBindings()
        bindings.bind(appWidgetId = 10, meterId = "existing-meter")
        bindings.enqueuePendingInstall("meter-ac", now = BaseInstant)
        bindings.enqueuePendingInstall("meter-light", now = BaseInstant + 2.seconds)

        val firstClaimed = bindings.claimPendingInstalls(intArrayOf(10, 21), now = BaseInstant + 5.seconds)
        val secondClaimed = bindings.claimPendingInstalls(intArrayOf(10, 21, 22), now = BaseInstant + 6.seconds)

        assertTrue(firstClaimed)
        assertTrue(secondClaimed)
        assertEquals(
            mapOf(10 to "existing-meter", 21 to "meter-ac", 22 to "meter-light"),
            bindings.bindings.first(),
        )
    }

    @Test
    fun claimPendingInstalls_discardsExpiredClaimsWithoutBindingNewWidget() = runTest {
        val bindings = createBindings()
        bindings.enqueuePendingInstall("stale-meter", now = BaseInstant)

        val didClaim = bindings.claimPendingInstalls(
            appWidgetIds = intArrayOf(31),
            now = BaseInstant + PendingWidgetClaimTtl + 1.seconds,
        )

        assertFalse(didClaim)
        assertEquals(emptyMap(), bindings.bindings.first())
    }
}
