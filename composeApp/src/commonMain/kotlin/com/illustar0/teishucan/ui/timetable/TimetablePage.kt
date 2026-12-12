package com.illustar0.teishucan.ui.timetable

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.TimetableWeek
import com.illustar0.teishucan.domain.lessonsForExport
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.destination_timetable
import com.illustar0.teishucan.resources.timetable_back_to_current_week
import com.illustar0.teishucan.resources.timetable_export_title
import com.illustar0.teishucan.resources.timetable_fetch
import com.illustar0.teishucan.resources.timetable_load_failed
import com.illustar0.teishucan.resources.timetable_loading
import com.illustar0.teishucan.resources.timetable_next_week
import com.illustar0.teishucan.resources.timetable_no_lessons
import com.illustar0.teishucan.resources.timetable_not_fetched
import com.illustar0.teishucan.resources.timetable_previous_week
import com.illustar0.teishucan.resources.timetable_retry
import com.illustar0.teishucan.resources.timetable_select_week
import com.illustar0.teishucan.resources.timetable_term
import com.illustar0.teishucan.resources.timetable_term_name
import com.illustar0.teishucan.resources.timetable_week_number
import com.illustar0.teishucan.ui.component.DateSkeleton
import com.illustar0.teishucan.ui.component.DateWithYearSkeleton
import com.illustar0.teishucan.ui.component.EntryStack
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.component.RefreshContainer
import com.illustar0.teishucan.ui.component.Timetable
import com.illustar0.teishucan.ui.component.TopBarRefreshButton
import com.illustar0.teishucan.ui.component.animation.CalmMotion
import com.illustar0.teishucan.ui.component.rememberLocalizedFormatter
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.FloatingActionButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbarDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.utils.springAnimateToPage

private val TimetablePadding = PaddingValues(start = 4.dp, end = 8.dp, bottom = 8.dp)
private val WeekToolbarInnerPadding = 4.dp
private val WeekCenterHorizontalPadding = 8.dp
private val FabSpacing = 16.dp
private const val FabHiddenScale = 0.6f

enum class TimetableStatus { Ready, NoLessons, Loading, Failed, NotFetched }

data class TimetableState(
    val today: LocalDate,
    val terms: List<TimetableTerm> = emptyList(),
    val term: TimetableTerm? = null,
    val status: TimetableStatus = TimetableStatus.NotFetched,
    val isRefreshing: Boolean = false,
    val conflictChoices: List<ConflictChoice> = emptyList(),
    val export: TimetableExportUiState = TimetableExportUiState(),
)

