package com.illustar0.teishucan.ui.classrooms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.concurrency.PlatformLock
import com.illustar0.teishucan.concurrency.withLock
import com.illustar0.teishucan.data.AppPreferencesRepository
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.ClassroomRepository
import com.illustar0.teishucan.data.ClassroomRequestKey
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.data.campusMinuteTicks
import com.illustar0.teishucan.data.classroomRequestKey
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.ClassroomAvailabilityContext
import com.illustar0.teishucan.domain.ClassroomBuildingGroup
import com.illustar0.teishucan.domain.ClassroomBuildingLayout
import com.illustar0.teishucan.domain.ClassroomBuildingProjection
import com.illustar0.teishucan.domain.ClassroomBuildingQueryScope
import com.illustar0.teishucan.domain.ClassroomCatalogData
import com.illustar0.teishucan.domain.ClassroomDaySnapshot
import com.illustar0.teishucan.domain.ClassroomFilter
import com.illustar0.teishucan.domain.ClassroomItem
import com.illustar0.teishucan.domain.ClassroomLoadProgress
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.classroomBuildingLayout
import com.illustar0.teishucan.domain.effectiveUnits
import com.illustar0.teishucan.domain.filterClassrooms
import com.illustar0.teishucan.domain.forServerQuery
import com.illustar0.teishucan.domain.groupClassroomsByBuilding
import com.illustar0.teishucan.domain.isAllCampusBuildingsHidden
import com.illustar0.teishucan.domain.resolveBuildingQueryScope
import com.illustar0.teishucan.domain.searchClassroomsByBuilding
import com.illustar0.teishucan.ui.component.FailureToasts
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

private val StateStopTimeout = 5.seconds

/** 除当前选中日期外，同时提前计算页面状态的前后相邻天数，使左右滑动切换日期时已缓存的相邻页可直接显示。 */
internal const val AdjacentProjectedDaysRadius = 2

/** 最多同时进行的教室数据网络请求数：在相邻日期间往返切换时不中断已有请求，同时避免连续翻页占满教务接口并发配额。 */
internal const val MaxConcurrentClassroomLoads = 3

/** 加载状态表保留的总条目上限；超出时按插入顺序清理非当前且已结束的旧记录，避免长期浏览持续累积。 */
private const val MaxRetainedLoadEntries = 8

data class ClassroomDayPageState(
    val date: LocalDate,
    val effectiveFilter: ClassroomFilter = ClassroomFilter(),
    val filteredRooms: List<ClassroomItem> = emptyList(),
    val groups: List<ClassroomBuildingGroup> = emptyList(),
    val status: ClassroomBrowserStatus = ClassroomBrowserStatus.Loading,
    val isAllBuildingsHidden: Boolean = false,
    val isRefreshing: Boolean = false,
    val loadProgress: ClassroomLoadProgress? = null,
    val lastUpdatedAt: Instant? = null,
)

data class AvailableClassroomsState(
    val selectedDate: LocalDate,
    val today: LocalDate,
    val currentTime: LocalTime,
    val catalog: ClassroomCatalogData? = null,
    val rawFilter: ClassroomFilter = ClassroomFilter(),
    val buildingLayout: ClassroomBuildingLayout = ClassroomBuildingLayout(),
    val dayPages: Map<LocalDate, ClassroomDayPageState> = emptyMap(),
    val searchResultGroups: List<ClassroomBuildingGroup> = emptyList(),
) {
    val selectedDay: ClassroomDayPageState
        get() = pageFor(selectedDate)

    val filter: ClassroomFilter
        get() = selectedDay.effectiveFilter

    val filteredRooms: List<ClassroomItem>
        get() = selectedDay.filteredRooms

    val groups: List<ClassroomBuildingGroup>
        get() = selectedDay.groups

    val status: ClassroomBrowserStatus
        get() = selectedDay.status

    val isAllBuildingsHidden: Boolean
        get() = selectedDay.isAllBuildingsHidden

    val isRefreshing: Boolean
        get() = selectedDay.isRefreshing

    val loadProgress: ClassroomLoadProgress?
        get() = selectedDay.loadProgress

    val lastUpdatedAt: Instant?
        get() = selectedDay.lastUpdatedAt

    /** 返回 [date] 对应的页面状态；若 [dayPages] 中尚未生成，则返回套用当日有效筛选条件后的默认加载状态。 */
    fun pageFor(date: LocalDate): ClassroomDayPageState = dayPages[date] ?: ClassroomDayPageState(
        date = date,
        effectiveFilter = rawFilter.effectiveFor(isToday = date == today),
        isAllBuildingsHidden = isAllCampusBuildingsHidden(
            catalog = catalog,
            campusId = rawFilter.campusId,
            layout = buildingLayout,
        ),
    )
}

