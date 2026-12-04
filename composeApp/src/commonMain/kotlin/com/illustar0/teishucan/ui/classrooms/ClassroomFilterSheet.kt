package com.illustar0.teishucan.ui.classrooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.ClassroomBuildingEditorDraft
import com.illustar0.teishucan.domain.ClassroomBuildingLayout
import com.illustar0.teishucan.domain.ClassroomCatalogData
import com.illustar0.teishucan.domain.ClassroomFilter
import com.illustar0.teishucan.domain.ClassroomTimeFilter
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.commitBuildingEditorDraft
import com.illustar0.teishucan.domain.effectiveUnits
import com.illustar0.teishucan.domain.groupScheduleUnitsByDayPart
import com.illustar0.teishucan.domain.resetBuildingSelection
import com.illustar0.teishucan.domain.resolveBuildingsForCampus
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.classrooms_building_editor_title
import com.illustar0.teishucan.resources.classrooms_building_menu_edit
import com.illustar0.teishucan.resources.classrooms_building_menu_reset
import com.illustar0.teishucan.resources.classrooms_building_reset_confirm_action
import com.illustar0.teishucan.resources.classrooms_building_reset_confirm_summary
import com.illustar0.teishucan.resources.classrooms_building_reset_confirm_title
import com.illustar0.teishucan.resources.classrooms_empty_all_buildings_hidden
import com.illustar0.teishucan.resources.classrooms_filter_all
import com.illustar0.teishucan.resources.classrooms_filter_apply
import com.illustar0.teishucan.resources.classrooms_filter_building
import com.illustar0.teishucan.resources.classrooms_filter_campus
import com.illustar0.teishucan.resources.classrooms_filter_floor
import com.illustar0.teishucan.resources.classrooms_filter_max_seats
import com.illustar0.teishucan.resources.classrooms_filter_min_seats
import com.illustar0.teishucan.resources.classrooms_filter_more_actions
import com.illustar0.teishucan.resources.classrooms_filter_only_available
import com.illustar0.teishucan.resources.classrooms_filter_only_available_summary
import com.illustar0.teishucan.resources.classrooms_filter_periods
import com.illustar0.teishucan.resources.classrooms_filter_reset
import com.illustar0.teishucan.resources.classrooms_filter_room_type
import com.illustar0.teishucan.resources.classrooms_filter_seats
import com.illustar0.teishucan.resources.classrooms_filter_seats_invalid
import com.illustar0.teishucan.resources.classrooms_filter_title
import com.illustar0.teishucan.resources.classrooms_floor_label
import com.illustar0.teishucan.resources.classrooms_period_short
import com.illustar0.teishucan.resources.classrooms_status_all_day_free
import com.illustar0.teishucan.resources.classrooms_time_custom_periods
import com.illustar0.teishucan.resources.classrooms_time_now
import com.illustar0.teishucan.resources.dialog_cancel
import com.illustar0.teishucan.resources.electricity_meter_close
import com.illustar0.teishucan.resources.ic_more_horizontal
import com.illustar0.teishucan.ui.component.DestructiveConfirmDialog
import com.illustar0.teishucan.ui.component.SheetActionButton
import com.illustar0.teishucan.ui.component.positiveIntInput
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.component.sheetContentMaxHeight
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.CardSpacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val MaxSeatDigits = 4
private val SeatCountInput = positiveIntInput(maxDigits = MaxSeatDigits)

private enum class ClassroomFilterMenuAction(val labelRes: StringResource) {
    EditBuildings(Res.string.classrooms_building_menu_edit),
    ResetBuildings(Res.string.classrooms_building_menu_reset),
}

internal fun classroomFilterMenuOptionResources(): List<StringResource> =
    ClassroomFilterMenuAction.entries.map(ClassroomFilterMenuAction::labelRes)

