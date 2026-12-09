package com.illustar0.teishucan.platform

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.CalendarAccessState
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.SystemCalendarGateway
import com.illustar0.teishucan.data.buildCalendarEventSpec
import com.illustar0.teishucan.data.termEventUriPrefix
import com.illustar0.teishucan.data.weekNumberByDate
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.datetime.toNSDate
import platform.EventKit.EKAlarm
import platform.EventKit.EKAuthorizationStatusAuthorized
import platform.EventKit.EKAuthorizationStatusFullAccess
import platform.EventKit.EKAuthorizationStatusNotDetermined
import platform.EventKit.EKCalendar
import platform.EventKit.EKEntityType
import platform.EventKit.EKEvent
import platform.EventKit.EKEventAvailabilityBusy
import platform.EventKit.EKEventStore
import platform.EventKit.EKSource
import platform.EventKit.EKSourceType
import platform.EventKit.EKSpan
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimeZone
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneWithName
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIColor

private val log = Logger.withTag("TeishuCan.Calendar")

/** 本应用新建的日历由它记住：EKCalendar 没有可写的自定义元数据，只能按标识符认领。 */
private const val CustomCalendarIdKey = "teishucan.calendar.customCalendarId"

/** EventKit 一次谓词查询最多覆盖四年，以今天为中心各取近两年，足以覆盖前后几个学期。 */
private val EventSearchHalfSpan = (2 * 365 - 1).days

private const val MillisPerSecond = 1000.0
private const val SecondsPerMinute = 60.0
private const val ColorChannelMax = 255.0
private const val FullAccessApiMajorVersion = 17L

class EventKitException(error: NSError?) : Exception(error?.localizedDescription ?: "Unknown EventKit error")

/**
 * iOS 端的 [SystemCalendarGateway] 实现：通过 EventKit 写入课程日程，在 `EKEvent.URL` 中记录 `teishucan://timetable/term/<id>/…`
 * 以按学期幂等查询与清理。
 *
 * 未指定目标日历时写进本应用自建的日历，导入的课程全部移除后连同该日历一起删掉。
 */
