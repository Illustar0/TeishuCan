package com.illustar0.teishucan.data

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableExportSettings
import com.illustar0.teishucan.domain.labelOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.toInstant

private val log = Logger.withTag("TeishuCan.Calendar")

private const val ExportSettingsFileName = "timetable_export_settings.json"
private const val CustomCalendarAccountName = "TeishuCan"
private const val CustomCalendarInternalName = "teishucan_timetable"
private const val MaxLessonsPerBatch = 200
private const val EnabledFlag = 1
private const val DisabledFlag = 0

val CalendarPermissions = arrayOf(
    Manifest.permission.READ_CALENDAR,
    Manifest.permission.WRITE_CALENDAR,
)

fun hasCalendarPermissions(context: Context): Boolean = CalendarPermissions.all { permission ->
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

class CalendarSyncException(cause: Throwable) : Exception(cause)

@Singleton
class TimetableCalendarRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    stores: JsonDataStoreFactory,
    @ApplicationScope scope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val settingsStore = stores.create(
        name = ExportSettingsFileName,
        defaultValue = TimetableExportSettings(),
        serializer = TimetableExportSettings.serializer(),
    )
    private val syncMutex = Mutex()

    val settings: StateFlow<TimetableExportSettings> = settingsStore.data.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = TimetableExportSettings(),
    )

    suspend fun updateSettings(transform: (TimetableExportSettings) -> TimetableExportSettings) {
        try {
            settingsStore.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not save timetable export settings: $cause" }
        }
    }

    suspend fun listWritableCalendars(): List<DeviceCalendar> = withContext(ioDispatcher) {
        if (!hasCalendarPermissions(context)) return@withContext emptyList()
        try {
            queryWritableDeviceCalendars(context.contentResolver)
        } catch (cause: Exception) {
            log.w(cause) { "Could not query writable calendars: $cause" }
            emptyList()
        }
    }

    suspend fun queryTermSyncStatus(termId: String): SyncedCalendarStatus? = withContext(ioDispatcher) {
        if (!hasCalendarPermissions(context)) return@withContext null
        try {
            readTermSyncStatus(context.contentResolver, context.packageName, termId)
        } catch (cause: Exception) {
            log.w(cause) { "Could not query synced status for term $termId: $cause" }
            null
        }
    }

    /**
     * 将 [request] 中的学期课程幂等写入目标系统日历：先清除本学期旧日程，再分批写入最新课程与提醒。
     */
    suspend fun syncTerm(request: CalendarSyncRequest): SyncedCalendarStatus = syncMutex.withLock {
        withContext(ioDispatcher) {
            try {
                val resolver = context.contentResolver
                val packageName = context.packageName
                val (calendarId, calendarName) = resolveTargetCalendar(
                    resolver = resolver,
                    targetCalendarId = request.targetCalendarId,
                    customName = request.customCalendarName,
                    customColor = request.customCalendarColor,
                )
                val resolvedIdText = calendarId.toString()
                if (request.targetCalendarId != null && request.targetCalendarId != resolvedIdText) {
                    updateSettings { it.copy(targetCalendarId = null) }
                }
                deleteTermEvents(resolver, packageName, request.term.id)
                val units = request.term.units.ifEmpty { DefaultScheduleUnits }
                insertTermLessons(
                    resolver = resolver,
                    packageName = packageName,
                    calendarId = calendarId,
                    termId = request.term.id,
                    units = units,
                    lessons = request.lessons,
                    reminderMinutes = request.reminderMinutes,
                    formatPeriod = request.formatPeriod,
                )
                deleteEmptyCustomLocalCalendar(resolver)
                log.i { "Synced ${request.lessons.size} lessons of term ${request.term.id} to calendar $calendarId" }
                SyncedCalendarStatus(
                    calendarId = resolvedIdText,
                    calendarName = calendarName,
                    eventCount = request.lessons.size,
                )
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.e(cause) { "Failed to sync timetable to calendar: $cause" }
                throw CalendarSyncException(cause)
            }
        }
    }

    /** 仅删除本应用为 [termId] 学期写入的课程日程，不触碰其他学期或用户的个人日程。 */
    suspend fun removeTermEvents(termId: String): Int = syncMutex.withLock {
        withContext(ioDispatcher) {
            try {
                val resolver = context.contentResolver
                val deleted = deleteTermEvents(resolver, context.packageName, termId)
                deleteEmptyCustomLocalCalendar(resolver)
                log.i { "Removed $deleted synced lessons for term $termId" }
                deleted
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.e(cause) { "Failed to remove synced timetable events: $cause" }
                throw CalendarSyncException(cause)
            }
        }
    }
}

