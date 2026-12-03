package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.RefreshTracker
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.CampusFeature
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.ScheduleDayPart
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.ScheduledSlot
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.TimetableWeek
import com.illustar0.teishucan.domain.isAsciiDigit
import com.illustar0.teishucan.domain.selectExportedSlots
import com.illustar0.teishucan.domain.withFront
import com.illustar0.zzu.eas.CalendarExportOptions
import com.illustar0.zzu.eas.CourseUnit
import com.illustar0.zzu.eas.DayPart
import com.illustar0.zzu.eas.Semester
import com.illustar0.zzu.eas.SemesterId
import com.illustar0.zzu.eas.SessionTeacher
import com.illustar0.zzu.eas.SessionView
import com.illustar0.zzu.eas.TeachingClass
import com.illustar0.zzu.eas.Timetable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.IOException
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.updateAndFetch
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

internal const val TimetableSnapshotFileName = "timetable_snapshot.json"
internal const val LegacyTimetableRawSnapshotFileName = "timetable_raw_snapshot.json"

private val log = Logger.withTag("TeishuCan.Timetable")

@Serializable
internal data class TimetableCacheSnapshot(
    val semesters: List<Semester> = emptyList(),
    val timetables: Map<String, Timetable> = emptyMap(),
) {
    fun toTerms(): List<TimetableTerm> = semesters.map { semester ->
        val loaded = timetables[semester.id.value.toString()]
        if (loaded != null) loaded.semester.toTerm(loaded) else semester.toTerm()
    }
}

