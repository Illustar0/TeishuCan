package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.StartDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okio.Buffer
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use
import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesStorageTest {
    private val serializer = JsonSerializer(AppPreferences(), AppPreferences.serializer())

    private suspend fun read(json: String): AppPreferences = serializer.readFrom(Buffer().writeUtf8(json))

    @Test
    fun readFrom_writtenPreferences_returnsThem() = runTest {
        val preferences = AppPreferences(
            startDestination = StartDestination.Timetable,
            externalLinkMode = ExternalLinkMode.SystemBrowser,
            isDiagnosticsEnabled = false,
            isFileLoggingEnabled = true,
            lastClassroomCampusId = 42L,
            isAutoUpdateCheckEnabled = false,
            isUpdateBadgeEnabled = false,
            githubUpdateChannel = GithubUpdateChannel.Custom,
            customGithubProxyUrl = "https://proxy.example.com/",
        )
        val output = Buffer()

        serializer.writeTo(preferences, output)

        assertEquals(preferences, read(output.readUtf8()))
    }

    @Test
    fun readFrom_unknownEnumName_defaultsOnlyThatField() = runTest {
        val preferences = read("""{"startDestination":"RemovedTab","isDiagnosticsEnabled":false}""")

        assertEquals(AppPreferences(isDiagnosticsEnabled = false), preferences)
    }

    @Test
    fun writeTo_defaultPreferences_writesEveryProperty() = runTest {
        val output = Buffer()

        serializer.writeTo(AppPreferences(), output)

        val writtenKeys = Json.parseToJsonElement(output.readUtf8()).jsonObject.keys
        assertEquals(AppPreferences.serializer().descriptor.elementNames.toSet(), writtenKeys)
    }

    @Test
    fun snapshotPayloadBytes_ignoresEmptyNullMarkerAndMissingFiles() {
        val fs = FakeFileSystem()
        val emptySnapshot = "/datastore/empty.json".toPath()
        val populatedSnapshot = "/datastore/timetable.json".toPath()
        val missingSnapshot = "/datastore/missing.json".toPath()
        fs.createDirectories("/datastore".toPath())
        fs.sink(emptySnapshot).buffer().use { it.writeUtf8("null") }
        val payload = """{"signInId":"1"}"""
        fs.sink(populatedSnapshot).buffer().use { it.writeUtf8(payload) }

        val total = snapshotPayloadBytes(listOf(emptySnapshot, populatedSnapshot, missingSnapshot), fs)

        assertEquals(payload.encodeToByteArray().size.toLong(), total)
    }

    @Test
    fun snapshotStoreClear_wipesValueAndRejectsInFlightOlderRefreshVersion() = runTest {
        val fs = FakeFileSystem()
        val rawStore = JsonDataStore(
            path = "/datastore/snapshot.json".toPath(),
            serializer = JsonSerializer(null, Snapshot.serializer(String.serializer()).nullable),
            scope = backgroundScope,
            fileSystem = fs,
        )
        val owner = Any()
        val session = MutableStateFlow<SnapshotSession>(FakeSnapshotSession(owner, snapshotSignInId = "sign-in"))
        val snapshotStore = SnapshotStore(rawStore, initial = "empty", session = session, scope = backgroundScope)

        val initialVersion = snapshotStore.nextRefreshVersion()
        snapshotStore.update(owner, initialVersion) { "cached" }
        assertEquals("cached", snapshotStore.restoredValue.first())

        val staleInFlightVersion = snapshotStore.nextRefreshVersion()
        snapshotStore.clear()
        assertEquals("empty", snapshotStore.restoredValue.first())

        snapshotStore.update(owner, staleInFlightVersion) { "stale" }
        assertEquals("empty", snapshotStore.restoredValue.first())

        val freshVersion = snapshotStore.nextRefreshVersion()
        snapshotStore.update(owner, freshVersion) { "fresh" }
        assertEquals("fresh", snapshotStore.restoredValue.first())
    }
}

private class FakeSnapshotSession(
    override val snapshotOwner: Any,
    override val snapshotSignInId: String,
) : SnapshotSession {
    override val isRestoring: Boolean = false
}