private fun queryWritableDeviceCalendars(resolver: ContentResolver): List<DeviceCalendar> {
    val projection = arrayOf(
        Calendars._ID,
        Calendars.CALENDAR_DISPLAY_NAME,
        Calendars.ACCOUNT_NAME,
        Calendars.ACCOUNT_TYPE,
        Calendars.NAME,
    )
    val selection = "${Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${Calendars.DELETED} = 0"
    val args = arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
    val calendars = mutableListOf<DeviceCalendar>()
    resolver.query(Calendars.CONTENT_URI, projection, selection, args, null)?.use { cursor ->
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            val displayName = cursor.getString(1).orEmpty().trim()
            val accountName = cursor.getString(2).orEmpty().trim()
            val accountType = cursor.getString(3).orEmpty()
            val internalName = cursor.getString(4).orEmpty()
            val isOwnCustomCalendar = accountType == CalendarContract.ACCOUNT_TYPE_LOCAL &&
                accountName == CustomCalendarAccountName &&
                internalName == CustomCalendarInternalName
            if (!isOwnCustomCalendar && displayName.isNotEmpty()) {
                calendars += DeviceCalendar(id = id.toString(), displayName = displayName, accountName = accountName)
            }
        }
    }
    return calendars.sortedBy(DeviceCalendar::displayName)
}

private fun readTermSyncStatus(
    resolver: ContentResolver,
    packageName: String,
    termId: String,
): SyncedCalendarStatus? {
    val projection = arrayOf(Events.CALENDAR_ID, Events.CALENDAR_DISPLAY_NAME)
    val selection = "${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.CUSTOM_APP_URI} LIKE ? AND ${Events.DELETED} = 0"
    val args = arrayOf(packageName, "${termEventUriPrefix(termId)}%")
    var count = 0
    var calendarId = -1L
    var calendarName = ""
    resolver.query(Events.CONTENT_URI, projection, selection, args, null)?.use { cursor ->
        while (cursor.moveToNext()) {
            count++
            if (calendarId < 0L) {
                calendarId = cursor.getLong(0)
                calendarName = cursor.getString(1).orEmpty().trim()
            }
        }
    }
    if (count == 0 || calendarId < 0L) return null
    val resolvedName = calendarName.ifEmpty { queryCalendarDisplayName(resolver, calendarId) }
    return SyncedCalendarStatus(calendarId = calendarId.toString(), calendarName = resolvedName, eventCount = count)
}

private fun queryCalendarDisplayName(resolver: ContentResolver, calendarId: Long): String {
    val uri = ContentUris.withAppendedId(Calendars.CONTENT_URI, calendarId)
    resolver.query(uri, arrayOf(Calendars.CALENDAR_DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getString(0).orEmpty().trim()
    }
    return ""
}

private fun resolveTargetCalendar(
    resolver: ContentResolver,
    targetCalendarId: String?,
    customName: String,
    customColor: SeedColor,
): Pair<Long, String> {
    if (targetCalendarId != null) {
        val existing = queryWritableDeviceCalendars(resolver).find { it.id == targetCalendarId }
        val parsedId = existing?.id?.toLongOrNull()
        if (existing != null && parsedId != null) return parsedId to existing.displayName
    }
    val customId = ensureCustomLocalCalendar(resolver, customName, customColor.argb)
    return customId to customName
}

private fun ensureCustomLocalCalendar(
    resolver: ContentResolver,
    displayName: String,
    colorArgb: Int,
): Long {
    val syncUri = syncAdapterCalendarsUri()
    val existingId = findCustomLocalCalendarId(resolver)
    if (existingId != null) {
        val values = ContentValues().apply {
            put(Calendars.CALENDAR_DISPLAY_NAME, displayName)
            put(Calendars.CALENDAR_COLOR, colorArgb)
            put(Calendars.VISIBLE, EnabledFlag)
            put(Calendars.SYNC_EVENTS, EnabledFlag)
        }
        resolver.update(ContentUris.withAppendedId(syncUri, existingId), values, null, null)
        return existingId
    }

    val insertValues = ContentValues().apply {
        put(Calendars.ACCOUNT_NAME, CustomCalendarAccountName)
        put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        put(Calendars.NAME, CustomCalendarInternalName)
        put(Calendars.CALENDAR_DISPLAY_NAME, displayName)
        put(Calendars.CALENDAR_COLOR, colorArgb)
        put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
        put(Calendars.OWNER_ACCOUNT, CustomCalendarAccountName)
        put(Calendars.VISIBLE, EnabledFlag)
        put(Calendars.SYNC_EVENTS, EnabledFlag)
        put(Calendars.CALENDAR_TIME_ZONE, CampusZone.id)
    }
    val insertedUri = checkNotNull(resolver.insert(syncUri, insertValues)) {
        "CalendarProvider returned null URI when creating local calendar"
    }
    return ContentUris.parseId(insertedUri)
}

private fun findCustomLocalCalendarId(resolver: ContentResolver): Long? {
    val selection = "${Calendars.ACCOUNT_TYPE} = ? AND ${Calendars.ACCOUNT_NAME} = ? " +
        "AND ${Calendars.NAME} = ? AND ${Calendars.DELETED} = 0"
    val args = arrayOf(CalendarContract.ACCOUNT_TYPE_LOCAL, CustomCalendarAccountName, CustomCalendarInternalName)
    resolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID), selection, args, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getLong(0)
    }
    return null
}

