package com.illustar0.teishucan.platform

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.CalendarAccessState
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.SystemCalendarGateway
import com.illustar0.teishucan.data.buildCalendarEventSpec
import com.illustar0.teishucan.data.termEventUriPrefix
import com.illustar0.teishucan.data.weekNumberByDate
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.CalendarEventFormatting
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableEntry
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private val log = Logger.withTag("TeishuCan.Calendar")

private const val CustomCalendarAccountName = "TeishuCan"
private const val CustomCalendarInternalName = "teishucan_timetable"
private const val MaxLessonsPerBatch = 200
private const val EnabledFlag = 1
private const val DisabledFlag = 0

private val CalendarPermissions = arrayOf(
    Manifest.permission.READ_CALENDAR,
    Manifest.permission.WRITE_CALENDAR,
)

@SingleIn(AppScope::class)
@Inject
class AndroidSystemCalendarGateway(
    private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SystemCalendarGateway {
    /** `shouldShowRequestPermissionRationale` 在从未请求过与被永久拒绝时均返回 `false`，记录本进程内是否已请求过以区分二者。 */
    @Volatile
    private var hasPromptedOnce = false

    override suspend fun checkAccess(): CalendarAccessState {
        if (hasCalendarPermissions()) return CalendarAccessState.Granted
        val activity = AndroidActivityHolder.activity
        val shouldShowRationale = activity != null && CalendarPermissions.any { permission ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }
        return if (shouldShowRationale || !hasPromptedOnce) {
            CalendarAccessState.Promptable
        } else {
            CalendarAccessState.DeniedInSettings
        }
    }

    override suspend fun requestAccess(): CalendarAccessState {
        if (hasCalendarPermissions()) return CalendarAccessState.Granted
        hasPromptedOnce = true
        val results = AndroidActivityHolder.request(RequestMultiplePermissions(), CalendarPermissions)
        val granted = (results != null && CalendarPermissions.all { results[it] == true }) || hasCalendarPermissions()
        if (granted) return CalendarAccessState.Granted
        val activity = AndroidActivityHolder.activity
        val canPromptAgain = activity != null && CalendarPermissions.any { permission ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }
        return if (canPromptAgain) CalendarAccessState.Promptable else CalendarAccessState.DeniedInSettings
    }

    override fun openAccessSettings() {
        val launchContext = AndroidActivityHolder.activity ?: context
        val detailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            if (launchContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            launchContext.startActivity(detailsIntent)
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                if (launchContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(fallback)
        }
    }

    override suspend fun listWritableCalendars(): List<DeviceCalendar> = withContext(ioDispatcher) {
        if (!hasCalendarPermissions()) return@withContext emptyList()
        try {
            queryWritableDeviceCalendars(context.contentResolver)
        } catch (cause: Exception) {
            log.w(cause) { "Could not query writable calendars: $cause" }
            emptyList()
        }
    }

    override suspend fun queryTermSyncStatus(termId: String): SyncedCalendarStatus? = withContext(ioDispatcher) {
        if (!hasCalendarPermissions()) return@withContext null
        try {
            readTermSyncStatus(context.contentResolver, context.packageName, termId)
        } catch (cause: Exception) {
            log.w(cause) { "Could not query synced status for term $termId: $cause" }
            null
        }
    }

    override suspend fun syncTerm(request: CalendarSyncRequest): SyncedCalendarStatus = withContext(ioDispatcher) {
        val resolver = context.contentResolver
        val packageName = context.packageName
        val (calendarId, calendarName) = resolveTargetCalendar(
            resolver = resolver,
            targetCalendarId = request.targetCalendarId,
            customName = request.customCalendarName,
            customColor = request.customCalendarColor,
        )
        deleteTermEvents(resolver, packageName, request.term.id)
        val units = request.term.units.ifEmpty { DefaultScheduleUnits }
        insertTermLessons(
            resolver = resolver,
            packageName = packageName,
            calendarId = calendarId,
            termId = request.term.id,
            units = units,
            weekNumbers = request.term.weekNumberByDate(),
            lessons = request.lessons,
            reminderMinutes = request.reminderMinutes,
            formatting = request.formatting,
        )
        deleteEmptyCustomLocalCalendar(resolver)
        log.i { "Synced ${request.lessons.size} lessons of term ${request.term.id} to calendar $calendarId" }
        SyncedCalendarStatus(
            calendarId = calendarId.toString(),
            calendarName = calendarName,
            eventCount = request.lessons.size,
        )
    }

    override suspend fun removeTermEvents(termId: String): Int = withContext(ioDispatcher) {
        val resolver = context.contentResolver
        val deleted = deleteTermEvents(resolver, context.packageName, termId)
        deleteEmptyCustomLocalCalendar(resolver)
        log.i { "Removed $deleted synced lessons for term $termId" }
        deleted
    }

    private fun hasCalendarPermissions(): Boolean = CalendarPermissions.all { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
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

@Suppress("LongParameterList") // 组装 CalendarContract 批量写入操作的私有辅助函数，参数均为单次同步所需字段。
private suspend fun insertTermLessons(
    resolver: ContentResolver,
    packageName: String,
    calendarId: Long,
    termId: String,
    units: List<ScheduleUnit>,
    weekNumbers: Map<kotlinx.datetime.LocalDate, Int>,
    lessons: List<TimetableEntry>,
    reminderMinutes: Int?,
    formatting: CalendarEventFormatting,
) {
    for (chunk in lessons.chunked(MaxLessonsPerBatch)) {
        val operations = ArrayList<ContentProviderOperation>(chunk.size * 2)
        for (entry in chunk) {
            val spec = buildCalendarEventSpec(
                termId = termId,
                units = units,
                entry = entry,
                formatting = formatting,
                weekNumber = weekNumbers[entry.date],
            )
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
