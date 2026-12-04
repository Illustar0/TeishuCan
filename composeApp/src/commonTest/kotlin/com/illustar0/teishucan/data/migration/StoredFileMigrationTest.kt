package com.illustar0.teishucan.data.migration

import com.illustar0.teishucan.data.JsonDataStoreFactory
import com.illustar0.teishucan.data.TimetableExportSettingsFileName
import com.illustar0.teishucan.data.TimetableSnapshotFileName
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.TimetableExportReminder
import com.illustar0.teishucan.domain.TimetableExportSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

/** v1.0.x 写下的课表导出设置，日历 ID 是 Android 日历表的数字主键。 */
private const val V1ExportSettings =
    """{"targetCalendarId":9,"customCalendarName":"My Schedule",""" +
        """"customCalendarColor":"Green","reminder":"Minutes30","onlyPinned":false}"""

class StoredFileMigrationTest {
    private val fileSystem = FakeFileSystem()
    private val datastoreDir = "/datastore".toPath()
    private val exportSettings = datastoreDir / TimetableExportSettingsFileName

    init {
        fileSystem.createDirectories(datastoreDir)
    }

    @Test
    fun stringifyNumericCalendarId_v1Settings_rewritesIdAsStringAndKeepsOtherKeys() {
        fileSystem.writeText(exportSettings, V1ExportSettings)

        stringifyNumericCalendarId(fileSystem, exportSettings)

        val migrated = Json.parseToJsonElement(fileSystem.readText(exportSettings)).jsonObject
        assertEquals(JsonPrimitive("9"), migrated["targetCalendarId"])
        assertEquals(Json.parseToJsonElement(V1ExportSettings).jsonObject.keys, migrated.keys)
    }

    @Test
    fun stringifyNumericCalendarId_currentSettings_leavesFileUntouched() {
        val current = """{"targetCalendarId":"A1B2C3D4-UUID","onlyPinned":false}"""
        fileSystem.writeText(exportSettings, current)

        stringifyNumericCalendarId(fileSystem, exportSettings)

        assertEquals(current, fileSystem.readText(exportSettings))
    }

    @Test
    fun stringifyNumericCalendarId_unreadableJson_leavesItToDataStore() {
        val corrupted = """{"targetCalendarId":"""
        fileSystem.writeText(exportSettings, corrupted)

        stringifyNumericCalendarId(fileSystem, exportSettings)

        assertEquals(corrupted, fileSystem.readText(exportSettings))
    }

    @Test
    fun stringifyNumericCalendarId_missingFile_createsNothing() {
        stringifyNumericCalendarId(fileSystem, exportSettings)

        assertFalse(fileSystem.exists(exportSettings))
    }

    @Test
    fun deleteRawTimetableSnapshot_v1RawSnapshot_deletesOnlyTheRawSnapshot() {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        fileSystem.writeText(snapshot, "null")
        fileSystem.writeText(rawSnapshot, "{}")

        deleteRawTimetableSnapshot(fileSystem, snapshot)

        assertFalse(fileSystem.exists(rawSnapshot))
        assertEquals("null", fileSystem.readText(snapshot))
    }

    @Test
    fun deleteRawTimetableSnapshot_noRawSnapshot_doesNothing() {
        deleteRawTimetableSnapshot(fileSystem, datastoreDir / TimetableSnapshotFileName)

        assertEquals(emptyList(), fileSystem.list(datastoreDir))
    }

    @Test
    fun openExportSettings_v1File_readsCurrentSettings() = runTest {
        fileSystem.writeText(exportSettings, V1ExportSettings)
        val stores = JsonDataStoreFactory(
            datastoreDir = datastoreDir,
            fileSystem = fileSystem,
            applicationScope = backgroundScope,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        val settings = stores.create(
            name = TimetableExportSettingsFileName,
            defaultValue = TimetableExportSettings(),
            serializer = TimetableExportSettings.serializer(),
        ).data.first()

        val expected = TimetableExportSettings(
            targetCalendarId = "9",
            customCalendarName = "My Schedule",
            customCalendarColor = SeedColor.Green,
            reminder = TimetableExportReminder.Minutes30,
            onlyPinned = false,
        )
        assertEquals(expected, settings)
    }
}

private fun FileSystem.writeText(path: Path, text: String) {
    sink(path).buffer().use { it.writeUtf8(text) }
}

private fun FileSystem.readText(path: Path): String = source(path).buffer().use { it.readUtf8() }
