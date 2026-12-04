package com.illustar0.teishucan.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    fun update_olderRefreshFinishingLast_keepsNewerValue() = runTest {
        val store = createStore()
        val olderVersion = store.nextRefreshVersion()
        val newerVersion = store.nextRefreshVersion()

        store.update(owner, newerVersion) { "newer" }
        store.update(owner, olderVersion) { "older" }

        assertEquals("newer", store.restoredValue.first())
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

}

private class FakeSnapshotSession(
    override val snapshotOwner: Any?,
    override val snapshotSignInId: String?,
    override val isRestoring: Boolean = false,
) : SnapshotSession
