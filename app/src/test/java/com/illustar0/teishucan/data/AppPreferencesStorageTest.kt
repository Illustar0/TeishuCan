package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.domain.StartDestination
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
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
            lastClassroomCampusId = 42L,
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
    fun snapshotPayloadBytes_ignoresEmptyNullMarkerAndMissingFiles() {
        val emptySnapshot = temporaryFolder.newFile("empty.json").apply { writeText("null") }
        val populatedSnapshot = temporaryFolder.newFile("timetable.json").apply { writeText("""{"signInId":"1"}""") }
        val missingSnapshot = temporaryFolder.root.resolve("missing.json")

        val total = snapshotPayloadBytes(listOf(emptySnapshot, populatedSnapshot, missingSnapshot))

        assertEquals(populatedSnapshot.length(), total)
    }
}