@OptIn(ExperimentalAtomicApi::class)
@SingleIn(AppScope::class)
@Inject
class TimetableRepository(
    private val session: ZzuSession,
    stores: JsonDataStoreFactory,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val cache = stores.createSnapshotStore(
        name = TimetableSnapshotFileName,
        initial = TimetableCacheSnapshot(),
        serializer = TimetableCacheSnapshot.serializer(),
        session = session.state,
    )
    private val refreshTracker = RefreshTracker()

    /** 用户的置顶选择和电表一样只保存在本机，与登录无关，退出登录后也保留。 */
    private val choiceStore = stores.create(
        name = "timetable_conflict_choices.json",
        defaultValue = emptyList(),
        serializer = serializer<List<ConflictChoice>>(),
    )

    val terms: StateFlow<List<TimetableTerm>> = cache.value
        .map(TimetableCacheSnapshot::toTerms)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val isRefreshing: StateFlow<Boolean> = refreshTracker.isRefreshing

    /** 冲突课程的置顶选择，按选择的先后排列。尚未读出时为空，课表暂按默认叠放。 */
    val conflictChoices: StateFlow<List<ConflictChoice>> =
        choiceStore.data.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * 会话恢复、置顶选择也读出之后的 [terms] 与 [conflictChoices]，在那之前不发出。
     * 应用不在前台时也要据此行动的功能用它，不会把还没读出的课表当成没有课。
     */
    val restoredSchedule: Flow<Pair<List<TimetableTerm>, List<ConflictChoice>>> =
        combine(cache.restoredValue.map(TimetableCacheSnapshot::toTerms), choiceStore.data, ::Pair)

    /** 把 [front] 置顶在 [conflict] 这组冲突课程里。写入失败时记录日志并抛出 IOException，原有的选择保持不变。 */
    suspend fun putInFront(conflict: List<TimetableEntry>, front: TimetableEntry) {
        try {
            choiceStore.update { choices -> choices.withFront(conflict, front) }
        } catch (cause: IOException) {
            log.e(cause) { "Could not save conflict choice: $cause" }
            throw cause
        }
    }

    suspend fun isStaleAt(now: Instant, maxAge: Duration): Boolean = cache.isStaleAt(now, maxAge)

    suspend fun clearCache() {
        cache.clear()
    }

    private class SharedRefresh(val owner: ZzuClients, val result: Deferred<Unit>)

    private val latestRefresh = AtomicReference<SharedRefresh?>(null)

    init {
        scope.launch {
            session.state
                .map { it.clients }
                .distinctUntilChanged()
                .collect { activeClients ->
                    val current = latestRefresh.load()
                    if (current != null && current.owner !== activeClients) {
                        if (latestRefresh.compareAndSet(current, null)) {
                            current.result.cancel()
                        }
                    }
                }
        }
    }

    /**
     * 更新学期列表与当前学期的课程。几个页面会同时刷新，后到的调用方并入同一次登录进行中的那一次。
     * 旧登录的刷新不能合并：它的结果写不进缓存，新登录也就等不到数据。
     */
    suspend fun refresh() = refreshTracker.track {
        session.request(CampusFeature.Timetable) {
            val clients = this
            val candidate = SharedRefresh(
                owner = clients,
                result = scope.async(start = CoroutineStart.LAZY) { fetchCurrentTerm(clients) },
            )
            val running = latestRefresh.updateAndFetch { latest ->
                if (latest != null && latest.owner === clients && !latest.result.isCompleted) latest else candidate
            }
            if (running === candidate) {
                candidate.result.invokeOnCompletion { latestRefresh.compareAndSet(candidate, null) }
            } else {
                candidate.result.cancel()
            }
            checkNotNull(running).result.await()
        }
    }

    private suspend fun fetchCurrentTerm(clients: ZzuClients) {
        val refreshVersion = cache.nextRefreshVersion()
        val eas = clients.eas()
        val current = eas.currentSemester()
        val (listedSemesters, timetable) = coroutineScope {
            val listedSemesters = async { eas.semesters() }
            val timetable = async { eas.timetable(current.id) }
            listedSemesters.await() to timetable.await()
        }
        val semesters = (listedSemesters + current).distinctBy { it.id }.sortedBy { it.startDate }
        val currentId = current.id.value.toString()
        val validIds = semesters.mapTo(HashSet()) { it.id.value.toString() }
        cache.update(clients, refreshVersion) { snapshot ->
            TimetableCacheSnapshot(
                semesters = semesters,
                timetables = (snapshot.timetables + (currentId to timetable)).filterKeys(validIds::contains),
            )
        }
    }

    suspend fun loadTerm(termId: String) = session.request(CampusFeature.Timetable) {
        val timetable = eas().timetable(SemesterId(termId.toLong()))
        cache.amend(this) { snapshot ->
            snapshot.copy(timetables = snapshot.timetables + (termId to timetable))
        }
    }

    /**
     * 将 [termId] 对应的课表导出为 RFC 5545 `.ics` 文本。
     *
     * 优先使用本机离线快照中的原始课表在 IO 调度器上本地生成；尚未缓存该学期时补拉一次并写入缓存。
     */
    suspend fun exportICalendar(
        termId: String,
        onlyPinned: Boolean,
        reminderMinutes: Int?,
        calendarName: String?,
    ): String {
        val raw = cache.value.value.timetables[termId] ?: fetchAndCacheRawTimetable(termId)
        val choices = conflictChoices.value
        return withContext(ioDispatcher) {
            val prepared = prepareICalendarExport(
                timetable = raw,
                conflictChoices = choices,
                onlyPinned = onlyPinned,
                reminderMinutes = reminderMinutes,
                calendarName = calendarName,
            )
            prepared.timetable.toICalendar(prepared.options)
        }
    }

    private suspend fun fetchAndCacheRawTimetable(termId: String): Timetable =
        session.request(CampusFeature.Timetable) {
            eas().timetable(SemesterId(termId.toLong())).also { timetable ->
                cache.amend(this) { snapshot ->
                    snapshot.copy(timetables = snapshot.timetables + (termId to timetable))
                }
            }
        }
}

internal data class PreparedICalendarExport(
    val timetable: Timetable,
    val options: CalendarExportOptions,
)

internal fun prepareICalendarExport(
    timetable: Timetable,
    conflictChoices: List<ConflictChoice>,
    onlyPinned: Boolean,
    reminderMinutes: Int?,
    calendarName: String?,
): PreparedICalendarExport {
    val classIds = timetable.classes.mapTo(HashSet(), TeachingClass::id)
    val selectedSessions = selectExportedSlots(
        slots = timetable.sessions
            .filter { it.classId in classIds }
            .map { session ->
                ScheduledSlot(
                    value = session,
                    date = session.date,
                    classId = session.classId,
                    startPeriod = session.startUnit,
                    lastPeriod = session.endUnit,
                )
            },
        conflictChoices = conflictChoices,
        onlyPinned = onlyPinned,
    )
    return PreparedICalendarExport(
        timetable = Timetable(
            semester = timetable.semester,
            units = timetable.units,
            classes = timetable.classes,
            sessions = selectedSessions,
        ),
        options = CalendarExportOptions(
            alarmMinutesBefore = reminderMinutes?.let(::listOf).orEmpty(),
            calendarName = calendarName?.trim()?.takeIf(String::isNotEmpty),
        ),
    )
}

