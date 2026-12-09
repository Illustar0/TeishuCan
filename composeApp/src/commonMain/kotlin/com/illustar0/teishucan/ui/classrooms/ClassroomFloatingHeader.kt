package com.illustar0.teishucan.ui.classrooms

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.ClassroomCatalogData
import com.illustar0.teishucan.domain.ClassroomFilter
import com.illustar0.teishucan.domain.ClassroomTimeFilter
import com.illustar0.teishucan.domain.ScheduleUnit
import com.illustar0.teishucan.domain.contiguousPeriodEndpoints
import com.illustar0.teishucan.domain.effectiveUnits
import com.illustar0.teishucan.domain.groupScheduleUnitsByDayPart
import com.illustar0.teishucan.domain.labelOf
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.calendar_date_display
import com.illustar0.teishucan.resources.calendar_select_date
import com.illustar0.teishucan.resources.calendar_today
import com.illustar0.teishucan.resources.classrooms_date_day_after_tomorrow
import com.illustar0.teishucan.resources.classrooms_date_tomorrow
import com.illustar0.teishucan.resources.classrooms_date_year
import com.illustar0.teishucan.resources.classrooms_date_yesterday
import com.illustar0.teishucan.resources.classrooms_filter_buildings_count
import com.illustar0.teishucan.resources.classrooms_filter_floors_count
import com.illustar0.teishucan.resources.classrooms_filter_only_available
import com.illustar0.teishucan.resources.classrooms_filter_remove
import com.illustar0.teishucan.resources.classrooms_filter_room_types_count
import com.illustar0.teishucan.resources.classrooms_filter_seats_max_only
import com.illustar0.teishucan.resources.classrooms_filter_seats_min_only
import com.illustar0.teishucan.resources.classrooms_filter_seats_range
import com.illustar0.teishucan.resources.classrooms_floor_label
import com.illustar0.teishucan.resources.classrooms_next_day
import com.illustar0.teishucan.resources.classrooms_period_list
import com.illustar0.teishucan.resources.classrooms_period_range
import com.illustar0.teishucan.resources.classrooms_period_short
import com.illustar0.teishucan.resources.classrooms_previous_day
import com.illustar0.teishucan.resources.classrooms_status_all_day_free
import com.illustar0.teishucan.resources.classrooms_time_daypart_range
import com.illustar0.teishucan.resources.classrooms_time_daypart_single
import com.illustar0.teishucan.resources.classrooms_time_full_day
import com.illustar0.teishucan.ui.component.DayNameStyle
import com.illustar0.teishucan.ui.component.localizedDayName
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbarDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 教室列表顶部的悬浮栏：上面是日期切换胶囊，下面是当前生效的筛选胶囊行。
 * 直接采样列表的 [backdrop]，不走 `Scaffold.floatingToolbar`，免得重复叠一层状态栏内边距。
 */
@Composable
internal fun ClassroomFloatingHeader(
    selectedDate: LocalDate,
    today: LocalDate,
    rawFilter: ClassroomFilter,
    catalog: ClassroomCatalogData?,
    backdrop: LayerBackdrop?,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onFilterChange: (ClassroomFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isToday = selectedDate == today
    val displayedFilter = rawFilter.effectiveFor(isToday)

    Column(modifier = modifier.fillMaxWidth()) {
        ClassroomDateToolbar(
            selectedDate = selectedDate,
            today = today,
            backdrop = backdrop,
            canGoPrevious = canGoPrevious,
            canGoNext = canGoNext,
            onPreviousDay = onPreviousDay,
            onNextDay = onNextDay,
            onOpenPicker = onOpenDatePicker,
        )
        AnimatedVisibility(
            visible = displayedFilter.hasAnyActiveFilter(isToday),
            enter = fadeIn() + expandVertically(clip = false),
            exit = fadeOut() + shrinkVertically(clip = false),
        ) {
            FloatingActiveFilterChipsRow(
                displayedFilter = displayedFilter,
                rawFilter = rawFilter,
                isToday = isToday,
                catalog = catalog,
                backdrop = backdrop,
                onFilterChange = onFilterChange,
            )
        }
    }
}

private const val YesterdayOffsetDays = -1
private const val TodayOffsetDays = 0
private const val TomorrowOffsetDays = 1
private const val DayAfterTomorrowOffsetDays = 2
private val DateToolbarInnerPadding = 4.dp
private val DateCenterHorizontalPadding = 8.dp

@Composable
private fun ClassroomDateToolbar(
    selectedDate: LocalDate,
    today: LocalDate,
    backdrop: LayerBackdrop?,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenPicker: () -> Unit,
) {
    val dayOfWeekText = localizedDayName(selectedDate.dayOfWeek, DayNameStyle.Short)
    val primaryText = stringResource(
        Res.string.calendar_date_display,
        selectedDate.month.number,
        selectedDate.day,
        dayOfWeekText,
    )
    val secondaryText = when (today.daysUntil(selectedDate)) {
        TodayOffsetDays -> stringResource(Res.string.calendar_today)
        TomorrowOffsetDays -> stringResource(Res.string.classrooms_date_tomorrow)
        YesterdayOffsetDays -> stringResource(Res.string.classrooms_date_yesterday)
        DayAfterTomorrowOffsetDays -> stringResource(Res.string.classrooms_date_day_after_tomorrow)
        else -> stringResource(Res.string.classrooms_date_year, selectedDate.year)
    }
    val activeIconColor = MiuixTheme.colorScheme.onSurfaceContainer
    val disabledIconColor = MiuixTheme.colorScheme.disabledOnSecondaryVariant

    GlassFloatingToolbar(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DateToolbarInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPreviousDay, enabled = canGoPrevious) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                    contentDescription = stringResource(Res.string.classrooms_previous_day),
                    tint = if (canGoPrevious) activeIconColor else disabledIconColor,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable(
                        onClickLabel = stringResource(Res.string.calendar_select_date),
                        role = Role.Button,
                        onClick = onOpenPicker,
                    )
                    .padding(horizontal = DateCenterHorizontalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = primaryText,
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = secondaryText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onNextDay, enabled = canGoNext) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = stringResource(Res.string.classrooms_next_day),
                    tint = if (canGoNext) activeIconColor else disabledIconColor,
                )
            }
        }
    }
}