private data class QueryInput(
    val date: LocalDate = Clock.System.todayIn(CampusZone),
    val filter: ClassroomFilter = ClassroomFilter(),
    val refreshNonce: Long = 0L,
)

private data class LoadTicket(
    val key: ClassroomRequestKey,
    val date: LocalDate,
    val filter: ClassroomFilter,
    val refreshNonce: Long,
)

internal sealed interface ActiveLoad {
    val key: ClassroomRequestKey

    data class Loading(
        override val key: ClassroomRequestKey,
        val progress: ClassroomLoadProgress = ClassroomLoadProgress(),
    ) : ActiveLoad

    data class Ready(
        override val key: ClassroomRequestKey,
        val snapshot: ClassroomDaySnapshot,
    ) : ActiveLoad

    data class Failed(override val key: ClassroomRequestKey) : ActiveLoad
}

internal data class DayProjectionContext(
    val selectedDate: LocalDate,
    val today: LocalDate,
    val currentTime: LocalTime,
    val rawFilter: ClassroomFilter,
    val units: List<ScheduleUnit>,
    val activeLoads: Map<ClassroomRequestKey, ActiveLoad>,
    val catalog: ClassroomCatalogData? = null,
    val buildingLayout: ClassroomBuildingLayout = ClassroomBuildingLayout(),
)

/**
 * 管理多日教室数据的并发加载：离开正在加载的日期时不中断请求，相同请求直接复用；
 * 并发网络请求超出 [maxConcurrentLoads] 时，取消最早发起且非当前浏览日期的任务。
 */
