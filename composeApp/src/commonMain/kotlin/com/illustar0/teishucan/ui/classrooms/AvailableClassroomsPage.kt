package com.illustar0.teishucan.ui.classrooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.ClassroomActivityKind
import com.illustar0.teishucan.domain.ClassroomBuilding
import com.illustar0.teishucan.domain.ClassroomBuildingEditorDraft
import com.illustar0.teishucan.domain.ClassroomBuildingGroup
import com.illustar0.teishucan.domain.ClassroomCampus
import com.illustar0.teishucan.domain.ClassroomCatalogData
import com.illustar0.teishucan.domain.ClassroomFilter
import com.illustar0.teishucan.domain.ClassroomItem
import com.illustar0.teishucan.domain.ClassroomLoadProgress
import com.illustar0.teishucan.domain.ClassroomOccupation
import com.illustar0.teishucan.domain.ClassroomTimeFilter
import com.illustar0.teishucan.domain.ClassroomType
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.effectiveUnits
import com.illustar0.teishucan.domain.groupClassroomsByBuilding
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.classrooms_empty_all_buildings_hidden
import com.illustar0.teishucan.resources.classrooms_filter_button
import com.illustar0.teishucan.resources.classrooms_refresh
import com.illustar0.teishucan.resources.classrooms_search_empty
import com.illustar0.teishucan.resources.classrooms_search_placeholder
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.service_available_classrooms
import com.illustar0.teishucan.ui.component.DatePickerSheet
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalIsBlurEnabled
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.TopBarActionSpacing
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.glass.rememberGlassSearchBarAlpha
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private sealed interface ClassroomSheet {
    data object DatePicker : ClassroomSheet
    data class Filter(val startsOnBuildingEditor: Boolean = false) : ClassroomSheet
    data class Detail(val room: ClassroomItem) : ClassroomSheet
}