private fun deleteEmptyCustomLocalCalendar(resolver: ContentResolver) {
    val calendarId = findCustomLocalCalendarId(resolver) ?: return
    val hasRemainingEvents = resolver.query(
        Events.CONTENT_URI,
        arrayOf(Events._ID),
        "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0",
        arrayOf(calendarId.toString()),
        null,
    )?.use { it.moveToFirst() } ?: false
    if (!hasRemainingEvents) {
        resolver.delete(ContentUris.withAppendedId(syncAdapterCalendarsUri(), calendarId), null, null)
    }
}

private fun syncAdapterCalendarsUri(): Uri =
    Calendars.CONTENT_URI.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, CustomCalendarAccountName)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

private fun deleteTermEvents(resolver: ContentResolver, packageName: String, termId: String): Int {
    val selection = "${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.CUSTOM_APP_URI} LIKE ?"
    val args = arrayOf(packageName, "${termEventUriPrefix(termId)}%")
    return resolver.delete(Events.CONTENT_URI, selection, args)
}

@Suppress("LongParameterList") // 内部批量构建操作流，所有参数均为单次写入必需的上下文。
private fun insertTermLessons(
    resolver: ContentResolver,
    packageName: String,
    calendarId: Long,
    termId: String,
    units: List<ScheduleUnit>,
    lessons: List<TimetableEntry>,
    reminderMinutes: Int?,
    formatPeriod: (startLabel: String, lastLabel: String) -> String,
) {
    for (chunk in lessons.chunked(MaxLessonsPerBatch)) {
        val operations = ArrayList<ContentProviderOperation>(chunk.size * 2)
        for (entry in chunk) {
            val spec = buildCalendarEventSpec(termId, units, entry, formatPeriod)
            val eventOpIndex = operations.size
            operations += ContentProviderOperation.newInsert(Events.CONTENT_URI)
                .withValue(Events.CALENDAR_ID, calendarId)
                .withValue(Events.TITLE, spec.title)
                .withValue(Events.EVENT_LOCATION, spec.location)
                .withValue(Events.DESCRIPTION, spec.description)
                .withValue(Events.DTSTART, spec.startMillis)
                .withValue(Events.DTEND, spec.endMillis)
                .withValue(Events.EVENT_TIMEZONE, spec.timeZoneId)
                .withValue(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
                .withValue(Events.HAS_ALARM, if (reminderMinutes != null) EnabledFlag else DisabledFlag)
                .withValue(Events.CUSTOM_APP_PACKAGE, packageName)
                .withValue(Events.CUSTOM_APP_URI, spec.customAppUri)
                .build()
            if (reminderMinutes != null) {
                operations += ContentProviderOperation.newInsert(Reminders.CONTENT_URI)
                    .withValueBackReference(Reminders.EVENT_ID, eventOpIndex)
                    .withValue(Reminders.MINUTES, reminderMinutes)
                    .withValue(Reminders.METHOD, Reminders.METHOD_ALERT)
                    .build()
            }
        }
        resolver.applyBatch(CalendarContract.AUTHORITY, operations)
    }
}

internal data class CalendarEventSpec(
    val title: String,
    val location: String?,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val timeZoneId: String,
    val customAppUri: String,
)

/** 以斜杠结尾固定学期边界，避免学期 `"19"` 的前缀误匹配 `"194"`。 */
internal fun termEventUriPrefix(termId: String): String = "teishucan://timetable/term/$termId/"

internal fun buildTermEventUri(termId: String, entry: TimetableEntry): String =
    "${termEventUriPrefix(termId)}class/${entry.classId}/start/${entry.startsAt}"

internal fun buildCalendarEventSpec(
    termId: String,
    units: List<ScheduleUnit>,
    entry: TimetableEntry,
    formatPeriod: (startLabel: String, lastLabel: String) -> String,
): CalendarEventSpec {
    val startLabel = units.labelOf(entry.startPeriod)
    val lastLabel = units.labelOf(entry.lastPeriod)
    val periodLine = formatPeriod(startLabel, lastLabel)
    val description = if (entry.teacher.isNotBlank()) {
        "$periodLine\n${entry.teacher}"
    } else {
        periodLine
    }
    return CalendarEventSpec(
        title = entry.title,
        location = entry.location?.trim()?.takeIf(String::isNotEmpty),
        description = description,
        startMillis = entry.startsAt.toInstant(CampusZone).toEpochMilliseconds(),
        endMillis = entry.endsAt.toInstant(CampusZone).toEpochMilliseconds(),
        timeZoneId = CampusZone.id,
        customAppUri = buildTermEventUri(termId, entry),
    )
}