@Composable
fun TimetablePage(
    state: TimetableState,
    onRefresh: () -> Unit,
    onTermSelect: (TimetableTerm) -> Unit,
    onPutInFront: (conflict: List<TimetableEntry>, front: TimetableEntry) -> Unit,
    bottomPadding: Dp,
    exportCallbacks: TimetableExportSheetCallbacks = TimetableExportSheetCallbacks.Empty,
) {
    val today = state.today
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()
    val term = state.term
    val weeks = term?.weeks.orEmpty()
    // 未加载的学期也有周次，但只有日期，不能据此判断能否展示课表。
    val readyTerm = term.takeIf { state.status == TimetableStatus.Ready }
    // 每个学期打开自己的默认周，而不是沿用上个学期的页码。
    val pagerState = key(term?.id) {
        rememberPagerState(
            initialPage = weeks.indexOfFirst { today in it.dates }.coerceAtLeast(0),
            pageCount = { weeks.size },
        )
    }
    val coroutineScope = rememberCoroutineScope()
    val weekNavigator = remember(pagerState, coroutineScope) {
        WeekNavigator(pagerState = pagerState, scope = coroutineScope)
    }
    val density = LocalDensity.current
    var weekSwitcherHeight by remember { mutableStateOf(0.dp) }
    var openedStack by remember { mutableStateOf<EntryStack?>(null) }
    var isWeekPickerOpen by remember(term?.id) { mutableStateOf(false) }
    val termMenuAnchor = rememberGlassPopupAnchor()
    var isTermMenuOpen by remember { mutableStateOf(false) }
    val defaultCalendarName = stringResource(Res.string.destination_timetable)
    val exportSheetState = remember(state.export.isSheetOpen, readyTerm?.id) {
        if (state.export.isSheetOpen && readyTerm != null) {
            TimetableExportSheetState(
                initialCustomName = state.export.settings.resolvedCustomCalendarName(defaultCalendarName),
                initialColor = state.export.settings.customCalendarColor,
            )
        } else {
            null
        }
    }
    val exportedLessonCount = remember(
        state.export.exportedLessonCount,
        readyTerm,
        state.conflictChoices,
        state.export.settings.onlyPinned,
    ) {
        state.export.exportedLessonCount ?: readyTerm?.lessonsForExport(
            conflictChoices = state.conflictChoices,
            onlyPinned = state.export.settings.onlyPinned,
        )?.size ?: 0
    }
    val selectedWeek = weeks.getOrNull(pagerState.targetPage)
    val activeCurrentWeek = remember(weeks, today) { currentWeek(weeks, today) }
    val isBackToCurrentVisible = readyTerm != null &&
        shouldShowBackToCurrentWeek(selectedWeek = selectedWeek, currentWeek = activeCurrentWeek)
    val fabClearance by animateDpAsState(
        targetValue = if (isBackToCurrentVisible) {
            FloatingActionButtonDefaults.MinHeight + FabSpacing
        } else {
            0.dp
        },
        animationSpec = CalmMotion.spring(),
    )

    // 切换到未加载的学期不算刷新，但同样用刷新状态表示加载中。
    val isRefreshing = state.isRefreshing || state.status == TimetableStatus.Loading

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                PageTopAppBar(
                    title = stringResource(Res.string.destination_timetable),
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    subtitle = term?.let { termName(it) }.orEmpty(),
                    navigationIcon = {
                        if (!PlatformCapabilities.isPullToRefreshSupported) {
                            TopBarRefreshButton(isRefreshing = isRefreshing, onRefresh = onRefresh)
                        }
                    },
                    actions = {
                        if (readyTerm != null) {
                            GlassIconButton(onClick = exportCallbacks.onOpenSheet) {
                                BadgedBox(
                                    badge = {
                                        if (state.export.isSyncOutdated) {
                                            Badge(containerColor = MiuixTheme.colorScheme.primary)
                                        }
                                    },
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Share),
                                        contentDescription = stringResource(Res.string.timetable_export_title),
                                        tint = MiuixTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        }
                        if (term != null) {
                            GlassIconButton(
                                onClick = { isTermMenuOpen = !isTermMenuOpen },
                                modifier = Modifier.glassPopupAnchor(
                                    anchor = termMenuAnchor,
                                    cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                    floating = true,
                                ),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Filter),
                                    contentDescription = stringResource(Res.string.timetable_term),
                                    modifier = Modifier.glassPopupAnchorContent(termMenuAnchor),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            val topPadding = innerPadding.calculateTopPadding()
            val weekSwitcherClearance = if (readyTerm == null) {
                0.dp
            } else {
                weekSwitcherHeight - GlassFloatingToolbarDefaults.OutSidePadding.calculateBottomPadding()
            }
            // 周切换条属于被下拉的内容，刷新指示器才会出现在它上方。
            RefreshContainer(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                scrollBehavior = scrollBehavior,
                contentPadding = PaddingValues(top = topPadding),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxHeight()
                            .blurSource(backdrop)
                            .scrollEndHaptic()
                            .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            top = topPadding + weekSwitcherClearance,
                            bottom = bottomPadding + CardSpacing + fabClearance,
                        ),
                        overscrollEffect = null,
                    ) {
                        item(key = "timetable") {
                            if (readyTerm == null) {
                                TimetableStatusMessage(
                                    status = state.status,
                                    onRefresh = onRefresh,
                                    modifier = Modifier.fillParentMaxHeight(),
                                )
                            } else {
                                Card(
                                    modifier = Modifier.padding(
                                        start = CardSpacing,
                                        end = CardSpacing,
                                        top = CardSpacing,
                                    ),
                                ) {
                                    WeekPager(
                                        term = readyTerm,
                                        pagerState = pagerState,
                                        conflictChoices = state.conflictChoices,
                                        onEntriesClick = { stack -> openedStack = stack },
                                        today = today,
                                    )
                                }
                            }
                        }
                    }
                    // 不走 Scaffold 槽位，否则工具栏与悬浮按钮都会再算一次系统栏内边距。
                    if (readyTerm != null && selectedWeek != null) {
                        WeekSwitcher(
                            weeks = weeks,
                            selectedWeek = selectedWeek,
                            onWeekSelect = { week -> weekNavigator.jumpTo(weeks.indexOf(week)) },
                            onOpenPicker = { isWeekPickerOpen = true },
                            backdrop = backdrop,
                            modifier = Modifier
                                .padding(top = topPadding)
                                .onSizeChanged { size -> weekSwitcherHeight = with(density) { size.height.toDp() } },
                        )
                    }
                    AnimatedVisibility(
                        visible = isBackToCurrentVisible,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = FabSpacing, bottom = bottomPadding + FabSpacing),
                        enter = fadeIn(animationSpec = CalmMotion.spring()) +
                            scaleIn(animationSpec = CalmMotion.spring(), initialScale = FabHiddenScale),
                        exit = fadeOut(animationSpec = CalmMotion.spring()) +
                            scaleOut(animationSpec = CalmMotion.spring(), targetScale = FabHiddenScale),
                    ) {
                        FloatingActionButton(
                            onClick = {
                                activeCurrentWeek?.let { week -> weekNavigator.jumpTo(weeks.indexOf(week)) }
                            },
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Reset),
                                contentDescription = stringResource(Res.string.timetable_back_to_current_week),
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
            EntryDetailSheet(
                stack = openedStack,
                conflictChoices = state.conflictChoices,
                onPutInFront = onPutInFront,
                onDismissRequest = { openedStack = null },
                units = term?.units.orEmpty(),
            )
            WeekPickerSheet(
                show = isWeekPickerOpen && readyTerm != null,
                weeks = weeks,
                selectedWeek = selectedWeek,
                currentWeek = activeCurrentWeek,
                onWeekSelect = { week ->
                    isWeekPickerOpen = false
                    weekNavigator.jumpTo(weeks.indexOf(week))
                },
                onDismissRequest = { isWeekPickerOpen = false },
            )
            TimetableExportSheet(
                sheetState = exportSheetState,
                termLabel = term?.let { termName(it) }.orEmpty(),
                lessonCount = exportedLessonCount,
                exportState = state.export,
                callbacks = exportCallbacks,
            )
        }
        if (term != null) {
            TermMenu(
                show = isTermMenuOpen,
                onDismissRequest = { isTermMenuOpen = false },
                anchor = termMenuAnchor,
                terms = state.terms,
                selectedTerm = term,
                backdrop = backdrop,
                onTermSelect = onTermSelect,
            )
        }
    }
}

@Composable
private fun TimetableStatusMessage(
    status: TimetableStatus,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        status.messageRes?.let { message ->
            Text(
                text = stringResource(message),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
        status.actionRes?.let { action ->
            TextButton(
                text = stringResource(action),
                onClick = onRefresh,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** 展示 [pagerState] 所在的那一周。这里禁止滑动，课表上的横向拖动才能交给顶层分页器。 */
@Composable
private fun WeekPager(
    term: TimetableTerm,
    pagerState: PagerState,
    conflictChoices: List<ConflictChoice>,
    onEntriesClick: (EntryStack) -> Unit,
    today: LocalDate,
) {
    // 整个学期共用一个高度，翻周时网格不会伸缩。
    val periodCount = remember(term) { term.periodCount }
    HorizontalPager(
        state = pagerState,
        verticalAlignment = Alignment.Top,
        userScrollEnabled = false,
    ) { page ->
        val week = term.weeks[page]
        Timetable(
            week = week,
            today = today,
            periodCount = periodCount,
            conflictChoices = conflictChoices,
            onEntriesClick = onEntriesClick,
            modifier = Modifier.padding(TimetablePadding),
            units = term.units,
        )
    }
}

@Composable
internal fun termName(term: TimetableTerm): String =
    stringResource(Res.string.timetable_term_name, term.schoolYear, term.number)

@Composable
private fun BoxScope.TermMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassPopupAnchor,
    terms: List<TimetableTerm>,
    selectedTerm: TimetableTerm,
    backdrop: LayerBackdrop?,
    onTermSelect: (TimetableTerm) -> Unit,
) {
    val dateFormatter = rememberLocalizedFormatter(DateWithYearSkeleton)
    val entries = listOf(
        DropdownEntry(
            items = terms.sortedByDescending { it.startDate }.map { term ->
                DropdownItem(
                    text = termName(term),
                    selected = term == selectedTerm,
                    onClick = { onTermSelect(term) },
                    summary = formatDateRange(term.startDate, term.endDate, dateFormatter),
                )
            },
        ),
    )
    GlassIconDropdownMenu(
        show = show,
        onDismissRequest = onDismissRequest,
        anchor = anchor,
        anchorContent = {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Filter),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onBackground,
            )
        },
        entries = entries,
        backdrop = backdrop,
    )
}

/** 驱动周课表翻页：新跳转会取消未完成的动画，跨多周时先跳到邻页再滑入目标周。 */
@Stable
private class WeekNavigator(
    private val pagerState: PagerState,
    private val scope: CoroutineScope,
) {
    private var jumpJob: Job? = null

    fun jumpTo(targetPage: Int) {
        if (targetPage !in 0 until pagerState.pageCount) return
        jumpJob?.cancel()
        if (pagerState.targetPage == targetPage && pagerState.settledPage == targetPage) return
        jumpJob = scope.launch {
            intermediateWeekPageForJump(
                currentPage = pagerState.currentPage,
                targetPage = targetPage,
            )?.let { adjacentPage -> pagerState.scrollToPage(adjacentPage) }
            pagerState.springAnimateToPage(targetPage)
        }
    }
}

@Composable
private fun WeekSwitcher(
    weeks: List<TimetableWeek>,
    selectedWeek: TimetableWeek,
    onWeekSelect: (TimetableWeek) -> Unit,
    onOpenPicker: () -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = weeks.indexOf(selectedWeek)
    val dateFormatter = rememberLocalizedFormatter(DateSkeleton)
    GlassFloatingToolbar(backdrop = backdrop, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(WeekToolbarInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekStepButton(
                icon = MiuixIcons.Symbol.ChevronBackward,
                contentDescription = stringResource(Res.string.timetable_previous_week),
                targetWeek = weeks.getOrNull(selectedIndex - 1),
                onWeekSelect = onWeekSelect,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable(
                        onClickLabel = stringResource(Res.string.timetable_select_week),
                        role = Role.Button,
                        onClick = onOpenPicker,
                    )
                    .padding(horizontal = WeekCenterHorizontalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(Res.string.timetable_week_number, selectedWeek.number),
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                )
                Text(
                    text = formatDateRange(selectedWeek.dates.first(), selectedWeek.dates.last(), dateFormatter),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            WeekStepButton(
                icon = MiuixIcons.Symbol.ChevronForward,
                contentDescription = stringResource(Res.string.timetable_next_week),
                targetWeek = weeks.getOrNull(selectedIndex + 1),
                onWeekSelect = onWeekSelect,
            )
        }
    }
}

@Composable
private fun WeekStepButton(
    icon: VariableSymbol,
    contentDescription: String,
    targetWeek: TimetableWeek?,
    onWeekSelect: (TimetableWeek) -> Unit,
) {
    IconButton(
        onClick = { targetWeek?.let(onWeekSelect) },
        enabled = targetWeek != null,
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = contentDescription,
            tint = if (targetWeek != null) {
                MiuixTheme.colorScheme.onSurfaceContainer
            } else {
                MiuixTheme.colorScheme.disabledOnSecondaryVariant
            },
        )
    }
}

private fun formatDateRange(start: LocalDate, end: LocalDate, formatter: LocalizedFormatter): String =
    "${formatter.format(start)} – ${formatter.format(end)}"

private val TimetableStatus.messageRes: StringResource?
    get() = when (this) {
        TimetableStatus.Ready -> null
        TimetableStatus.NoLessons -> Res.string.timetable_no_lessons
        TimetableStatus.Loading -> Res.string.timetable_loading
        TimetableStatus.Failed -> Res.string.timetable_load_failed
        TimetableStatus.NotFetched -> Res.string.timetable_not_fetched
    }

private val TimetableStatus.actionRes: StringResource?
    get() = when (this) {
        TimetableStatus.Failed -> Res.string.timetable_retry
        TimetableStatus.NotFetched -> Res.string.timetable_fetch
        TimetableStatus.Ready, TimetableStatus.NoLessons, TimetableStatus.Loading -> null
    }

private fun currentWeek(weeks: List<TimetableWeek>, today: LocalDate): TimetableWeek? =
    weeks.find { today in it.dates }

private fun previewEntry(date: LocalDate, startPeriod: Int, title: String, location: String?, periodSpan: Int = 1) =
    TimetableEntry(
        // 预览里每门课的标题都不同，正好用来区分教学班。
        classId = title.hashCode().toLong(),
        day = date.dayOfWeek,
        date = date,
        startPeriod = startPeriod,
        startTime = LocalTime.parse("08:00"),
        endTime = LocalTime.parse("09:40"),
        title = title,
        teacher = "Sample Teacher",
        location = location,
        periodSpan = periodSpan,
    )

private fun previewTerm(id: String, number: String, firstMonday: LocalDate): TimetableTerm {
    val weeks = List(8) { index ->
        val monday = firstMonday.plus(index, DateTimeUnit.WEEK)
        val dates = List(7) { monday.plus(it, DateTimeUnit.DAY) }
        TimetableWeek(
            number = index + 1,
            dates = dates,
            entries = listOf(
                previewEntry(dates[0], startPeriod = 1, title = "Sample A", location = "R101", periodSpan = 2),
                previewEntry(
                    dates[1],
                    startPeriod = 3,
                    title = "Conflict A",
                    location = "R201",
                    periodSpan = 2,
                ),
                previewEntry(
                    dates[1],
                    startPeriod = 3,
                    title = "Conflict B",
                    location = "R202",
                    periodSpan = 2,
                ),
                previewEntry(dates[2], startPeriod = 1, title = "Lab", location = "B402", periodSpan = 4),
                previewEntry(
                    dates[2],
                    startPeriod = 3,
                    title = "Elective",
                    location = "R105",
                    periodSpan = 2,
                ),
                previewEntry(dates[3], startPeriod = 5, title = "Dense 1", location = "R301", periodSpan = 2),
                previewEntry(dates[3], startPeriod = 5, title = "Dense 2", location = "R302", periodSpan = 2),
                previewEntry(dates[3], startPeriod = 5, title = "Dense 3", location = "R303", periodSpan = 2),
                previewEntry(dates[4], startPeriod = 6, title = "Sample C", location = null, periodSpan = 3),
            ),
        )
    }
    return TimetableTerm(
        id = id,
        schoolYear = "2026-2027",
        number = number,
        startDate = weeks.first().dates.first(),
        endDate = weeks.last().dates.last(),
        weeks = weeks,
        isLoaded = true,
    )
}

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun TimetablePagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        val currentTerm = previewTerm("t3", "1", LocalDate(2026, 10, 5))
        TimetablePage(
            state = TimetableState(
                today = LocalDate(2026, 10, 30),
                terms = listOf(currentTerm, previewTerm("t4", "2", LocalDate(2026, 12, 7))),
                term = currentTerm,
                status = TimetableStatus.Ready,
            ),
            onRefresh = {},
            onTermSelect = {},
            onPutInFront = { _, _ -> },
            bottomPadding = 0.dp,
        )
    }
}