/** 教室筛选弹层：编辑期间修改内部草稿，点击底部“应用”或“重置”时才真正提交；右上角“⋯”管理教学楼选区。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassroomFilterSheet(
    show: Boolean,
    filter: ClassroomFilter,
    catalog: ClassroomCatalogData?,
    buildingLayout: ClassroomBuildingLayout,
    isToday: Boolean,
    onApply: (ClassroomFilter) -> Unit,
    onSaveBuildingLayout: (ClassroomBuildingLayout, Set<Long>) -> Unit,
    onResetBuildingLayout: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val currentFilter by rememberUpdatedState(filter)
    var draft by remember { mutableStateOf(filter) }
    val minSeatsState = remember { TextFieldState(filter.minSeats?.toString().orEmpty()) }
    val maxSeatsState = remember { TextFieldState(filter.maxSeats?.toString().orEmpty()) }
    var editorDraft by remember { mutableStateOf<ClassroomBuildingEditorDraft?>(null) }
    var isDraggingBuilding by remember { mutableStateOf(false) }
    var isResetConfirmVisible by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) {
            draft = currentFilter
            minSeatsState.setTextAndPlaceCursorAtEnd(currentFilter.minSeats?.toString().orEmpty())
            maxSeatsState.setTextAndPlaceCursorAtEnd(currentFilter.maxSeats?.toString().orEmpty())
            editorDraft = null
            isDraggingBuilding = false
            isResetConfirmVisible = false
        }
    }

    val minSeats = minSeatsState.text.toString().toIntOrNull()?.takeIf { it > 0 }
    val maxSeats = maxSeatsState.text.toString().toIntOrNull()?.takeIf { it > 0 }
    val isSeatsRangeInvalid = minSeats != null && maxSeats != null && minSeats > maxSeats

    val resolvedBuildings = remember(catalog, draft.campusId, buildingLayout) {
        resolveBuildingsForCampus(
            catalog = catalog,
            campusId = draft.campusId,
            layout = buildingLayout,
        )
    }

    val cancelBuildingEdit: () -> Unit = {
        editorDraft = null
        isDraggingBuilding = false
    }

    val saveBuildingEdit: () -> Unit = {
        val activeEditor = editorDraft
        if (activeEditor != null) {
            val committed = commitBuildingEditorDraft(
                editorDraft = activeEditor,
                existingLayout = buildingLayout,
                catalog = catalog,
                draftFilter = draft,
                appliedFilter = filter,
            )
            draft = committed.draftFilter
            onSaveBuildingLayout(committed.layout, committed.uncheckedBuildingIds)
        }
        editorDraft = null
        isDraggingBuilding = false
    }

    OverlayBottomSheet(
        show = show,
        title = stringResource(Res.string.classrooms_filter_title),
        startAction = {
            SheetActionButton(
                icon = MiuixIcons.Close,
                contentDescription = stringResource(Res.string.electricity_meter_close),
                onClick = onDismissRequest,
            )
        },
        endAction = {
            ClassroomFilterMoreMenu(
                onEditBuildings = {
                    editorDraft = ClassroomBuildingEditorDraft.create(catalog, draft.campusId, buildingLayout)
                },
                onResetBuildings = {
                    isResetConfirmVisible = true
                },
            )
        },
        onDismissRequest = onDismissRequest,
        onDismissFinished = {
            draft = currentFilter
            editorDraft = null
            isDraggingBuilding = false
            isResetConfirmVisible = false
        },
    ) {
        Column(
            modifier = Modifier
                .sheetContentMaxHeight()
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = ClassroomBrowserDefaults.SheetBottomSpacing),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .scrollEndHaptic()
                    .overScrollVertical(),
                overscrollEffect = null,
            ) {
                        item(key = "only-available") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer),
                            ) {
                                SwitchPreference(
                                    title = stringResource(Res.string.classrooms_filter_only_available),
                                    summary = stringResource(Res.string.classrooms_filter_only_available_summary),
                                    checked = draft.onlyAvailable,
                                    onCheckedChange = { draft = draft.copy(onlyAvailable = it) },
                                )
                            }
                        }

                        item(key = "periods") {
                            FilterSectionCard(titleRes = Res.string.classrooms_filter_periods) {
                                PeriodFilterSelector(
                                    timeFilter = draft.timeFilter,
                                    isToday = isToday,
                                    units = catalog.effectiveUnits,
                                    onTimeFilterChange = { draft = draft.copy(timeFilter = it) },
                                )
                            }
                        }

                        if (!catalog?.campuses.isNullOrEmpty()) {
                            item(key = "campuses") {
                                FilterSectionCard(titleRes = Res.string.classrooms_filter_campus) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .selectableGroup(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            ClassroomBrowserDefaults.ChipSpacing,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(
                                            ClassroomBrowserDefaults.ChipSpacing,
                                        ),
                                    ) {
                                        FilterChip(
                                            label = stringResource(Res.string.classrooms_filter_all),
                                            selected = draft.campusId == null,
                                            selectionMode = ChipSelectionMode.SingleSelect,
                                            onClick = { draft = draft.copy(campusId = null) },
                                        )
                                        catalog.campuses.forEach { campus ->
                                            val isSelected = draft.campusId == campus.id
                                            FilterChip(
                                                label = campus.name,
                                                selected = isSelected,
                                                selectionMode = ChipSelectionMode.SingleSelect,
                                                onClick = {
                                                    val nextCampus = if (isSelected) null else campus.id
                                                    val validBuildingIds = if (nextCampus == null) {
                                                        draft.buildingIds - buildingLayout.hiddenIds
                                                    } else {
                                                        val campusVisibleBuildings = catalog.buildings
                                                            .filter {
                                                                it.campusId == nextCampus &&
                                                                    it.id !in buildingLayout.hiddenIds
                                                            }
                                                            .map { it.id }
                                                            .toSet()
                                                        draft.buildingIds.intersect(campusVisibleBuildings)
                                                    }
                                                    draft = draft.copy(
                                                        campusId = nextCampus,
                                                        buildingIds = validBuildingIds,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (resolvedBuildings.visible.isNotEmpty() || resolvedBuildings.hidden.isNotEmpty()) {
                            item(key = "buildings") {
                                FilterSectionCard(titleRes = Res.string.classrooms_filter_building) {
                                    if (resolvedBuildings.visible.isEmpty()) {
                                        Text(
                                            text = stringResource(Res.string.classrooms_empty_all_buildings_hidden),
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    } else {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(
                                                ClassroomBrowserDefaults.ChipSpacing,
                                            ),
                                            verticalArrangement = Arrangement.spacedBy(
                                                ClassroomBrowserDefaults.ChipSpacing,
                                            ),
                                        ) {
                                            resolvedBuildings.visible.forEach { building ->
                                                val isSelected = building.id in draft.buildingIds
                                                FilterChip(
                                                    label = building.name,
                                                    selected = isSelected,
                                                    selectionMode = ChipSelectionMode.Toggle,
                                                    onClick = {
                                                        val next = if (isSelected) {
                                                            draft.buildingIds - building.id
                                                        } else {
                                                            draft.buildingIds + building.id
                                                        }
                                                        draft = draft.copy(buildingIds = next)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!catalog?.roomTypes.isNullOrEmpty()) {
                            item(key = "room-types") {
                                FilterSectionCard(titleRes = Res.string.classrooms_filter_room_type) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            ClassroomBrowserDefaults.ChipSpacing,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(
                                            ClassroomBrowserDefaults.ChipSpacing,
                                        ),
                                    ) {
                                        catalog.roomTypes.forEach { roomType ->
                                            val isSelected = roomType.id in draft.roomTypeIds
                                            FilterChip(
                                                label = roomType.name,
                                                selected = isSelected,
                                                selectionMode = ChipSelectionMode.Toggle,
                                                onClick = {
                                                    val next = if (isSelected) {
                                                        draft.roomTypeIds - roomType.id
                                                    } else {
                                                        draft.roomTypeIds + roomType.id
                                                    }
                                                    draft = draft.copy(roomTypeIds = next)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!catalog?.floors.isNullOrEmpty()) {
                            item(key = "floors") {
                                FilterSectionCard(titleRes = Res.string.classrooms_filter_floor) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            ClassroomBrowserDefaults.ChipSpacing,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(
                                            ClassroomBrowserDefaults.ChipSpacing,
                                        ),
                                    ) {
                                        catalog.floors.forEach { floor ->
                                            val isSelected = floor in draft.floors
                                            FilterChip(
                                                label = stringResource(Res.string.classrooms_floor_label, floor),
                                                selected = isSelected,
                                                selectionMode = ChipSelectionMode.Toggle,
                                                onClick = {
                                                    val next = if (isSelected) {
                                                        draft.floors - floor
                                                    } else {
                                                        draft.floors + floor
                                                    }
                                                    draft = draft.copy(floors = next)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "seats") {
                            FilterSectionCard(titleRes = Res.string.classrooms_filter_seats) {
                                SeatsRangeFields(
                                    minSeatsState = minSeatsState,
                                    maxSeatsState = maxSeatsState,
                                    isRangeInvalid = isSeatsRangeInvalid,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = ClassroomBrowserDefaults.SheetSectionSpacing),
                        horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
                    ) {
                        TextButton(
                            text = stringResource(Res.string.classrooms_filter_reset),
                            onClick = { onApply(ClassroomFilter()) },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = stringResource(Res.string.classrooms_filter_apply),
                            onClick = { onApply(draft.copy(minSeats = minSeats, maxSeats = maxSeats)) },
                            modifier = Modifier.weight(1f),
                            enabled = !isSeatsRangeInvalid,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
        }
    }

    val shownEditor = rememberShownContent(editorDraft)
    val displayedEditor = shownEditor.value
    if (displayedEditor != null) {
        OverlayBottomSheet(
            show = show && editorDraft != null,
            title = stringResource(Res.string.classrooms_building_editor_title),
            startAction = {
                SheetActionButton(
                    icon = MiuixIcons.Back,
                    contentDescription = stringResource(Res.string.dialog_cancel),
                    onClick = cancelBuildingEdit,
                )
            },
            onDismissRequest = cancelBuildingEdit,
            onDismissFinished = {
                isDraggingBuilding = false
                shownEditor.release()
            },
            enableNestedScroll = !isDraggingBuilding,
        ) {
            ClassroomBuildingEditorContent(
                draft = displayedEditor,
                catalog = catalog,
                campusId = draft.campusId,
                onMoveVisible = { from, to ->
                    editorDraft = editorDraft?.moveVisible(from, to)
                },
                onHideBuilding = { buildingId ->
                    editorDraft = editorDraft?.hide(buildingId)
                },
                onRestoreBuilding = { buildingId ->
                    editorDraft = editorDraft?.restore(buildingId)
                },
                onDraggingChange = { dragging ->
                    isDraggingBuilding = dragging
                },
                onCancel = cancelBuildingEdit,
                onSave = saveBuildingEdit,
                modifier = Modifier
                    .sheetContentMaxHeight()
                    .navigationBarsPadding()
                    .padding(bottom = ClassroomBrowserDefaults.SheetBottomSpacing),
            )
        }
    }

    DestructiveConfirmDialog(
        show = show && isResetConfirmVisible,
        title = stringResource(Res.string.classrooms_building_reset_confirm_title),
        summary = stringResource(Res.string.classrooms_building_reset_confirm_summary),
        confirmText = stringResource(Res.string.classrooms_building_reset_confirm_action),
        onConfirm = {
            val resetResult = resetBuildingSelection(draftFilter = draft, appliedFilter = filter)
            draft = resetResult.draftFilter
            onResetBuildingLayout()
        },
        onDismissRequest = { isResetConfirmVisible = false },
    )
}

@Composable
private fun ClassroomFilterMoreMenu(
    onEditBuildings: () -> Unit,
    onResetBuildings: () -> Unit,
) {
    val actions = remember { ClassroomFilterMenuAction.entries }
    OverlayIconDropdownMenu(
        entry = DropdownEntry(
            items = actions.map { action ->
                DropdownItem(
                    text = stringResource(action.labelRes),
                    onClick = when (action) {
                        ClassroomFilterMenuAction.EditBuildings -> onEditBuildings
                        ClassroomFilterMenuAction.ResetBuildings -> onResetBuildings
                    },
                )
            },
        ),
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_more_horizontal),
            contentDescription = stringResource(Res.string.classrooms_filter_more_actions),
            tint = MiuixTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun FilterSectionCard(
    titleRes: StringResource,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SmallTitle(
            text = stringResource(titleRes),
            modifier = Modifier.padding(top = ClassroomBrowserDefaults.SheetSectionSpacing),
            insideMargin = ClassroomBrowserDefaults.SheetTitleMargin,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer),
            insideMargin = ClassroomBrowserDefaults.SheetCardInsideMargin,
        ) {
            content()
        }
    }
}

private enum class TimeFilterTab(val labelRes: StringResource) {
    AllDay(Res.string.classrooms_status_all_day_free),
    Now(Res.string.classrooms_time_now),
    CustomPeriods(Res.string.classrooms_time_custom_periods),
}

private const val DimmedGridAlpha = 0.45f
private val PeriodPickVerticalPadding = 8.dp
private val DayPartButtonHorizontalPadding = 4.dp

@Composable
private fun PeriodFilterSelector(
    timeFilter: ClassroomTimeFilter,
    isToday: Boolean,
    units: List<ScheduleUnit>,
    onTimeFilterChange: (ClassroomTimeFilter) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val dayPartGroups = remember(units) { groupScheduleUnitsByDayPart(units) }
    val selectedPeriods = (timeFilter as? ClassroomTimeFilter.Periods)?.periods.orEmpty()
    val isCustomPeriods = timeFilter is ClassroomTimeFilter.Periods && selectedPeriods.isNotEmpty()
    var rememberedCustomPeriods by remember(units) {
        mutableStateOf(selectedPeriods.ifEmpty { dayPartGroups.first().unitIndices })
    }
    if (selectedPeriods.isNotEmpty()) {
        rememberedCustomPeriods = selectedPeriods
    }
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnTimeFilterChange by rememberUpdatedState(onTimeFilterChange)

    val tabs = if (isToday) {
        TimeFilterTab.entries
    } else {
        listOf(TimeFilterTab.AllDay, TimeFilterTab.CustomPeriods)
    }
    val activeTab = when {
        isToday && timeFilter == ClassroomTimeFilter.Now -> TimeFilterTab.Now
        isCustomPeriods -> TimeFilterTab.CustomPeriods
        else -> TimeFilterTab.AllDay
    }
    val selectedTabIndex = tabs.indexOf(activeTab).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(ClassroomBrowserDefaults.SheetSectionSpacing)) {
        TabRowWithContour(
            tabs = tabs.map { tab -> stringResource(tab.labelRes) },
            selectedTabIndex = selectedTabIndex,
            onTabSelected = { index ->
                val chosenTab = tabs.getOrNull(index) ?: return@TabRowWithContour
                hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                val nextFilter = when (chosenTab) {
                    TimeFilterTab.AllDay -> ClassroomTimeFilter.Periods()
                    TimeFilterTab.Now -> ClassroomTimeFilter.Now
                    TimeFilterTab.CustomPeriods -> ClassroomTimeFilter.Periods(rememberedCustomPeriods)
                }
                currentOnTimeFilterChange(nextFilter)
            },
            colors = TabRowDefaults.tabRowColors(
                backgroundColor = scheme.surfaceContainer,
                contentColor = scheme.onSurfaceVariantSummary,
                selectedBackgroundColor = scheme.tertiaryContainer,
                selectedContentColor = scheme.onTertiaryContainer,
            ),
        )

        ScheduleUnitGrid(
            dayPartGroups = dayPartGroups,
            dayPartLabel = { dayPartGroup ->
                val isDayPartAllPicked = isCustomPeriods && dayPartGroup.unitIndices.all { it in selectedPeriods }
                Box(
                    modifier = Modifier
                        .width(ClassroomBrowserDefaults.DayPartLabelWidth)
                        .squircleClip(ClassroomBrowserDefaults.PeriodGridCellCornerRadius)
                        .toggleable(
                            value = isDayPartAllPicked,
                            role = Role.Checkbox,
                            onValueChange = {
                                val feedback = if (isDayPartAllPicked) {
                                    HapticFeedbackType.ToggleOff
                                } else {
                                    HapticFeedbackType.ToggleOn
                                }
                                hapticFeedback.performHapticFeedback(feedback)
                                val base = if (isCustomPeriods) selectedPeriods else emptySet()
                                val next = if (isDayPartAllPicked) {
                                    base - dayPartGroup.unitIndices
                                } else {
                                    base + dayPartGroup.unitIndices
                                }
                                currentOnTimeFilterChange(ClassroomTimeFilter.Periods(next))
                            },
                        )
                        .padding(
                            vertical = PeriodPickVerticalPadding,
                            horizontal = DayPartButtonHorizontalPadding,
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(dayPartGroup.dayPart.labelRes),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDayPartAllPicked) scheme.primary else scheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
            },
            modifier = Modifier.alpha(if (isCustomPeriods) 1f else DimmedGridAlpha),
        ) { unit ->
            val periodNumber = unit.index
            val isPicked = isCustomPeriods && periodNumber in selectedPeriods
            Box(
                modifier = Modifier
                    .weight(1f)
                    .squircleSurface(
                        color = ClassroomBrowserDefaults.chipContainerColor(isPicked),
                        cornerRadius = ClassroomBrowserDefaults.PeriodGridCellCornerRadius,
                    )
                    .toggleable(
                        value = isPicked,
                        role = Role.Checkbox,
                        onValueChange = {
                            hapticFeedback.performHapticFeedback(
                                if (isPicked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                            )
                            val base = if (isCustomPeriods) selectedPeriods else emptySet()
                            val next = if (isPicked) base - periodNumber else base + periodNumber
                            currentOnTimeFilterChange(ClassroomTimeFilter.Periods(next))
                        },
                    )
                    .padding(vertical = PeriodPickVerticalPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.classrooms_period_short, unit.label),
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                    color = ClassroomBrowserDefaults.chipContentColor(isPicked),
                    maxLines = 1,
                )
            }
        }
    }
}

private enum class ChipSelectionMode {
    Toggle,
    SingleSelect,
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    selectionMode: ChipSelectionMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentSelected by rememberUpdatedState(selected)

    val interactiveModifier = when (selectionMode) {
        ChipSelectionMode.Toggle -> Modifier.toggleable(
            value = selected,
            role = Role.Checkbox,
            onValueChange = {
                hapticFeedback.performHapticFeedback(
                    if (currentSelected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                )
                currentOnClick()
            },
        )

        ChipSelectionMode.SingleSelect -> Modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = {
                hapticFeedback.performHapticFeedback(
                    if (currentSelected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                )
                currentOnClick()
            },
        )
    }

    Row(
        modifier = modifier
            .squircleSurface(
                color = ClassroomBrowserDefaults.chipContainerColor(selected),
                cornerRadius = ClassroomBrowserDefaults.ChipCornerRadius,
            )
            .then(interactiveModifier)
            .padding(
                horizontal = ClassroomBrowserDefaults.ChipHorizontalPadding,
                vertical = ClassroomBrowserDefaults.ChipVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = ClassroomBrowserDefaults.chipContentColor(selected),
            maxLines = 1,
        )
    }
}

private val NestedFieldCornerInset = 4.dp

/** 卡片内嵌输入框的圆角（12 dp），比外层 16 dp 卡片略收小以区分内外层级。 */
private val NestedFieldCornerRadius = (CardDefaults.CornerRadius - NestedFieldCornerInset).coerceAtLeast(0.dp)
private val SeatsErrorTopPadding = 8.dp