@Composable
fun AvailableClassroomsPage(
    state: AvailableClassroomsState,
    onDateSelect: (LocalDate) -> Unit,
    onFilterChange: (ClassroomFilter) -> Unit,
    onCommitBuildingEdit: (campusId: Long?, editorDraft: ClassroomBuildingEditorDraft) -> Unit,
    onResetBuildingLayout: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val isBlurEnabled = LocalIsBlurEnabled.current
    val backdrop = rememberBlurBackdrop()
    val focusManager = LocalFocusManager.current
    val searchPlaceholder = stringResource(Res.string.classrooms_search_placeholder)
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val searchBarAlpha = rememberGlassSearchBarAlpha(isSearchExpanded)
    val searchListState = rememberLazyListState()
    val currentOnSearchQueryChange by rememberUpdatedState(onSearchQueryChange)
    var activeSheet by remember { mutableStateOf<ClassroomSheet?>(null) }
    val pagerController = rememberClassroomDatePagerController(initialDate = state.selectedDate)
    val isToday = state.selectedDate == state.today
    val activeFilterCount = state.filter.activeFilterCount(isToday)
    val units = state.catalog.effectiveUnits
    val selectedPeriods = (state.filter.timeFilter as? ClassroomTimeFilter.Periods)?.periods.orEmpty()

    LaunchedEffect(isSearchExpanded) {
        if (!isSearchExpanded) currentOnSearchQueryChange("")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .graphicsLayer { alpha = searchBarAlpha.value }
                .then(if (isSearchExpanded) Modifier.clearAndSetSemantics {} else Modifier),
            topBar = {
                PageTopAppBar(
                    title = stringResource(Res.string.service_available_classrooms),
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    contentModifier = Modifier.glassSearchBarTransition(
                        expanded = isSearchExpanded,
                        blurEnabled = isBlurEnabled,
                    ) { 1f },
                    navigationIcon = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(TopBarActionSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassIconButton(onClick = onBack) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                                    contentDescription = stringResource(Res.string.navigate_back),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            }
                            // 玻璃按钮没有禁用态：刷新期间忽略点按，并向无障碍服务报告为禁用。
                            GlassIconButton(
                                onClick = { if (!state.isRefreshing) onRefresh() },
                                modifier = Modifier.semantics { if (state.isRefreshing) disabled() },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                    contentDescription = stringResource(Res.string.classrooms_refresh),
                                    tint = if (state.isRefreshing) {
                                        MiuixTheme.colorScheme.disabledOnSecondaryVariant
                                    } else {
                                        MiuixTheme.colorScheme.onBackground
                                    },
                                )
                            }
                        }
                    },
                    actions = {
                        GlassIconButton(onClick = { isSearchExpanded = true }) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                contentDescription = searchPlaceholder,
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                        GlassIconButton(onClick = { activeSheet = ClassroomSheet.Filter() }) {
                            BadgedBox(
                                badge = {
                                    if (activeFilterCount > 0) {
                                        Badge(
                                            containerColor = MiuixTheme.colorScheme.primary,
                                            contentColor = MiuixTheme.colorScheme.onPrimary,
                                        ) {
                                            Text(text = activeFilterCount.toString())
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Filter),
                                    contentDescription = stringResource(Res.string.classrooms_filter_button),
                                    tint = if (activeFilterCount > 0) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onBackground
                                    },
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            ClassroomBrowser(
                state = state,
                pagerController = pagerController,
                onDateSelect = onDateSelect,
                onOpenDatePicker = { activeSheet = ClassroomSheet.DatePicker },
                onFilterChange = onFilterChange,
                onEditBuildings = { activeSheet = ClassroomSheet.Filter(startsOnBuildingEditor = true) },
                onRoomClick = { activeSheet = ClassroomSheet.Detail(it) },
                onRetry = onRefresh,
                modifier = Modifier.fillMaxSize(),
                backdrop = backdrop,
                contentPadding = innerPadding,
                nestedScrollConnection = scrollBehavior.nestedScrollConnection,
                onOverscrollOffsetChange = { scrollBehavior.state.overscrollOffset = it },
            )
            DatePickerSheet(
                show = activeSheet is ClassroomSheet.DatePicker,
                selectedDate = pagerController.displayedDate,
                today = state.today,
                onDateConfirm = { date ->
                    onDateSelect(date)
                    pagerController.jumpTo(date)
                    activeSheet = null
                },
                onDismissRequest = {
                    if (activeSheet is ClassroomSheet.DatePicker) activeSheet = null
                },
            )
            ClassroomFilterSheet(
                show = activeSheet is ClassroomSheet.Filter,
                filter = state.filter,
                catalog = state.catalog,
                buildingLayout = state.buildingLayout,
                isToday = isToday,
                startsOnBuildingEditor = (activeSheet as? ClassroomSheet.Filter)?.startsOnBuildingEditor == true,
                onApply = { updated ->
                    onFilterChange(updated)
                    activeSheet = null
                },
                onCommitBuildingEdit = onCommitBuildingEdit,
                onResetBuildingLayout = onResetBuildingLayout,
                onDismissRequest = {
                    if (activeSheet is ClassroomSheet.Filter) activeSheet = null
                },
            )
            ClassroomDetailSheet(
                room = (activeSheet as? ClassroomSheet.Detail)?.room,
                selectedPeriods = selectedPeriods,
                onDismissRequest = {
                    if (activeSheet is ClassroomSheet.Detail) activeSheet = null
                },
                units = units,
            )
        }

        val searchBarSpace = GlassSearchOverlayDefaults.BarHeight + GlassSearchOverlayDefaults.VerticalPadding * 2
        GlassSearchOverlay(
            expanded = isSearchExpanded,
            onDismissRequest = { isSearchExpanded = false },
            scrollMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding +
                ClassroomBrowserDefaults.FirstGroupHeaderTopPadding,
            label = searchPlaceholder,
            scrollOffset = {
                when {
                    searchListState.layoutInfo.totalItemsCount == 0 -> 0f
                    searchListState.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
                    else -> searchListState.firstVisibleItemScrollOffset.toFloat()
                }
            },
            blurEnabled = isBlurEnabled,
        ) { query ->
            LaunchedEffect(query) {
                currentOnSearchQueryChange(query)
                if (searchListState.firstVisibleItemIndex != 0 || searchListState.firstVisibleItemScrollOffset != 0) {
                    searchListState.scrollToItem(0)
                }
            }
            if (query.isNotBlank()) {
                val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + searchBarSpace
                ClassroomSearchResults(
                    groups = state.searchResultGroups,
                    isRefreshing = state.isRefreshing || state.status == ClassroomBrowserStatus.Loading,
                    isAllBuildingsHidden = state.isAllBuildingsHidden,
                    loadProgress = state.loadProgress,
                    timeFilter = state.filter.timeFilter,
                    currentTime = state.currentTime,
                    isToday = isToday,
                    units = units,
                    listState = searchListState,
                    topPadding = topInset,
                    onRoomClick = { room ->
                        focusManager.clearFocus()
                        activeSheet = ClassroomSheet.Detail(room)
                    },
                )
            }
        }
    }
}

private val SearchStateHorizontalPadding = 24.dp
private val SearchStateVerticalPadding = 48.dp

@Composable
private fun ClassroomSearchResults(
    groups: List<ClassroomBuildingGroup>,
    isRefreshing: Boolean,
    isAllBuildingsHidden: Boolean,
    loadProgress: ClassroomLoadProgress?,
    timeFilter: ClassroomTimeFilter,
    currentTime: LocalTime,
    isToday: Boolean,
    units: List<ScheduleUnit>,
    listState: LazyListState,
    topPadding: Dp,
    onRoomClick: (ClassroomItem) -> Unit,
) {
    when {
        isRefreshing -> {
            ClassroomLoadingIndicator(
                loadProgress = loadProgress,
                summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .padding(top = topPadding)
                    .padding(
                        horizontal = SearchStateHorizontalPadding,
                        vertical = SearchStateVerticalPadding,
                    ),
            )
        }
        groups.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topPadding)
                    .padding(
                        horizontal = SearchStateHorizontalPadding,
                        vertical = SearchStateVerticalPadding,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        if (isAllBuildingsHidden) {
                            Res.string.classrooms_empty_all_buildings_hidden
                        } else {
                            Res.string.classrooms_search_empty
                        },
                    ),
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        else -> {
            val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .overScrollVertical(),
                contentPadding = PaddingValues(
                    top = topPadding,
                    bottom = maxOf(imeBottom, navBottom) + CardSpacing,
                ),
                overscrollEffect = null,
            ) {
                classroomBuildingGroups(
                    groups = groups,
                    timeFilter = timeFilter,
                    currentTime = currentTime,
                    isToday = isToday,
                    units = units,
                    onRoomClick = onRoomClick,
                    showCampusInHeader = false,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AvailableClassroomsPagePreview() {
    val rooms = listOf(
        ClassroomItem(
            id = 1,
            code = "N1-101",
            name = "南核心101",
            buildingId = 10,
            buildingName = "南核心教学楼",
            campusId = 1,
            campusName = "主校区",
            occupations = emptyList(),
        ),
        ClassroomItem(
            id = 2,
            code = "N1-203",
            name = "南核心203",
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
        ),
    )
    val previewDate = LocalDate(2026, 11, 24)
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        AvailableClassroomsPage(
            state = AvailableClassroomsState(
                selectedDate = previewDate,
                today = previewDate,
                currentTime = LocalTime(10, 30),
                catalog = ClassroomCatalogData(
                    campuses = listOf(ClassroomCampus(1, "主校区")),
                    buildings = listOf(ClassroomBuilding(10, "南核心教学楼", 1)),
                    roomTypes = listOf(ClassroomType(1, "多媒体教室")),
                    floors = listOf(1, 2, 3),
                ),
                dayPages = mapOf(
                    previewDate to ClassroomDayPageState(
                        date = previewDate,
                        filteredRooms = rooms,
                        groups = groupClassroomsByBuilding(rooms),
                        status = ClassroomBrowserStatus.Ready,
                    ),
                ),
            ),
            onDateSelect = {},
            onFilterChange = {},
            onCommitBuildingEdit = { _, _ -> },
            onResetBuildingLayout = {},
            onSearchQueryChange = {},
            onRefresh = {},
            onBack = {},
        )
    }
}
