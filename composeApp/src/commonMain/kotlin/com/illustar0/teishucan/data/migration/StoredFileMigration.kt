package com.illustar0.teishucan.data.migration

import com.illustar0.teishucan.data.TimetableExportSettingsFileName
import com.illustar0.teishucan.data.TimetableSnapshotFileName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/**
 * 把已发布旧版本留在设备上的一个本机文件升级成当前格式，存储与领域代码因此只认最新格式。
 *
 * 在文件的 DataStore 第一次打开、还没有读写之前运行，迁移结果直接写回磁盘，之后不再需要它。
 * 每条迁移注明它为哪个版本而存在，不再支持从那个版本直接升级时，连同它的测试一起删掉。
 */
internal fun interface StoredFileMigration {
    /** 升级 [fileSystem] 上的 [path]，或清理它旁边被它取代的旧文件；已是当前格式时什么也不做。 */
    fun migrate(fileSystem: FileSystem, path: Path)
}

/** 以文件名为键的全部迁移，由 [com.illustar0.teishucan.data.JsonDataStoreFactory] 在打开文件时查找。 */
internal val StoredFileMigrations: Map<String, StoredFileMigration> = mapOf(
    TimetableExportSettingsFileName to StoredFileMigration(::stringifyNumericCalendarId),
    TimetableSnapshotFileName to StoredFileMigration(::deleteRawTimetableSnapshot),
)

private const val CalendarIdKey = "targetCalendarId"
private const val RawTimetableSnapshotFileName = "timetable_raw_snapshot.json"
private const val MigratingFileSuffix = ".migrating"

/** v1.0.x 按 Android 日历表的数字主键保存 [CalendarIdKey]，现在日历 ID 一律存成字符串。 */
internal fun stringifyNumericCalendarId(fileSystem: FileSystem, path: Path) {
    val settings = fileSystem.readJsonObjectOrNull(path) ?: return
    val calendarId = settings[CalendarIdKey] as? JsonPrimitive ?: return
    if (calendarId is JsonNull || calendarId.isString) return
    val migrated = JsonObject(settings + (CalendarIdKey to JsonPrimitive(calendarId.content)))
    fileSystem.replaceText(path, migrated.toString())
}

/** v1.0.x 在课表快照 [snapshot] 之外另存一份原始课表，现在原始课表已并入课表快照。 */
internal fun deleteRawTimetableSnapshot(fileSystem: FileSystem, snapshot: Path) {
    fileSystem.delete(snapshot.sibling(RawTimetableSnapshotFileName), mustExist = false)
}

/** 读出 [path] 里的 JSON 对象；文件不存在或内容无法解析时返回 null，交给 DataStore 照常处理。 */
private fun FileSystem.readJsonObjectOrNull(path: Path): JsonObject? {
    if (!exists(path)) return null
    val text = source(path).buffer().use { it.readUtf8() }
    return try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
}

/** 先写到旁边的临时文件再原子替换，写到一半中断也不会留下半截内容。 */
private fun FileSystem.replaceText(path: Path, text: String) {
    val temporary = path.sibling("${path.name}$MigratingFileSuffix")
    sink(temporary).buffer().use { it.writeUtf8(text) }
    atomicMove(temporary, path)
}

private fun Path.sibling(name: String): Path =
    checkNotNull(parent) { "Stored files live in the datastore directory" } / name
