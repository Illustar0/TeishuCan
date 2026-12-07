package com.illustar0.teishucan.data.migration

import com.illustar0.teishucan.data.JsonDataStoreFactory
import com.illustar0.teishucan.data.Snapshot
import com.illustar0.teishucan.data.SnapshotSession
import com.illustar0.teishucan.data.StoreJson
import com.illustar0.teishucan.data.TimetableCacheSnapshot
import com.illustar0.teishucan.data.TimetableExportSettingsFileName
import com.illustar0.teishucan.data.TimetableSnapshotFileName
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.TimetableExportReminder
import com.illustar0.teishucan.domain.TimetableExportSettings
import com.illustar0.teishucan.domain.TimetableTerm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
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

/** v1.0.x 写下的课表快照，包含未加载的历史学期与已加载的当前学期。 */
private val V1TimetableSnapshot =
    """
    {
      "signInId": "sign-in-1",
      "fetchedAt": "2026-12-06T04:06:27.158980Z",
      "value": [
        {
          "id": "51",
          "schoolYear": "1996-1997",
          "number": "1",
          "startDate": "1996-09-02",
          "endDate": "1996-09-08",
          "weeks": [
            {
              "number": 1,
              "dates": [
                "1996-09-02", "1996-09-03", "1996-09-04", "1996-09-05",
                "1996-09-06", "1996-09-07", "1996-09-08"
              ],
              "entries": []
            }
          ],
          "units": [],
          "isLoaded": false
        },
        {
          "id": "194",
          "schoolYear": "2026-2027",
          "number": "1",
          "startDate": "2026-09-07",
          "endDate": "2026-09-13",
          "weeks": [
            {
              "number": 1,
              "dates": [
                "2026-09-07", "2026-09-08", "2026-09-09", "2026-09-10",
                "2026-09-11", "2026-09-12", "2026-09-13"
              ],
              "entries": [
                {
                  "classId": 1001,
                  "day": "MONDAY",
                  "date": "2026-09-07",
                  "startPeriod": 1,
                  "startTime": "08:00",
                  "endTime": "09:50",
                  "title": "程序设计",
                  "teacher": "张老师",
                  "location": "南101",
                  "periodSpan": 2
                }
              ]
            }
          ],
          "units": [
            {
              "index": 1,
              "label": "1",
              "dayPart": "Morning",
              "startTime": "08:00",
              "endTime": "08:45"
            },
            {
              "index": 2,
              "label": "2",
              "dayPart": "Morning",
              "startTime": "08:55",
              "endTime": "09:40"
            }
          ],
          "isLoaded": true
        }
      ]
    }
    """.trimIndent()

