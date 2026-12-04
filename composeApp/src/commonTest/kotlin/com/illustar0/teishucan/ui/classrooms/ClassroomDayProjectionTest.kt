package com.illustar0.teishucan.ui.classrooms

import com.illustar0.teishucan.data.classroomRequestKey
import com.illustar0.teishucan.domain.ClassroomActivityKind
import com.illustar0.teishucan.domain.ClassroomBuilding
import com.illustar0.teishucan.domain.ClassroomBuildingLayout
import com.illustar0.teishucan.domain.ClassroomCampus
import com.illustar0.teishucan.domain.ClassroomCatalogData
import com.illustar0.teishucan.domain.ClassroomDaySnapshot
import com.illustar0.teishucan.domain.ClassroomFilter
import com.illustar0.teishucan.domain.ClassroomItem
import com.illustar0.teishucan.domain.ClassroomLoadProgress
import com.illustar0.teishucan.domain.ClassroomOccupation
import com.illustar0.teishucan.domain.ClassroomTimeFilter
import com.illustar0.teishucan.domain.DefaultScheduleUnits
import com.illustar0.teishucan.domain.searchClassroomsByBuilding
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.classrooms_building_menu_edit
import com.illustar0.teishucan.resources.classrooms_building_menu_reset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class ClassroomDayProjectionTest {
    private val today = LocalDate(2026, 11, 24)
    private val tomorrow = LocalDate(2026, 11, 25)
    private val yesterday = LocalDate(2026, 11, 23)
    private val fetchedAt = Instant.parse("2026-11-24T01:00:00Z")

    private val morningBusyRoom = ClassroomItem(
        id = 1,
        code = "N1-101",
        name = "南核心101",
        buildingId = 10,
        buildingName = "南核心教学楼",
        campusId = 1,
        campusName = "主校区",
        occupations = listOf(
            ClassroomOccupation(
                activityKind = ClassroomActivityKind.Lesson,
                activityName = "高等数学",
                teacherName = "王老师",
                startTime = LocalTime(8, 0),
                endTime = LocalTime(9, 50),
            ),
        ),
    )

    private val allDayFreeRoom = ClassroomItem(
        id = 2,
        code = "N1-102",
        name = "南核心102",
        buildingId = 10,
        buildingName = "南核心教学楼",
        campusId = 1,
        campusName = "主校区",
    )

    @Test
    fun effectiveFor_degradesNowOffTodayWithoutMutatingRawFilter() {
        val raw = ClassroomFilter(
            campusId = 1L,
            buildingIds = setOf(10L),
            timeFilter = ClassroomTimeFilter.Now,
            onlyAvailable = true,
        )

        val onToday = raw.effectiveFor(isToday = true)
        val offToday = raw.effectiveFor(isToday = false)

        assertEquals(ClassroomTimeFilter.Now, onToday.timeFilter)
        assertEquals(ClassroomTimeFilter.Periods(), offToday.timeFilter)
        assertEquals(1L, offToday.campusId)
        assertEquals(setOf(10L), offToday.buildingIds)
        assertEquals(ClassroomTimeFilter.Now, raw.timeFilter)
    }

    @Test
    fun projectClassroomDayPages_rendersCachedNeighborsIndependentlyAndDefaultsUncachedToLoading() {
        val cache = mapOf(
            today to ClassroomDaySnapshot(today, fetchedAt, listOf(morningBusyRoom, allDayFreeRoom)),
            tomorrow to ClassroomDaySnapshot(tomorrow, fetchedAt, listOf(morningBusyRoom, allDayFreeRoom)),
        )
        val rawFilter = ClassroomFilter(timeFilter = ClassroomTimeFilter.Now, onlyAvailable = true)
        val context = DayProjectionContext(
            selectedDate = today,
            today = today,
            currentTime = LocalTime(10, 30),
            rawFilter = rawFilter,
            units = DefaultScheduleUnits,
            activeLoads = emptyMap(),
        )

        val pages = projectClassroomDayPages(context) { date, _ -> cache[date] }
        val state = AvailableClassroomsState(
            selectedDate = today,
            today = today,
            currentTime = LocalTime(10, 30),
            rawFilter = rawFilter,
            dayPages = pages,
        )

        val todayPage = state.pageFor(today)
        assertEquals(ClassroomBrowserStatus.Ready, todayPage.status)
        assertEquals(ClassroomTimeFilter.Now, todayPage.effectiveFilter.timeFilter)
        assertEquals(listOf("南核心101", "南核心102"), todayPage.filteredRooms.map(ClassroomItem::name))

        // 非当天页面将“此刻空闲”降级为全天无占用，排除上午有课的 101。
        val tomorrowPage = state.pageFor(tomorrow)
        assertEquals(ClassroomBrowserStatus.Ready, tomorrowPage.status)
        assertEquals(ClassroomTimeFilter.Periods(), tomorrowPage.effectiveFilter.timeFilter)
        assertEquals(listOf("南核心102"), tomorrowPage.filteredRooms.map(ClassroomItem::name))

        assertFalse(yesterday in pages)
        val yesterdayPage = state.pageFor(yesterday)
        assertEquals(ClassroomBrowserStatus.Loading, yesterdayPage.status)
        assertTrue(yesterdayPage.filteredRooms.isEmpty())
        assertEquals(ClassroomTimeFilter.Periods(), yesterdayPage.effectiveFilter.timeFilter)
    }

    @Test
    fun projectClassroomDayPages_isolatesActiveLoadingAndFailureToMatchingDate() {
        val cache = mapOf(
            today to ClassroomDaySnapshot(today, fetchedAt, listOf(allDayFreeRoom)),
        )
        val filter = ClassroomFilter()
        val loadingProgress = ClassroomLoadProgress(loadedPages = 2, totalPages = 5)
        val tomorrowKey = classroomRequestKey(tomorrow, filter)
        val loadingContext = DayProjectionContext(
            selectedDate = tomorrow,
            today = today,
            currentTime = LocalTime(10, 30),
            rawFilter = filter,
            units = DefaultScheduleUnits,
            activeLoads = mapOf(
                tomorrowKey to ActiveLoad.Loading(
                    key = tomorrowKey,
                    progress = loadingProgress,
                ),
            ),
        )

        val loadingPages = projectClassroomDayPages(loadingContext) { date, _ -> cache[date] }

        assertEquals(ClassroomBrowserStatus.Loading, loadingPages.getValue(tomorrow).status)
        assertTrue(loadingPages.getValue(tomorrow).isRefreshing)
        assertEquals(loadingProgress, loadingPages.getValue(tomorrow).loadProgress)
        assertEquals(ClassroomBrowserStatus.Ready, loadingPages.getValue(today).status)
        assertFalse(loadingPages.getValue(today).isRefreshing)
        assertNull(loadingPages.getValue(today).loadProgress)

        // 选中今天时仍同步投影相邻日期的后台加载进度，供横滑拖拽时直接预览。
        val backOnTodayPages = projectClassroomDayPages(
            loadingContext.copy(selectedDate = today),
        ) { date, _ -> cache[date] }
        assertEquals(ClassroomBrowserStatus.Ready, backOnTodayPages.getValue(today).status)
        assertEquals(ClassroomBrowserStatus.Loading, backOnTodayPages.getValue(tomorrow).status)
        assertEquals(loadingProgress, backOnTodayPages.getValue(tomorrow).loadProgress)

        val failedContext = loadingContext.copy(
            activeLoads = mapOf(tomorrowKey to ActiveLoad.Failed(key = tomorrowKey)),
        )
        val failedPages = projectClassroomDayPages(failedContext) { date, _ -> cache[date] }

        assertEquals(ClassroomBrowserStatus.Failed, failedPages.getValue(tomorrow).status)
        assertEquals(ClassroomBrowserStatus.Ready, failedPages.getValue(today).status)
    }

    private val projectionCatalog = ClassroomCatalogData(
        campuses = listOf(
            ClassroomCampus(id = 1L, name = "主校区"),
            ClassroomCampus(id = 2L, name = "南校区"),
        ),
        buildings = listOf(
            ClassroomBuilding(id = 10L, name = "南核心教学楼", campusId = 1L),
            ClassroomBuilding(id = 11L, name = "北核心教学楼", campusId = 1L),
            ClassroomBuilding(id = 20L, name = "南区2号楼", campusId = 2L),
        ),
    )

    private val cachedMultiBuildingSnapshot by lazy {
        val northFreeRoom = ClassroomItem(
            id = 3,
            code = "B1-201",
            name = "北核心201",
            buildingId = 11,
            buildingName = "北核心教学楼",
            campusId = 1,
            campusName = "主校区",
        )
        val southCampusRoom = ClassroomItem(
            id = 4,
            code = "S2-301",
            name = "南区2_301",
            buildingId = 20,
            buildingName = "南区2号楼",
            campusId = 2,
            campusName = "南校区",
        )
        ClassroomDaySnapshot(
            date = today,
            fetchedAt = fetchedAt,
            items = listOf(morningBusyRoom, allDayFreeRoom, northFreeRoom, southCampusRoom),
        )
    }

    @Test
    fun cachedProjection_allHiddenAndLoadingWithoutCatalog_respectVisibilityRules() {
        // 目录尚未加载时，不触发「全部隐藏」提示。
        val loadingWithoutCatalog = projectClassroomDayPages(
            DayProjectionContext(
                selectedDate = today,
                today = today,
                currentTime = LocalTime(9, 0),
                rawFilter = ClassroomFilter(campusId = 1L),
                units = DefaultScheduleUnits,
                activeLoads = emptyMap(),
                catalog = null,
                buildingLayout = ClassroomBuildingLayout(hiddenIds = setOf(10L, 11L)),
            ),
        ) { _, _ -> null }.getValue(today)
        assertEquals(ClassroomBrowserStatus.Loading, loadingWithoutCatalog.status)
        assertFalse(loadingWithoutCatalog.isAllBuildingsHidden)

        // 当前校区（主校区）全部隐藏：即使命中缓存，普通列表与搜索均为空，且标记 isAllBuildingsHidden。
        val allHiddenPage = projectClassroomDayPages(
            DayProjectionContext(
                selectedDate = today,
                today = today,
                currentTime = LocalTime(9, 0),
                rawFilter = ClassroomFilter(campusId = 1L, timeFilter = ClassroomTimeFilter.Now),
                units = DefaultScheduleUnits,
                activeLoads = emptyMap(),
                catalog = projectionCatalog,
                buildingLayout = ClassroomBuildingLayout(hiddenIds = setOf(10L, 11L)),
            ),
        ) { _, _ -> cachedMultiBuildingSnapshot }.getValue(today)
        assertEquals(ClassroomBrowserStatus.Empty, allHiddenPage.status)
        assertTrue(allHiddenPage.isAllBuildingsHidden)
        assertTrue(allHiddenPage.filteredRooms.isEmpty())
        assertTrue(allHiddenPage.groups.isEmpty())
        assertTrue(searchClassroomsByBuilding(allHiddenPage.filteredRooms, "核心").isEmpty())
    }

    @Test
    fun cachedProjection_restoreSingleBuildingAndSwitchCampus_updatesListAndSearch() {
        // 恢复主校区中的 10 号楼：缓存结果立即生效，仅出现 10 号楼且满足当前时刻（09:00 空闲）的教室。
        val restoredOnePage = projectClassroomDayPages(
            DayProjectionContext(
                selectedDate = today,
                today = today,
                currentTime = LocalTime(9, 0),
                rawFilter = ClassroomFilter(campusId = 1L, timeFilter = ClassroomTimeFilter.Now),
                units = DefaultScheduleUnits,
                activeLoads = emptyMap(),
                catalog = projectionCatalog,
                buildingLayout = ClassroomBuildingLayout(hiddenIds = setOf(11L)),
            ),
        ) { _, _ -> cachedMultiBuildingSnapshot }.getValue(today)
        assertEquals(ClassroomBrowserStatus.Ready, restoredOnePage.status)
        assertFalse(restoredOnePage.isAllBuildingsHidden)
        assertEquals(listOf("南核心102"), restoredOnePage.filteredRooms.map(ClassroomItem::name))
        assertEquals(
            listOf("南核心102"),
            searchClassroomsByBuilding(restoredOnePage.filteredRooms, "核心")
                .flatMap { it.rooms }
                .map(ClassroomItem::name),
        )

        // 再次隐藏 10 号楼并切换到仍有可见楼栋的南校区：能正常查询南校区教室。
        val switchedCampusPage = projectClassroomDayPages(
            DayProjectionContext(
                selectedDate = today,
                today = today,
                currentTime = LocalTime(9, 0),
                rawFilter = ClassroomFilter(campusId = 2L, timeFilter = ClassroomTimeFilter.Now),
                units = DefaultScheduleUnits,
                activeLoads = emptyMap(),
                catalog = projectionCatalog,
                buildingLayout = ClassroomBuildingLayout(hiddenIds = setOf(10L, 11L)),
            ),
        ) { _, _ -> cachedMultiBuildingSnapshot }.getValue(today)
        assertEquals(ClassroomBrowserStatus.Ready, switchedCampusPage.status)
        assertFalse(switchedCampusPage.isAllBuildingsHidden)
        assertEquals(listOf("南区2_301"), switchedCampusPage.filteredRooms.map(ClassroomItem::name))
    }

    @Test
    fun filterMoreMenu_exposesEditAndResetActionsInOrder() {
        assertEquals(
            listOf(
                Res.string.classrooms_building_menu_edit,
                Res.string.classrooms_building_menu_reset,
            ),
            classroomFilterMenuOptionResources(),
        )
    }
}