private val FloatingChipsBottomPadding = 8.dp
private val FloatingChipShadowBleed = 20.dp

@Composable
private fun FloatingActiveFilterChipsRow(
    displayedFilter: ClassroomFilter,
    rawFilter: ClassroomFilter,
    isToday: Boolean,
    catalog: ClassroomCatalogData?,
    backdrop: LayerBackdrop?,
    onFilterChange: (ClassroomFilter) -> Unit,
) {
    val selectedCampusName = remember(displayedFilter.campusId, catalog) {
        displayedFilter.campusId?.let { id -> catalog?.campuses?.find { it.id == id }?.name }
    }
    val selectedBuildingLabel = remember(displayedFilter.buildingIds, catalog) {
        displayedFilter.buildingIds.singleOrNull()?.let { id -> catalog?.buildings?.find { it.id == id }?.name }
    }
    val selectedRoomTypeLabel = remember(displayedFilter.roomTypeIds, catalog) {
        displayedFilter.roomTypeIds.singleOrNull()?.let { id -> catalog?.roomTypes?.find { it.id == id }?.name }
    }
    val timeLabel = if (displayedFilter.isTimeFilterActive(isToday)) {
        activeTimeFilterLabel(displayedFilter.timeFilter, catalog.effectiveUnits)
    } else {
        null
    }
    val seatsLabel = activeSeatsLabel(displayedFilter.minSeats, displayedFilter.maxSeats)

    // 在 horizontalScroll 内留出上下阴影出血区并用布局偏移抵消，避免滚动容器的垂直裁剪切出阴影横线。
    // 不加 fillMaxWidth：只有一两枚胶囊时右侧留空，点按和上下滑动都能直接落到底层列表上。
    Box(
        modifier = Modifier.layout { measurable, constraints ->
            val bleedPx = FloatingChipShadowBleed.roundToPx()
            val looseConstraints = constraints.copy(
                minHeight = 0,
                maxHeight = if (constraints.maxHeight == Constraints.Infinity) {
                    Constraints.Infinity
                } else {
                    constraints.maxHeight + bleedPx * 2
                },
            )
            val placeable = measurable.measure(looseConstraints)
            val layoutHeight = (placeable.height - bleedPx * 2).coerceAtLeast(0)
            layout(placeable.width, layoutHeight) {
                placeable.placeRelative(0, -bleedPx)
            }
        },
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = FloatingChipShadowBleed)
                .padding(
                    start = ClassroomBrowserDefaults.HorizontalPadding,
                    end = ClassroomBrowserDefaults.HorizontalPadding,
                    bottom = FloatingChipsBottomPadding,
                ),
            horizontalArrangement = Arrangement.spacedBy(ClassroomBrowserDefaults.ChipSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (displayedFilter.onlyAvailable) {
                FloatingRemovableFilterChip(
                    label = stringResource(Res.string.classrooms_filter_only_available),
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(onlyAvailable = false)) },
                )
            }
            if (timeLabel != null) {
                FloatingRemovableFilterChip(
                    label = timeLabel,
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(timeFilter = ClassroomTimeFilter.Now)) },
                )
            }
            if (selectedCampusName != null) {
                FloatingRemovableFilterChip(
                    label = selectedCampusName,
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(campusId = null)) },
                )
            }
            if (displayedFilter.buildingIds.isNotEmpty()) {
                FloatingRemovableFilterChip(
                    label = selectedBuildingLabel
                        ?: stringResource(
                            Res.string.classrooms_filter_buildings_count,
                            displayedFilter.buildingIds.size,
                        ),
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(buildingIds = emptySet())) },
                )
            }
            if (displayedFilter.roomTypeIds.isNotEmpty()) {
                FloatingRemovableFilterChip(
                    label = selectedRoomTypeLabel
                        ?: stringResource(
                            Res.string.classrooms_filter_room_types_count,
                            displayedFilter.roomTypeIds.size,
                        ),
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(roomTypeIds = emptySet())) },
                )
            }
            if (displayedFilter.floors.isNotEmpty()) {
                val singleFloor = displayedFilter.floors.singleOrNull()
                val floorLabel = if (singleFloor != null) {
                    stringResource(Res.string.classrooms_floor_label, singleFloor)
                } else {
                    stringResource(Res.string.classrooms_filter_floors_count, displayedFilter.floors.size)
                }
                FloatingRemovableFilterChip(
                    label = floorLabel,
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(floors = emptySet())) },
                )
            }
            if (seatsLabel != null) {
                FloatingRemovableFilterChip(
                    label = seatsLabel,
                    backdrop = backdrop,
                    onRemove = { onFilterChange(rawFilter.copy(minSeats = null, maxSeats = null)) },
                )
            }
        }
    }
}