/** v1.0.x 与 [V1TimetableSnapshot] 配对写下的原始课表快照（学时沿用 v1.0.0 的整数 JSON）。 */
private val V1RawTimetableSnapshot =
    """
    {
      "signInId": "sign-in-1",
      "fetchedAt": "2026-12-06T04:06:27.158980Z",
      "value": {
        "194": {
          "semester": {
            "id": 194,
            "code": "2026-2027-1",
            "nameZh": "2026-2027学年第一学期",
            "schoolYear": "2026-2027",
            "season": "autumn",
            "startDate": "2026-09-07",
            "endDate": "2026-09-13",
            "weekStartOnSunday": false,
            "countInTerm": true,
            "weekIndices": [1]
          },
          "units": [
            {
              "index": 1,
              "nameZh": "第一节",
              "dayPart": "morning",
              "segmentIndex": 1,
              "startTime": "08:00",
              "endTime": "08:45"
            },
            {
              "index": 2,
              "nameZh": "第二节",
              "dayPart": "morning",
              "segmentIndex": 2,
              "startTime": "08:55",
              "endTime": "09:40"
            }
          ],
          "classes": [
            {
              "id": 1001,
              "code": "CS101-01",
              "origin": "regular",
              "course": {
                "id": 2,
                "code": "CS101",
                "nameZh": "程序设计",
                "periodInfo": {"total": 32}
              },
              "scheduleState": "published"
            }
          ],
          "sessions": [
            {
              "classId": 1001,
              "scheduleGroupId": 1,
              "weekIndex": 1,
              "date": "2026-09-07",
              "weekday": 1,
              "startTime": "2026-09-07T08:00:00+08:00",
              "endTime": "2026-09-07T09:50:00+08:00",
              "startUnit": 1,
              "endUnit": 2,
              "teachers": [{"nameZh": "张老师"}],
              "customPlace": "南101",
              "kind": "theory"
            }
          ]
        }
      }
    }
    """.trimIndent()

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
    fun migrateTimetableSnapshot_v1Pair_mergesIntoCacheSnapshotAndDeletesRawFile() {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        fileSystem.writeText(snapshot, V1TimetableSnapshot)
        fileSystem.writeText(rawSnapshot, V1RawTimetableSnapshot)

        migrateTimetableSnapshot(fileSystem, snapshot)

        assertFalse(fileSystem.exists(rawSnapshot))
        val upgraded = StoreJson.decodeFromString(
            Snapshot.serializer(TimetableCacheSnapshot.serializer()),
            fileSystem.readText(snapshot),
        )
        val expectedTerms = StoreJson.decodeFromString(
            Snapshot.serializer(ListSerializer(TimetableTerm.serializer())),
            V1TimetableSnapshot,
        ).value
        assertEquals("sign-in-1", upgraded.signInId)
        assertEquals(Instant.parse("2026-12-06T04:06:27.158980Z"), upgraded.fetchedAt)
        assertEquals(setOf("194"), upgraded.value.timetables.keys)
        assertEquals(expectedTerms, upgraded.value.toTerms())
    }

    @Test
    fun migrateTimetableSnapshot_v1WithoutMatchingRawSnapshot_keepsSemestersAndExpiresTimestamp() {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        fileSystem.writeText(snapshot, V1TimetableSnapshot)
        fileSystem.writeText(rawSnapshot, """{"signInId":"other-user","fetchedAt":null,"value":{}}""")

        migrateTimetableSnapshot(fileSystem, snapshot)

        assertFalse(fileSystem.exists(rawSnapshot))
        val upgraded = StoreJson.decodeFromString(
            Snapshot.serializer(TimetableCacheSnapshot.serializer()),
            fileSystem.readText(snapshot),
        )
        assertNull(upgraded.fetchedAt)
        assertEquals(listOf("51", "194"), upgraded.value.toTerms().map(TimetableTerm::id))
        assertTrue(upgraded.value.toTerms().none(TimetableTerm::isLoaded))
    }

    @Test
    fun migrateTimetableSnapshot_currentSnapshotWithRawFile_leavesSnapshotUntouchedAndDeletesRawFile() {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        val current = """{"signInId":"sign-in-1","fetchedAt":null,"value":{"semesters":[],"timetables":{}}}"""
        fileSystem.writeText(snapshot, current)
        fileSystem.writeText(rawSnapshot, "{}")

        migrateTimetableSnapshot(fileSystem, snapshot)

        assertFalse(fileSystem.exists(rawSnapshot))
        assertEquals(current, fileSystem.readText(snapshot))
    }

    @Test
    fun migrateTimetableSnapshot_nullSnapshotWithRawFile_deletesOnlyTheRawSnapshot() {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        fileSystem.writeText(snapshot, "null")
        fileSystem.writeText(rawSnapshot, "{}")

        migrateTimetableSnapshot(fileSystem, snapshot)

        assertFalse(fileSystem.exists(rawSnapshot))
        assertEquals("null", fileSystem.readText(snapshot))
    }

    @Test
    fun migrateTimetableSnapshot_unreadableSnapshot_leavesSnapshotToDataStoreAndDeletesRawFile() {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        val corrupted = """{"signInId":"""
        fileSystem.writeText(snapshot, corrupted)
        fileSystem.writeText(rawSnapshot, "{}")

        migrateTimetableSnapshot(fileSystem, snapshot)

        assertFalse(fileSystem.exists(rawSnapshot))
        assertEquals(corrupted, fileSystem.readText(snapshot))
    }

    @Test
    fun migrateTimetableSnapshot_noFiles_doesNothing() {
        migrateTimetableSnapshot(fileSystem, datastoreDir / TimetableSnapshotFileName)

        assertEquals(emptyList(), fileSystem.list(datastoreDir))
    }

    @Test
    fun openTimetableSnapshot_v1Files_restoresLoadedTermsThroughSnapshotStore() = runTest {
        val snapshot = datastoreDir / TimetableSnapshotFileName
        val rawSnapshot = datastoreDir / "timetable_raw_snapshot.json"
        fileSystem.writeText(snapshot, V1TimetableSnapshot)
        fileSystem.writeText(rawSnapshot, V1RawTimetableSnapshot)
        val stores = JsonDataStoreFactory(
            datastoreDir = datastoreDir,
            fileSystem = fileSystem,
            applicationScope = backgroundScope,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        val session = MutableStateFlow<SnapshotSession>(
            TestSnapshotSession(snapshotOwner = Any(), snapshotSignInId = "sign-in-1"),
        )

        val restored = stores.createSnapshotStore(
            name = TimetableSnapshotFileName,
            initial = TimetableCacheSnapshot(),
            serializer = TimetableCacheSnapshot.serializer(),
            session = session,
        ).restoredValue.first()

        assertFalse(fileSystem.exists(rawSnapshot))
        val terms = restored.toTerms()
        assertEquals(listOf("51", "194"), terms.map(TimetableTerm::id))
        val currentTerm = terms.last()
        assertTrue(currentTerm.isLoaded)
        assertEquals("程序设计", currentTerm.weeks.single().entries.single().title)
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

private class TestSnapshotSession(
    override val snapshotOwner: Any?,
    override val snapshotSignInId: String?,
    override val isRestoring: Boolean = false,
) : SnapshotSession