@SingleIn(AppScope::class)
@Inject
class EventKitCalendarGateway(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SystemCalendarGateway {
    private val store = EKEventStore()

    override suspend fun checkAccess(): CalendarAccessState =
        when (EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent)) {
            EKAuthorizationStatusFullAccess, EKAuthorizationStatusAuthorized -> CalendarAccessState.Granted
            EKAuthorizationStatusNotDetermined -> CalendarAccessState.Promptable
            // 拒绝、受家长控制限制，或只授予了“仅添加”：都只能由用户去设置里改成完全访问。
            else -> CalendarAccessState.DeniedInSettings
        }

    override suspend fun requestAccess(): CalendarAccessState {
        if (checkAccess() != CalendarAccessState.Promptable) return checkAccess()
        val isGranted = suspendCancellableCoroutine { continuation ->
            val completion = { granted: Boolean, _: NSError? -> continuation.resume(granted) }
            if (isFullAccessApiAvailable()) {
                store.requestFullAccessToEventsWithCompletion(completion)
            } else {
                store.requestAccessToEntityType(EKEntityType.EKEntityTypeEvent, completion)
            }
        }
        // 授权前创建的 EKEventStore 看不到任何日历，授权后要重置一次才能读到。
        if (isGranted) store.reset()
        return checkAccess()
    }

    override fun openAccessSettings() {
        val settingsUrl = NSURL(string = UIApplicationOpenSettingsURLString)
        UIApplication.sharedApplication.openURL(settingsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    override suspend fun listWritableCalendars(): List<DeviceCalendar> = withContext(ioDispatcher) {
        if (checkAccess() != CalendarAccessState.Granted) return@withContext emptyList()
        val customCalendarId = storedCustomCalendarId()
        store.eventCalendars()
            .filter { it.allowsContentModifications && it.calendarIdentifier != customCalendarId }
            .map { calendar ->
                DeviceCalendar(
                    id = calendar.calendarIdentifier,
                    displayName = calendar.title,
                    accountName = calendar.source?.title.orEmpty(),
                )
            }
            .filter { it.displayName.isNotBlank() }
            .sortedBy(DeviceCalendar::displayName)
    }

    override suspend fun queryTermSyncStatus(termId: String): SyncedCalendarStatus? = withContext(ioDispatcher) {
        if (checkAccess() != CalendarAccessState.Granted) return@withContext null
        val events = findTermEvents(termId)
        val calendar = events.firstOrNull()?.calendar ?: return@withContext null
        SyncedCalendarStatus(
            calendarId = calendar.calendarIdentifier,
            calendarName = calendar.title,
            eventCount = events.size,
        )
    }

    override suspend fun syncTerm(request: CalendarSyncRequest): SyncedCalendarStatus = withContext(ioDispatcher) {
        val calendar = resolveTargetCalendar(request)
        removeEvents(findTermEvents(request.term.id))
        val units = request.term.units.ifEmpty { DefaultScheduleUnits }
        val weekNumbers = request.term.weekNumberByDate()
        val timeZone = NSTimeZone.timeZoneWithName(CampusZone.id)
        for (entry in request.lessons) {
            val spec = buildCalendarEventSpec(
                termId = request.term.id,
                units = units,
                entry = entry,
                formatting = request.formatting,
                weekNumber = weekNumbers[entry.date],
            )
            val event = EKEvent.eventWithEventStore(store).apply {
                this.calendar = calendar
                title = spec.title
                location = spec.location
                notes = spec.description
                startDate = spec.startMillis.toNSDate()
                endDate = spec.endMillis.toNSDate()
                this.timeZone = timeZone
                availability = EKEventAvailabilityBusy
                URL = NSURL(string = spec.customAppUri)
                request.reminderMinutes?.let { minutes ->
                    addAlarm(EKAlarm.alarmWithRelativeOffset(-minutes * SecondsPerMinute))
                }
            }
            throwOnError { error -> store.saveEvent(event, EKSpan.EKSpanThisEvent, commit = false, error = error) }
        }
        throwOnError { error -> store.commit(error) }
        deleteEmptyCustomCalendar()
        log.i { "Synced ${request.lessons.size} lessons of term ${request.term.id} to calendar ${calendar.title}" }
        SyncedCalendarStatus(
            calendarId = calendar.calendarIdentifier,
            calendarName = calendar.title,
            eventCount = request.lessons.size,
        )
    }

    override suspend fun removeTermEvents(termId: String): Int = withContext(ioDispatcher) {
        val events = findTermEvents(termId)
        removeEvents(events)
        deleteEmptyCustomCalendar()
        log.i { "Removed ${events.size} synced lessons for term $termId" }
        events.size
    }

    private fun resolveTargetCalendar(request: CalendarSyncRequest): EKCalendar {
        val target = request.targetCalendarId?.let(store::calendarWithIdentifier)
        if (target != null && target.allowsContentModifications) return target
        return ensureCustomCalendar(request.customCalendarName, request.customCalendarColor)
    }

    private fun ensureCustomCalendar(title: String, color: SeedColor): EKCalendar {
        val calendar = storedCustomCalendarId()?.let(store::calendarWithIdentifier)
            ?: EKCalendar.calendarForEntityType(EKEntityType.EKEntityTypeEvent, store).apply {
                source = preferredCalendarSource()
            }
        calendar.title = title
        calendar.CGColor = color.toUIColor().CGColor
        throwOnError { error -> store.saveCalendar(calendar, commit = true, error = error) }
        NSUserDefaults.standardUserDefaults.setObject(calendar.calendarIdentifier, CustomCalendarIdKey)
        return calendar
    }

    /** 跟随用户默认日历所在的账户（通常是 iCloud），没有时退回本机。 */
    private fun preferredCalendarSource() = store.defaultCalendarForNewEvents?.source
        ?: store.sources.filterIsInstance<EKSource>().firstOrNull { it.sourceType == EKSourceType.EKSourceTypeLocal }
        ?: error("No calendar account can hold a new calendar")

    private fun deleteEmptyCustomCalendar() {
        val calendar = storedCustomCalendarId()?.let(store::calendarWithIdentifier) ?: return
        if (searchEvents(listOf(calendar)).isNotEmpty()) return
        throwOnError { error -> store.removeCalendar(calendar, commit = true, error = error) }
        NSUserDefaults.standardUserDefaults.removeObjectForKey(CustomCalendarIdKey)
    }

    private fun findTermEvents(termId: String): List<EKEvent> {
        val prefix = termEventUriPrefix(termId)
        return searchEvents(calendars = null).filter { it.URL?.absoluteString?.startsWith(prefix) == true }
    }

    private fun searchEvents(calendars: List<EKCalendar>?): List<EKEvent> {
        val now = Clock.System.now()
        val predicate = store.predicateForEventsWithStartDate(
            startDate = (now - EventSearchHalfSpan).toNSDate(),
            endDate = (now + EventSearchHalfSpan).toNSDate(),
            calendars = calendars,
        )
        return store.eventsMatchingPredicate(predicate).filterIsInstance<EKEvent>()
    }

    private fun removeEvents(events: List<EKEvent>) {
        if (events.isEmpty()) return
        for (event in events) {
            throwOnError { error -> store.removeEvent(event, EKSpan.EKSpanThisEvent, commit = false, error = error) }
        }
        throwOnError { error -> store.commit(error) }
    }

    private fun EKEventStore.eventCalendars(): List<EKCalendar> =
        calendarsForEntityType(EKEntityType.EKEntityTypeEvent).filterIsInstance<EKCalendar>()
}

private fun storedCustomCalendarId(): String? =
    NSUserDefaults.standardUserDefaults.stringForKey(CustomCalendarIdKey)

/** iOS 17 起读写日历要申请“完全访问”，旧系统只有笼统的日历权限。 */
private fun isFullAccessApiAvailable(): Boolean = NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(
    cValue<NSOperatingSystemVersion> {
        majorVersion = FullAccessApiMajorVersion
        minorVersion = 0
        patchVersion = 0
    },
)

private fun Long.toNSDate(): NSDate = NSDate.dateWithTimeIntervalSince1970(this / MillisPerSecond)

private fun SeedColor.toUIColor(): UIColor = UIColor(
    red = ((argb shr 16) and 0xFF) / ColorChannelMax,
    green = ((argb shr 8) and 0xFF) / ColorChannelMax,
    blue = (argb and 0xFF) / ColorChannelMax,
    alpha = 1.0,
)

/** 调用以 `NSError**` 报告失败的 Objective-C 方法，返回 false 时把错误抛出。 */
private inline fun throwOnError(call: (error: CPointer<ObjCObjectVar<NSError?>>) -> Boolean) {
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        if (!call(error.ptr)) throw EventKitException(error.value)
    }
}