internal fun Semester.toTerm(timetable: Timetable? = null): TimetableTerm {
    val numbers = timetable?.weekIndices() ?: weekIndices
    return TimetableTerm(
        id = id.value.toString(),
        schoolYear = schoolYear,
        // 学期代码形如 2026-2027-1，末段是学期序号。
        number = code.substringAfterLast('-'),
        startDate = startDate,
        endDate = endDate,
        weeks = numbers.map { number ->
            val weekStart = weekStart(number, timetable)
            TimetableWeek(
                number = number,
                dates = List(DayOfWeek.entries.size) { weekStart.plus(it, DateTimeUnit.DAY) },
                entries = timetable?.week(number)?.sessions().orEmpty().map { it.toEntry() },
            )
        },
        units = timetable?.units.orEmpty().map(CourseUnit::toDomain),
        isLoaded = timetable != null,
    )
}

internal fun CourseUnit.toDomain(): ScheduleUnit = ScheduleUnit(
    index = index,
    label = extractUnitShortLabel(nameZh = nameZh, index = index),
    dayPart = when (dayPart) {
        DayPart.MORNING -> ScheduleDayPart.Morning
        DayPart.NOON -> ScheduleDayPart.Noon
        DayPart.AFTERNOON -> ScheduleDayPart.Afternoon
        DayPart.EVENING -> ScheduleDayPart.Evening
        else -> ScheduleDayPart.Evening
    },
    startTime = startTime,
    endTime = endTime,
)

private const val ChineseDigits = "一二三四五六七八九"
private const val TenMultiplier = 10

/** 将教务节次名（如 `"1"`、`"第五节"`、`"第+1节"`）提炼为纯符号短名，兼容中日双语拼接与窄纵轴排版。 */
internal fun extractUnitShortLabel(nameZh: String, index: Int): String {
    val core = nameZh.trim()
        .removePrefix("第")
        .removeSuffix("节")
        .trim()
    if (core.isEmpty()) return index.toString()
    if (core.all(Char::isAsciiDigit)) return core
    if (core.startsWith('+') && core.length > 1 && core.substring(1).all(Char::isAsciiDigit)) return core
    return parseChinesePositiveInt(core)?.toString() ?: index.toString()
}

private fun parseChinesePositiveInt(text: String): Int? {
    val tenIndex = text.indexOf('十')
    if (tenIndex < 0) return chineseDigitValue(text)
    if (text.lastIndexOf('十') != tenIndex) return null
    val tens = if (tenIndex == 0) 1 else chineseDigitValue(text.substring(0, tenIndex)) ?: return null
    val ones = if (tenIndex == text.lastIndex) 0 else chineseDigitValue(text.substring(tenIndex + 1)) ?: return null
    return tens * TenMultiplier + ones
}

private fun chineseDigitValue(text: String): Int? {
    val single = text.singleOrNull() ?: return null
    val offset = ChineseDigits.indexOf(single)
    return if (offset >= 0) offset + 1 else null
}

/**
 * 第 [number] 周的第一天。校历里的周次由 SDK 换算；校历之外的周次只因 [timetable] 在那周排了课才出现，
 * 就从那周课程的实际日期推出，而不是按周序号外推。
 */
private fun Semester.weekStart(number: Int, timetable: Timetable?): LocalDate {
    weekDateRange(number)?.let { return it.start }
    val scheduledDate = checkNotNull(timetable).sessions.first { it.weekIndex == number }.date
    val firstDay = if (startsWeekOnSunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val daysIntoWeek = (scheduledDate.dayOfWeek.isoDayNumber - firstDay.isoDayNumber).mod(DayOfWeek.entries.size)
    return scheduledDate.minus(daysIntoWeek, DateTimeUnit.DAY)
}

internal fun SessionView.toEntry() = TimetableEntry(
    classId = teachingClass.id,
    day = session.weekday,
    date = session.date,
    startPeriod = session.startUnit,
    startTime = session.startTime.toCampusTime(),
    endTime = session.endTime.toCampusTime(),
    title = displayTitle,
    teacher = session.teachers
        .map(SessionTeacher::nameZh)
        .filter(String::isNotBlank)
        .joinToString("、"),
    location = session.room?.nameZh ?: session.customPlace,
    periodSpan = session.endUnit - session.startUnit + 1,
)

private fun Instant.toCampusTime(): LocalTime = toLocalDateTime(CampusZone).time
