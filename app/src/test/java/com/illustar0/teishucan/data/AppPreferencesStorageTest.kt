package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.StartDestination
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppPreferencesStorageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val serializer = JsonSerializer(AppPreferences(), AppPreferences.serializer())

    private suspend fun read(json: String): AppPreferences = serializer.readFrom(json.byteInputStream())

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
        val output = ByteArrayOutputStream()

        serializer.writeTo(preferences, output)

        assertEquals(preferences, read(output.toString()))
    }

    @Test
    fun readFrom_unknownEnumName_defaultsOnlyThatField() = runTest {
        val preferences = read("""{"startDestination":"RemovedTab","isDiagnosticsEnabled":false}""")

        assertEquals(AppPreferences(isDiagnosticsEnabled = false), preferences)
    }

    @Test
    fun writeTo_defaultPreferences_writesEveryProperty() = runTest {
        val output = ByteArrayOutputStream()

        serializer.writeTo(AppPreferences(), output)

        val writtenKeys = Json.parseToJsonElement(output.toString()).jsonObject.keys
        assertEquals(AppPreferences.serializer().descriptor.elementNames.toSet(), writtenKeys)
    }

    @Test
    fun snapshotPayloadBytes_ignoresEmptyNullMarkerAndMissingFiles() {
        val emptySnapshot = temporaryFolder.newFile("empty.json").apply { writeText("null") }
        val populatedSnapshot = temporaryFolder.newFile("timetable.json").apply { writeText("""{"signInId":"1"}""") }
        val missingSnapshot = temporaryFolder.root.resolve("missing.json")

        val total = snapshotPayloadBytes(listOf(emptySnapshot, populatedSnapshot, missingSnapshot))

        assertEquals(populatedSnapshot.length(), total)
    }

    @Test
    fun snapshotStoreClear_wipesValueAndRejectsInFlightOlderRefreshVersion() = runTest {
        val file = temporaryFolder.newFile("snapshot.json")
        val rawStore = JsonDataStore(
            file = file,
            serializer = JsonSerializer(null, Snapshot.serializer(String.serializer()).nullable),
            scope = backgroundScope,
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
