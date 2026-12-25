package com.illustar0.teishucan.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

private const val Initial = "initial"
private val MaxAge = 1.hours

@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotStoreTest {
    private val owner = Any()
    private val session = MutableStateFlow<SnapshotSession>(FakeSnapshotSession(owner, "sign-in-a"))

    private fun TestScope.createStore(): SnapshotStore<String> {
        val rawStore = JsonDataStore(
            path = "/datastore/snapshot.json".toPath(),
            serializer = JsonSerializer(null, Snapshot.serializer(String.serializer()).nullable),
            scope = backgroundScope,
            fileSystem = FakeFileSystem(),
        )
        return SnapshotStore(rawStore, initial = Initial, session = session, scope = backgroundScope)
    }

    private suspend fun SnapshotStore<String>.isStale(): Boolean = isStaleAt(Clock.System.now(), MaxAge)

    @Test
    fun update_currentOwner_storesValueAsChecked() = runTest {
        val store = createStore()

        store.update(owner, store.nextRefreshVersion()) { "fetched" }

        assertEquals("fetched", store.restoredValue.first())
        assertFalse(store.isStale())
    }

    @Test
    fun update_endedOwner_isIgnored() = runTest {
        val store = createStore()

        store.update(Any(), store.nextRefreshVersion()) { "late" }

        assertEquals(Initial, store.restoredValue.first())
    }

    @Test
    fun update_olderRefreshFinishingLast_keepsNewerValue() = runTest {
        val store = createStore()
        val olderVersion = store.nextRefreshVersion()
        val newerVersion = store.nextRefreshVersion()

        store.update(owner, newerVersion) { "newer" }
        store.update(owner, olderVersion) { "older" }

        assertEquals("newer", store.restoredValue.first())
    }

    @Test
    fun amend_withoutCheckedSnapshot_storesValueButStaysStale() = runTest {
        val store = createStore()

        store.amend(owner) { "partial" }

        assertEquals("partial", store.restoredValue.first())
        assertTrue(store.isStale())
    }

    @Test
    fun expire_refreshStartedBeforeIt_cannotMarkValueFreshAgain() = runTest {
        val store = createStore()
        store.update(owner, store.nextRefreshVersion()) { "cached" }
        val inFlightVersion = store.nextRefreshVersion()

        store.expire()
        runCurrent()
        store.update(owner, inFlightVersion) { "in flight" }

        assertEquals("cached", store.restoredValue.first())
        assertTrue(store.isStale())

        store.update(owner, store.nextRefreshVersion()) { "refreshed" }

        assertEquals("refreshed", store.restoredValue.first())
        assertFalse(store.isStale())
    }

    @Test
    fun clear_wipesValueAndRejectsOlderInFlightRefresh() = runTest {
        val store = createStore()
        store.update(owner, store.nextRefreshVersion()) { "cached" }
        val inFlightVersion = store.nextRefreshVersion()

        store.clear()

        assertEquals(Initial, store.restoredValue.first())

        store.update(owner, inFlightVersion) { "stale" }

        assertEquals(Initial, store.restoredValue.first())

        store.update(owner, store.nextRefreshVersion()) { "fresh" }

        assertEquals("fresh", store.restoredValue.first())
    }

    @Test
    fun signInChange_deletesSnapshotOfPreviousSignIn() = runTest {
        val store = createStore()
        store.update(owner, store.nextRefreshVersion()) { "account a" }

        session.value = FakeSnapshotSession(Any(), "sign-in-b")
        runCurrent()

        assertEquals(Initial, store.restoredValue.first())

        session.value = FakeSnapshotSession(owner, "sign-in-a")
        runCurrent()

        assertEquals(Initial, store.restoredValue.first())
    }

    @Test
    fun restoredValue_whileSessionRestoring_waitsForRestore() = runTest {
        session.value = FakeSnapshotSession(snapshotOwner = null, snapshotSignInId = null, isRestoring = true)
        val store = createStore()

        val restored = async { store.restoredValue.first() }
        runCurrent()

        assertFalse(restored.isCompleted)

        session.value = FakeSnapshotSession(owner, "sign-in-a")

        assertEquals(Initial, restored.await())
    }

    @Test
    fun restoredSnapshot_exposesFetchedAtOnUpdateAndClearsTimestampOnExpire() = runTest {
        val store = createStore()
        assertNull(store.restoredSnapshot.first().fetchedAt)

        store.update(owner, store.nextRefreshVersion()) { "42.5" }
        val checked = store.restoredSnapshot.first()
        assertEquals("42.5", checked.value)
        assertNotNull(checked.fetchedAt)

        store.expire()
        runCurrent()
        val expired = store.restoredSnapshot.first()
        assertEquals("42.5", expired.value)
        assertNull(expired.fetchedAt)
    }
}

private class FakeSnapshotSession(
    override val snapshotOwner: Any?,
    override val snapshotSignInId: String?,
    override val isRestoring: Boolean = false,
) : SnapshotSession