private const val FloatingChipTintAlpha = 0.76f
private const val PillCornerPercent = 50
private val RemoveChipIconSize = 13.dp

@Composable
private fun FloatingRemovableFilterChip(
    label: String,
    backdrop: LayerBackdrop?,
    onRemove: () -> Unit,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnRemove by rememberUpdatedState(onRemove)
    val removeLabel = stringResource(Res.string.classrooms_filter_remove)
    val pillShape = remember {
        val corner = CornerSize(PillCornerPercent)
        GlassShape(corner, corner, corner, corner, smoothing = 0f)
    }
    val containerColor = MiuixTheme.colorScheme.tertiaryContainer
    val contentColor = MiuixTheme.colorScheme.onTertiaryContainer

    Row(
        modifier = Modifier
            .glassPanel(
                backdrop = backdrop,
                shape = pillShape,
                material = GlassFloatingToolbarDefaults.material(),
                stroke = GlassFloatingToolbarDefaults.stroke(),
                shadow = GlassShadows.Float,
                shading = false,
                fallback = Modifier
                    .clip(pillShape)
                    .background(containerColor),
            )
            .then(
                if (backdrop != null) {
                    Modifier.background(
                        color = containerColor.copy(alpha = FloatingChipTintAlpha),
                        shape = pillShape,
                    )
                } else {
                    Modifier
                },
            )
            .clip(pillShape)
            .clickable(
                onClickLabel = removeLabel,
                role = Role.Button,
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                    currentOnRemove()
                },
            )
            .padding(
                horizontal = ClassroomBrowserDefaults.ChipHorizontalPadding,
                vertical = ClassroomBrowserDefaults.ChipVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
        )
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
            contentDescription = null,
            modifier = Modifier.size(RemoveChipIconSize),
            tint = contentColor,
        )
    }
}

@Composable
private fun activeTimeFilterLabel(
    timeFilter: ClassroomTimeFilter,
    units: List<ScheduleUnit>,
): String? = when (timeFilter) {
    ClassroomTimeFilter.Now -> null
    is ClassroomTimeFilter.Periods -> {
        val selected = timeFilter.periods
        if (selected.isEmpty()) {
            stringResource(Res.string.classrooms_status_all_day_free)
        } else {
            val dayPartGroups = groupScheduleUnitsByDayPart(units)
            val fullDayIndices = units.mapTo(HashSet(units.size), ScheduleUnit::index)
            val matchedDayPart = dayPartGroups.find { it.unitIndices == selected }
            val contiguousEndpoints = contiguousPeriodEndpoints(selected, units)
            when {
                selected == fullDayIndices -> if (units.size == 1) {
                    stringResource(Res.string.classrooms_period_short, units.first().label)
                } else {
                    stringResource(Res.string.classrooms_time_full_day, units.first().label, units.last().label)
                }

                matchedDayPart != null -> {
                    val partName = stringResource(matchedDayPart.dayPart.labelRes)
                    if (matchedDayPart.units.size == 1) {
                        stringResource(
                            Res.string.classrooms_time_daypart_single,
                            partName,
                            matchedDayPart.units.single().label,
                        )
                    } else {
                        stringResource(
                            Res.string.classrooms_time_daypart_range,
                            partName,
                            matchedDayPart.units.first().label,
                            matchedDayPart.units.last().label,
                        )
                    }
                }

                selected.size == 1 -> stringResource(
                    Res.string.classrooms_period_short,
                    units.labelOf(selected.single()),
                )

                contiguousEndpoints != null -> stringResource(
                    Res.string.classrooms_period_range,
                    contiguousEndpoints.first,
                    contiguousEndpoints.second,
                )

                else -> stringResource(
                    Res.string.classrooms_period_list,
                    selected.sorted().joinToString(",") { units.labelOf(it) },
                )
            }
        }
    }
}

@Composable
private fun activeSeatsLabel(minSeats: Int?, maxSeats: Int?): String? = when {
    minSeats != null && maxSeats != null -> stringResource(Res.string.classrooms_filter_seats_range, minSeats, maxSeats)
    minSeats != null -> stringResource(Res.string.classrooms_filter_seats_min_only, minSeats)
    maxSeats != null -> stringResource(Res.string.classrooms_filter_seats_max_only, maxSeats)
    else -> null
}