internal class ClassroomLoadCoordinator(
    private val maxConcurrentLoads: Int = MaxConcurrentClassroomLoads,
    private val currentActiveKey: () -> ClassroomRequestKey,
    private val loadDay: suspend (
        date: LocalDate,
        filter: ClassroomFilter,
        force: Boolean,
        onProgress: (ClassroomLoadProgress) -> Unit,
    ) -> ClassroomDaySnapshot,
    private val onActiveFailure: suspend (Exception) -> Unit,
) {
    private data class InFlightEntry(
        val generation: Long,
        val job: Job,
        val hasStartedNetwork: Boolean = false,
    )

    private val lock = PlatformLock()
    private var nextGeneration = 0L
    private val inFlight = LinkedHashMap<ClassroomRequestKey, InFlightEntry>()
    private val loadsFlow = MutableStateFlow<Map<ClassroomRequestKey, ActiveLoad>>(emptyMap())

    val loads: StateFlow<Map<ClassroomRequestKey, ActiveLoad>> = loadsFlow.asStateFlow()

    /** 请求加载 [date] 在 [filter] 下的教室数据；若相同请求仍在进行且 [force] 为 `false`，则直接复用现有任务。 */
    fun enqueue(
        scope: CoroutineScope,
        date: LocalDate,
        filter: ClassroomFilter,
        force: Boolean,
    ) {
        val key = classroomRequestKey(date, filter)
        var jobToCancel: Job? = null
        var jobToStart: Job? = null

        lock.withLock {
            val existing = inFlight[key]
            if (!force && existing != null && existing.job.isActive) {
                // 重新插入以移至 LinkedHashMap 尾部，更新最近访问顺序，避免切回该日期后仍被优先淘汰。
                inFlight.remove(key)
                inFlight[key] = existing
                return
            }
            if (existing != null) {
                inFlight.remove(key)
                jobToCancel = existing.job
            }
            val generation = ++nextGeneration
            // 先以 LAZY 模式写入 inFlight 再在锁外启动，确保立即执行的调度器也能读到已注册的任务记录。
            val job = scope.launch(start = CoroutineStart.LAZY) {
                runLoad(
                    key = key,
                    generation = generation,
                    date = date,
                    filter = filter,
                    force = force,
                )
            }
            inFlight[key] = InFlightEntry(generation = generation, job = job)
            jobToStart = job
        }
        jobToCancel?.cancel()
        jobToStart?.start()
    }

    /** 取消所有进行中的加载任务，并清空加载状态记录。 */
    fun clear() {
        val jobsToCancel = lock.withLock {
            val jobs = inFlight.values.map(InFlightEntry::job)
            inFlight.clear()
            nextGeneration++
            loadsFlow.value = emptyMap()
            jobs
        }
        jobsToCancel.forEach(Job::cancel)
    }

    private suspend fun runLoad(
        key: ClassroomRequestKey,
        generation: Long,
        date: LocalDate,
        filter: ClassroomFilter,
        force: Boolean,
    ) {
        try {
            val loaded = loadDay(date, filter, force) { progress ->
                onNetworkProgress(key, generation, progress)
            }
            finishReady(key, generation, loaded)
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            finishFailed(key, generation, cause)
        } finally {
            lock.withLock {
                if (inFlight[key]?.generation == generation) {
                    inFlight.remove(key)
                }
            }
        }
    }

    private fun onNetworkProgress(
        key: ClassroomRequestKey,
        generation: Long,
        progress: ClassroomLoadProgress,
    ) {
        val evictedJobs = mutableListOf<Job>()
        lock.withLock {
            val current = inFlight[key]
            if (current == null || current.generation != generation) return
            if (!current.hasStartedNetwork) {
                inFlight.remove(key)
                inFlight[key] = current.copy(hasStartedNetwork = true)
                evictOverflowNetworkLoadsLocked(protectedKey = key, evictedJobs = evictedJobs)
            }
            loadsFlow.update { map ->
                pruneRetainedLoadsLocked(map + (key to ActiveLoad.Loading(key = key, progress = progress)))
            }
        }
        evictedJobs.forEach(Job::cancel)
    }

    private fun finishReady(
        key: ClassroomRequestKey,
        generation: Long,
        snapshot: ClassroomDaySnapshot,
    ) {
        lock.withLock {
            if (inFlight[key]?.generation != generation) return
            inFlight.remove(key)
            loadsFlow.update { map ->
                pruneRetainedLoadsLocked(map + (key to ActiveLoad.Ready(key = key, snapshot = snapshot)))
            }
        }
    }

    private suspend fun finishFailed(
        key: ClassroomRequestKey,
        generation: Long,
        cause: Exception,
    ) {
        val isCurrentActive = lock.withLock {
            if (inFlight[key]?.generation != generation) return
            inFlight.remove(key)
            val active = currentActiveKey() == key
            loadsFlow.update { map ->
                if (active) {
                    pruneRetainedLoadsLocked(map + (key to ActiveLoad.Failed(key = key)))
                } else {
                    // 用户已滑离该日期：静默清除加载态且不弹 Toast，下次滑回时自动重新拉取。
                    map - key
                }
            }
            active
        }
        if (isCurrentActive) {
            onActiveFailure(cause)
        }
    }

    private fun evictOverflowNetworkLoadsLocked(
        protectedKey: ClassroomRequestKey,
        evictedJobs: MutableList<Job>,
    ) {
        var activeNetworkCount = inFlight.values.count { it.hasStartedNetwork && it.job.isActive }
        if (activeNetworkCount <= maxConcurrentLoads) return

        val activeKey = currentActiveKey()
        val iterator = inFlight.entries.iterator()
        while (activeNetworkCount > maxConcurrentLoads && iterator.hasNext()) {
            val (candidateKey, entry) = iterator.next()
            if (!entry.hasStartedNetwork || candidateKey == protectedKey || candidateKey == activeKey) continue
            iterator.remove()
            evictedJobs += entry.job
            loadsFlow.update { map ->
                if (map[candidateKey] is ActiveLoad.Loading) map - candidateKey else map
            }
            activeNetworkCount--
        }
    }

    private fun pruneRetainedLoadsLocked(
        map: Map<ClassroomRequestKey, ActiveLoad>,
    ): Map<ClassroomRequestKey, ActiveLoad> {
        if (map.size <= MaxRetainedLoadEntries) return map
        val activeKey = currentActiveKey()
        val retained = LinkedHashMap(map)
        val iterator = retained.entries.iterator()
        while (retained.size > MaxRetainedLoadEntries && iterator.hasNext()) {
            val (candidateKey, _) = iterator.next()
            if (candidateKey == activeKey || candidateKey in inFlight) continue
            iterator.remove()
        }
        return retained
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AvailableClassroomsViewModel(
    session: ZzuSession,
    private val classrooms: ClassroomRepository,
    private val preferences: AppPreferencesRepository,
) : ViewModel() {
    private val queryInputFlow = MutableStateFlow(QueryInput())
    private val searchQueryFlow = MutableStateFlow("")
    private var consumedRefreshNonce = 0L

    private val buildingLayoutState: StateFlow<ClassroomBuildingLayout> = preferences.preferences
        .map { it.classroomBuildingLayout }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ClassroomBuildingLayout(),
        )

    val failure = PendingFailure()

    private val loadCoordinator = ClassroomLoadCoordinator(
        currentActiveKey = {
            val input = queryInputFlow.value
            val catalog = classrooms.snapshot.value.catalog
            val sanitized = sanitizeRememberedCampus(input.filter, catalog)
            val buildingScope = resolveBuildingQueryScope(catalog, sanitized, buildingLayoutState.value)
            val serverFilter = sanitized.forServerQuery(buildingScope) ?: ClassroomFilter()
            classroomRequestKey(input.date, serverFilter)
        },
        loadDay = { date, filter, force, onProgress ->
            classrooms.loadDay(
                date = date,
                filter = filter,
                force = force,
                onProgress = onProgress,
            )
        },
        onActiveFailure = { cause ->
            failure.capture { throw cause }
        },
    )

    private val queryWithLayoutFlow = combine(
        queryInputFlow,
        buildingLayoutState,
    ) { input, layout -> input to layout }

    private val baseState = combine(
        queryWithLayoutFlow,
        classrooms.snapshot,
        classrooms.remoteCacheVersion,
        loadCoordinator.loads,
        campusMinuteTicks(),
    ) { (input, buildingLayout), cacheSnapshot, _, activeLoads, now ->
        val sanitizedFilter = sanitizeRememberedCampus(input.filter, cacheSnapshot.catalog)
        val context = DayProjectionContext(
            selectedDate = input.date,
            today = now.date,
            currentTime = now.time,
            rawFilter = sanitizedFilter,
            units = cacheSnapshot.catalog.effectiveUnits,
            activeLoads = activeLoads,
            catalog = cacheSnapshot.catalog,
            buildingLayout = buildingLayout,
        )
        val dayPages = projectClassroomDayPages(
            context = context,
            cachedDayLookup = { date, effectiveFilter ->
                classrooms.peekCachedDay(date, effectiveFilter)
            },
        )
        AvailableClassroomsState(
            selectedDate = input.date,
            today = now.date,
            currentTime = now.time,
            catalog = cacheSnapshot.catalog,
            rawFilter = sanitizedFilter,
            buildingLayout = buildingLayout,
            dayPages = dayPages,
        )
    }

    val state: StateFlow<AvailableClassroomsState> = combine(
        baseState,
        searchQueryFlow,
    ) { current, query ->
        val searchGroups = if (query.isBlank() || current.filteredRooms.isEmpty()) {
            emptyList()
        } else {
            searchClassroomsByBuilding(current.filteredRooms, query)
        }
        current.copy(searchResultGroups = searchGroups)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(stopTimeout = StateStopTimeout),
            initialAvailableClassroomsState(),
        )

    init {
        viewModelScope.launch {
            session.account
                .filter { it != AccountState.Restoring }
                .map { it is AccountState.SignedIn }
                .distinctUntilChanged()
                .collectLatest { isSignedIn ->
                    if (isSignedIn) runSignedIn() else forgetSignIn()
                }
        }
    }

    fun selectDate(date: LocalDate) {
        queryInputFlow.update { current -> current.copy(date = date) }
    }

    fun updateFilter(filter: ClassroomFilter) {
        val previousCampusId = queryInputFlow.value.filter.campusId
        queryInputFlow.update { current -> current.copy(filter = filter) }
        if (filter.campusId != previousCampusId) {
            viewModelScope.launch {
                preferences.update { it.copy(lastClassroomCampusId = filter.campusId) }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun refresh() {
        queryInputFlow.update { it.copy(refreshNonce = it.refreshNonce + 1) }
    }

    fun saveBuildingLayout(
        layout: ClassroomBuildingLayout,
        uncheckedBuildingIds: Set<Long>,
    ) {
        if (uncheckedBuildingIds.isNotEmpty()) {
            queryInputFlow.update { current ->
                val remaining = current.filter.buildingIds - uncheckedBuildingIds
                if (remaining == current.filter.buildingIds) {
                    current
                } else {
                    current.copy(filter = current.filter.copy(buildingIds = remaining))
                }
            }
        }
        viewModelScope.launch {
            preferences.update { current ->
                current.copy(
                    classroomBuildingOrder = layout.orderedIds,
                    hiddenClassroomBuildingIds = layout.hiddenIds,
                )
            }
        }
    }

    fun resetBuildingLayout() {
        queryInputFlow.update { current ->
            if (current.filter.buildingIds.isEmpty()) {
                current
            } else {
                current.copy(filter = current.filter.copy(buildingIds = emptySet()))
            }
        }
        viewModelScope.launch {
            preferences.update { current ->
                current.copy(
                    classroomBuildingOrder = emptyList(),
                    hiddenClassroomBuildingIds = emptySet(),
                )
            }
        }
    }

    /** 登录期间监听查询条件并提交加载任务：切换日期时不取消未完成的请求，退出登录时随当前协程作用域一并取消。 */
    private suspend fun runSignedIn() = coroutineScope {
        val savedCampusId = preferences.preferences.first().lastClassroomCampusId
        if (savedCampusId != null && queryInputFlow.value.filter.campusId == null) {
            queryInputFlow.update { current ->
                current.copy(filter = current.filter.copy(campusId = savedCampusId))
            }
        }
        combine(
            queryInputFlow,
            buildingLayoutState,
            classrooms.snapshot.map { it.catalog }.distinctUntilChanged(),
        ) { input, layout, catalog ->
            val sanitized = sanitizeRememberedCampus(input.filter, catalog)
            val buildingScope = resolveBuildingQueryScope(catalog, sanitized, layout)
            val serverFilter = sanitized.forServerQuery(buildingScope)
            val isManualRefresh = input.refreshNonce > consumedRefreshNonce
            when {
                serverFilter == null -> null
                buildingScope == ClassroomBuildingQueryScope.Empty && !isManualRefresh -> null
                else -> LoadTicket(
                    key = classroomRequestKey(input.date, serverFilter),
                    date = input.date,
                    filter = serverFilter,
                    refreshNonce = input.refreshNonce,
                )
            }
        }
            .distinctUntilChanged()
            .collect { ticket ->
                if (ticket == null) return@collect
                val force = ticket.refreshNonce > consumedRefreshNonce
                consumedRefreshNonce = ticket.refreshNonce
                loadCoordinator.enqueue(
                    scope = this,
                    date = ticket.date,
                    filter = ticket.filter,
                    force = force,
                )
            }
    }

    private fun forgetSignIn() {
        consumedRefreshNonce = 0L
        queryInputFlow.value = QueryInput()
        searchQueryFlow.value = ""
        loadCoordinator.clear()
        failure.clear()
    }
}

private fun sanitizeRememberedCampus(
    filter: ClassroomFilter,
    catalog: ClassroomCatalogData?,
): ClassroomFilter {
    val campusId = filter.campusId ?: return filter
    if (catalog == null || catalog.campuses.any { it.id == campusId }) return filter
    return filter.copy(campusId = null)
}

private fun initialAvailableClassroomsState(): AvailableClassroomsState {
    val now = Clock.System.now().toLocalDateTime(CampusZone)
    return AvailableClassroomsState(
        selectedDate = now.date,
        today = now.date,
        currentTime = now.time,
    )
}

/**
 * 构建当前选中日期及前后 [AdjacentProjectedDaysRadius] 天内的页面状态。
 *
 * 相邻日期仅读取本地缓存或已有的加载状态，不主动发起网络请求；既无缓存也未在加载的相邻日期不写入返回结果，
 * 由 [AvailableClassroomsState.pageFor] 返回默认加载状态。
 */
internal fun projectClassroomDayPages(
    context: DayProjectionContext,
    cachedDayLookup: (date: LocalDate, effectiveFilter: ClassroomFilter) -> ClassroomDaySnapshot?,
): Map<LocalDate, ClassroomDayPageState> = buildMap {
    val buildingScope = resolveBuildingQueryScope(
        catalog = context.catalog,
        filter = context.rawFilter,
        layout = context.buildingLayout,
    )
    val isAllBuildingsHidden = isAllCampusBuildingsHidden(
        catalog = context.catalog,
        campusId = context.rawFilter.campusId,
        layout = context.buildingLayout,
    )
    val buildingProjection = ClassroomBuildingProjection(
        scope = buildingScope,
        orderedIds = context.buildingLayout.orderedIds,
    )
    for (offset in -AdjacentProjectedDaysRadius..AdjacentProjectedDaysRadius) {
        val date = context.selectedDate.plus(offset, DateTimeUnit.DAY)
        val isSelected = offset == 0
        val effectiveFilter = context.rawFilter.effectiveFor(isToday = date == context.today)
        val requestFilter = effectiveFilter.forServerQuery(buildingScope)
        val requestKey = requestFilter?.let { classroomRequestKey(date, it) }
        val matchingLoad = requestKey?.let { context.activeLoads[it] }
        val daySnapshot = when {
            buildingScope == ClassroomBuildingQueryScope.Empty || requestFilter == null -> null
            else -> (matchingLoad as? ActiveLoad.Ready)?.snapshot ?: cachedDayLookup(date, requestFilter)
        }
        val hasDayData = daySnapshot != null || matchingLoad != null || isAllBuildingsHidden
        if (!isSelected && !hasDayData) continue
        put(
            date,
            projectClassroomDayPage(
                context = context,
                inputs = ProjectedDayInputs(
                    date = date,
                    effectiveFilter = effectiveFilter,
                    buildingProjection = buildingProjection,
                    isAllBuildingsHidden = isAllBuildingsHidden,
                    matchingLoad = matchingLoad,
                    daySnapshot = daySnapshot,
                ),
            ),
        )
    }
}

private data class ProjectedDayInputs(
    val date: LocalDate,
    val effectiveFilter: ClassroomFilter,
    val buildingProjection: ClassroomBuildingProjection,
    val isAllBuildingsHidden: Boolean,
    val matchingLoad: ActiveLoad?,
    val daySnapshot: ClassroomDaySnapshot?,
)

private fun projectClassroomDayPage(
    context: DayProjectionContext,
    inputs: ProjectedDayInputs,
): ClassroomDayPageState {
    val isRefreshing = inputs.matchingLoad is ActiveLoad.Loading
    val progress = (inputs.matchingLoad as? ActiveLoad.Loading)?.progress
    val filtered = if (isRefreshing || inputs.isAllBuildingsHidden) {
        emptyList()
    } else {
        inputs.daySnapshot?.let { day ->
            filterClassrooms(
                items = day.items,
                filter = inputs.effectiveFilter,
                availability = ClassroomAvailabilityContext(
                    currentTime = context.currentTime,
                    isToday = inputs.date == context.today,
                    units = context.units,
                ),
                buildingProjection = inputs.buildingProjection,
                isPreSorted = true,
            )
        }.orEmpty()
    }
    val groups = if (filtered.isEmpty()) emptyList() else groupClassroomsByBuilding(filtered)
    val status = when {
        isRefreshing -> ClassroomBrowserStatus.Loading
        inputs.isAllBuildingsHidden -> ClassroomBrowserStatus.Empty
        inputs.daySnapshot == null && inputs.matchingLoad is ActiveLoad.Failed -> ClassroomBrowserStatus.Failed
        inputs.daySnapshot == null -> ClassroomBrowserStatus.Loading
        filtered.isEmpty() -> ClassroomBrowserStatus.Empty
        else -> ClassroomBrowserStatus.Ready
    }
    return ClassroomDayPageState(
        date = inputs.date,
        effectiveFilter = inputs.effectiveFilter,
        filteredRooms = filtered,
        groups = groups,
        status = status,
        isAllBuildingsHidden = inputs.isAllBuildingsHidden,
        isRefreshing = isRefreshing,
        loadProgress = progress,
        lastUpdatedAt = inputs.daySnapshot?.fetchedAt,
    )
}

@Composable
fun AvailableClassroomsRoute(onBack: () -> Unit) {
    val viewModel = metroViewModel<AvailableClassroomsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    FailureToasts(viewModel.failure)

    AvailableClassroomsPage(
        state = state,
        onDateSelect = viewModel::selectDate,
        onFilterChange = viewModel::updateFilter,
        onSaveBuildingLayout = viewModel::saveBuildingLayout,
        onResetBuildingLayout = viewModel::resetBuildingLayout,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onRefresh = viewModel::refresh,
        onBack = onBack,
    )
}