@Composable
private fun SeatsRangeFields(
    minSeatsState: TextFieldState,
    maxSeatsState: TextFieldState,
    isRangeInvalid: Boolean,
) {
    val errorColor = MiuixTheme.colorScheme.error
    val containerColor = MiuixTheme.colorScheme.surfaceContainer
    val fieldColors = if (isRangeInvalid) {
        TextFieldDefaults.textFieldColors(
            backgroundColor = containerColor,
            labelColor = errorColor,
            borderColor = errorColor,
        )
    } else {
        TextFieldDefaults.textFieldColors(backgroundColor = containerColor)
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CardSpacing),
        ) {
            TextField(
                state = minSeatsState,
                modifier = Modifier.weight(1f),
                inputTransformation = SeatCountInput,
                label = stringResource(Res.string.classrooms_filter_min_seats),
                colors = fieldColors,
                cornerRadius = NestedFieldCornerRadius,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            TextField(
                state = maxSeatsState,
                modifier = Modifier.weight(1f),
                inputTransformation = SeatCountInput,
                label = stringResource(Res.string.classrooms_filter_max_seats),
                colors = fieldColors,
                cornerRadius = NestedFieldCornerRadius,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
        }
        if (isRangeInvalid) {
            Text(
                text = stringResource(Res.string.classrooms_filter_seats_invalid),
                modifier = Modifier.padding(
                    start = TextFieldDefaults.InsideMargin.width,
                    end = TextFieldDefaults.InsideMargin.width,
                    top = SeatsErrorTopPadding,
                ),
                style = MiuixTheme.textStyles.footnote1,
                color = errorColor,
            )
        }
    }
}
