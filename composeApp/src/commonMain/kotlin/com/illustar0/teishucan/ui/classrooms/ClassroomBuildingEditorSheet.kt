package com.illustar0.teishucan.ui.classrooms

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.illustar0.teishucan.domain.ClassroomBuilding
import com.illustar0.teishucan.domain.ClassroomBuildingEditorDraft
import com.illustar0.teishucan.domain.ClassroomCatalogData
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.classrooms_building_editor_drag_handle
import com.illustar0.teishucan.resources.classrooms_building_editor_empty_catalog
import com.illustar0.teishucan.resources.classrooms_building_editor_hidden_empty
import com.illustar0.teishucan.resources.classrooms_building_editor_hidden_section
import com.illustar0.teishucan.resources.classrooms_building_editor_hide
import com.illustar0.teishucan.resources.classrooms_building_editor_hint
import com.illustar0.teishucan.resources.classrooms_building_editor_restore
import com.illustar0.teishucan.resources.classrooms_building_editor_save
import com.illustar0.teishucan.resources.classrooms_building_editor_visible_empty
import com.illustar0.teishucan.resources.classrooms_building_editor_visible_section
import com.illustar0.teishucan.resources.dialog_cancel
import com.illustar0.teishucan.resources.ic_lucide_grip_vertical
import com.illustar0.teishucan.resources.ic_lucide_minus
import com.illustar0.teishucan.resources.ic_lucide_plus
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val VisibleBuildingKeyPrefix = "visible:"
private const val DraggedRowScale = 1.02f
private const val EdgeScrollMaxStepPx = 22f
private const val EdgeScrollMinStepPx = 4f
private const val ActionBadgeBackgroundAlpha = 0.16f
private val EdgeAutoScrollZone = 72.dp
private val EditorRowVerticalPadding = 12.dp
private val EditorActionBadgeSize = 24.dp
private val EditorActionIconSize = 14.dp
private val EditorActionTouchTarget = 40.dp
private val EditorDragHandleTouchWidth = 44.dp
private val EditorDragHandleIconSize = 20.dp
private val EditorRowSpacing = 8.dp
private val EditorEmptyPadding = 16.dp

/**
 * 教学楼选区编辑内容（类手机控制中心交互）：
 * - 上方「已显示」支持按住右侧手柄拖动排序（含长列表边缘自动滚动）及点按左侧按钮移入已隐藏；
 * - 下方「已隐藏」支持点按恢复显示；
 * - 底部提供「取消」和「保存」按钮。
 */
@Composable
internal fun ClassroomBuildingEditorContent(
    draft: ClassroomBuildingEditorDraft,
    catalog: ClassroomCatalogData?,
    campusId: Long?,
    onMoveVisible: (fromIndex: Int, toIndex: Int) -> Unit,
    onHideBuilding: (Long) -> Unit,
    onRestoreBuilding: (Long) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buildingsById = remember(catalog) {
        catalog?.buildings.orEmpty().associateBy(ClassroomBuilding::id)
    }
    val campusNamesById = remember(catalog) {
        catalog?.campuses.orEmpty().associate { it.id to it.name }
    }
    val showCampusSubtitle = campusId == null && (catalog?.campuses?.size ?: 0) > 1
    val visibleBuildings = remember(draft.visibleIds, buildingsById) {
        draft.visibleIds.mapNotNull(buildingsById::get)
    }
    val hiddenBuildings = remember(draft.orderedHiddenIds, buildingsById) {
        draft.orderedHiddenIds.mapNotNull(buildingsById::get)
    }
    val hasAnyBuilding = visibleBuildings.isNotEmpty() || hiddenBuildings.isNotEmpty()

    val listState = rememberLazyListState()
    var draggingBuildingId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    // 交换后、列表按新顺序重新布局前，布局信息和 visibleIds 都还是旧的，期间不再判断交换。
    var pendingVisibleIds by remember { mutableStateOf<List<Long>?>(null) }

    val currentVisibleIds by rememberUpdatedState(draft.visibleIds)
    val currentOnMoveVisible by rememberUpdatedState(onMoveVisible)
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edgeThresholdPx = with(density) { EdgeAutoScrollZone.toPx() }

    LaunchedEffect(draggingBuildingId != null) {
        currentOnDraggingChange(draggingBuildingId != null)
    }

    fun trySwapDraggedItem() {
        val activeId = draggingBuildingId ?: return
        val pending = pendingVisibleIds
        if (pending != null) {
            if (!listState.isLaidOutInOrder(pending)) return
            pendingVisibleIds = null
        }
        val delta = tryFindSwapOffset(
            listState = listState,
            draggingBuildingId = activeId,
            dragOffsetY = dragOffsetY,
            visibleIds = currentVisibleIds,
            onMoveVisible = { from, to ->
                pendingVisibleIds = currentVisibleIds.toMutableList().apply { add(to, removeAt(from)) }
                currentOnMoveVisible(from, to)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
        )
        if (delta != 0f) {
            dragOffsetY += delta
        }
    }

    LaunchedEffect(draggingBuildingId) {
        val activeId = draggingBuildingId ?: return@LaunchedEffect
        while (draggingBuildingId == activeId) {
            withFrameNanos { }
            val scrollDelta = computeEdgeAutoScrollDelta(
                listState = listState,
                draggingBuildingId = activeId,
                dragOffsetY = dragOffsetY,
                edgeThresholdPx = edgeThresholdPx,
            )
            if (scrollDelta != 0f) {
                val consumed = listState.scrollBy(scrollDelta)
                if (consumed != 0f) {
                    dragOffsetY += consumed
                    trySwapDraggedItem()
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!hasAnyBuilding) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(vertical = EditorEmptyPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.classrooms_building_editor_empty_catalog),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .scrollEndHaptic()
                    .overScrollVertical(),
                overscrollEffect = null,
            ) {
                item(key = "editor-hint") {
                    Text(
                        text = stringResource(Res.string.classrooms_building_editor_hint),
                        modifier = Modifier.padding(
                            horizontal = ClassroomBrowserDefaults.RowHorizontalPadding,
                            vertical = EditorRowSpacing,
                        ),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }

                item(key = "visible-header") {
                    SmallTitle(
                        text = stringResource(Res.string.classrooms_building_editor_visible_section),
                        insideMargin = ClassroomBrowserDefaults.SheetTitleMargin,
                    )
                }

                if (visibleBuildings.isEmpty()) {
                    item(key = "visible-empty") {
                        EditorEmptySectionCard(
                            text = stringResource(Res.string.classrooms_building_editor_visible_empty),
                        )
                    }
                } else {
                    val lastVisibleIndex = visibleBuildings.lastIndex
                    itemsIndexed(
                        items = visibleBuildings,
                        key = { _, building -> "$VisibleBuildingKeyPrefix${building.id}" },
                        contentType = { _, _ -> "visible-building" },
                    ) { index, building ->
                        val isDragging = draggingBuildingId == building.id
                        val scale by animateFloatAsState(
                            targetValue = if (isDragging) DraggedRowScale else 1f,
                            label = "BuildingDragScale",
                        )
                        val rowModifier = if (isDragging) {
                            Modifier
                                .zIndex(1f)
                                .graphicsLayer {
                                    translationY = dragOffsetY
                                    scaleX = scale
                                    scaleY = scale
                                }
                        } else {
                            Modifier.animateItem()
                        }
                        VisibleBuildingEditorRow(
                            building = building,
                            campusName = campusNamesById[building.campusId].takeIf { showCampusSubtitle },
                            isFirst = index == 0,
                            isLast = index == lastVisibleIndex,
                            isDragging = isDragging,
                            onHide = {
                                if (draggingBuildingId == building.id) {
                                    draggingBuildingId = null
                                    dragOffsetY = 0f
                                }
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onHideBuilding(building.id)
                            },
                            onDragStart = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggingBuildingId = building.id
                                dragOffsetY = 0f
                                pendingVisibleIds = null
                            },
                            onDragDelta = { deltaY ->
                                if (draggingBuildingId == building.id) {
                                    dragOffsetY += deltaY
                                    trySwapDraggedItem()
                                }
                            },
                            onDragEnd = {
                                if (draggingBuildingId == building.id) {
                                    draggingBuildingId = null
                                    dragOffsetY = 0f
                                }
                            },
                            modifier = rowModifier,
                        )
                    }
                }

                item(key = "hidden-header") {
                    SmallTitle(
                        text = stringResource(Res.string.classrooms_building_editor_hidden_section),
                        modifier = Modifier.padding(top = ClassroomBrowserDefaults.SheetSectionSpacing),
                        insideMargin = ClassroomBrowserDefaults.SheetTitleMargin,
                    )
                }

                if (hiddenBuildings.isEmpty()) {
                    item(key = "hidden-empty") {
                        EditorEmptySectionCard(
                            text = stringResource(Res.string.classrooms_building_editor_hidden_empty),
                        )
                    }
                } else {
                    val lastHiddenIndex = hiddenBuildings.lastIndex
                    itemsIndexed(
                        items = hiddenBuildings,
                        key = { _, building -> "hidden:${building.id}" },
                        contentType = { _, _ -> "hidden-building" },
                    ) { index, building ->
                        HiddenBuildingEditorRow(
                            building = building,
                            campusName = campusNamesById[building.campusId].takeIf { showCampusSubtitle },
                            isFirst = index == 0,
                            isLast = index == lastHiddenIndex,
                            onRestore = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onRestoreBuilding(building.id)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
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
                text = stringResource(Res.string.dialog_cancel),
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = stringResource(Res.string.classrooms_building_editor_save),
                onClick = onSave,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

@Composable
private fun EditorEmptySectionCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer),
        insideMargin = ClassroomBrowserDefaults.SheetCardInsideMargin,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun VisibleBuildingEditorRow(
    building: ClassroomBuilding,
    campusName: String?,
    isFirst: Boolean,
    isLast: Boolean,
    isDragging: Boolean,
    onHide: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val topRadius = if (isFirst || isDragging) CardDefaults.CornerRadius else 0.dp
    val bottomRadius = if (isLast || isDragging) CardDefaults.CornerRadius else 0.dp
    val containerColor = if (isDragging) {
        MiuixTheme.colorScheme.tertiaryContainer
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .squircleSurface(
                color = containerColor,
                topStart = topRadius,
                topEnd = topRadius,
                bottomEnd = bottomRadius,
                bottomStart = bottomRadius,
            ),
    ) {
        if (!isFirst && !isDragging) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = ClassroomBrowserDefaults.RowHorizontalPadding),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = EditorRowSpacing,
                    end = EditorRowSpacing,
                    top = EditorRowVerticalPadding / 2,
                    bottom = EditorRowVerticalPadding / 2,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EditorRowSpacing),
        ) {
            Box(
                modifier = Modifier
                    .size(EditorActionTouchTarget)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.classrooms_building_editor_hide),
                        onClick = onHide,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(EditorActionBadgeSize)
                        .background(
                            color = MiuixTheme.colorScheme.error.copy(alpha = ActionBadgeBackgroundAlpha),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_lucide_minus),
                        contentDescription = stringResource(Res.string.classrooms_building_editor_hide),
                        modifier = Modifier.size(EditorActionIconSize),
                        tint = MiuixTheme.colorScheme.error,
                    )
                }
            }

            BuildingLabelColumn(
                name = building.name,
                campusName = campusName,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier
                    .size(width = EditorDragHandleTouchWidth, height = EditorActionTouchTarget)
                    .pointerInput(building.id) {
                        detectDragGestures(
                            onDragStart = { currentOnDragStart() },
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDragDelta(dragAmount.y)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_lucide_grip_vertical),
                    contentDescription = stringResource(Res.string.classrooms_building_editor_drag_handle),
                    modifier = Modifier.size(EditorDragHandleIconSize),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        }
    }
}

@Composable
private fun HiddenBuildingEditorRow(
    building: ClassroomBuilding,
    campusName: String?,
    isFirst: Boolean,
    isLast: Boolean,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val topRadius = if (isFirst) CardDefaults.CornerRadius else 0.dp
    val bottomRadius = if (isLast) CardDefaults.CornerRadius else 0.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .squircleSurface(
                color = MiuixTheme.colorScheme.secondaryContainer,
                topStart = topRadius,
                topEnd = topRadius,
                bottomEnd = bottomRadius,
                bottomStart = bottomRadius,
            ),
    ) {
        if (!isFirst) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = ClassroomBrowserDefaults.RowHorizontalPadding),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(Res.string.classrooms_building_editor_restore),
                    onClick = onRestore,
                )
                .padding(
                    start = EditorRowSpacing,
                    end = ClassroomBrowserDefaults.RowHorizontalPadding,
                    top = EditorRowVerticalPadding / 2,
                    bottom = EditorRowVerticalPadding / 2,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EditorRowSpacing),
        ) {
            Box(
                modifier = Modifier.size(EditorActionTouchTarget),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(EditorActionBadgeSize)
                        .background(
                            color = MiuixTheme.colorScheme.primary.copy(alpha = ActionBadgeBackgroundAlpha),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_lucide_plus),
                        contentDescription = stringResource(Res.string.classrooms_building_editor_restore),
                        modifier = Modifier.size(EditorActionIconSize),
                        tint = MiuixTheme.colorScheme.primary,
                    )
                }
            }

            BuildingLabelColumn(
                name = building.name,
                campusName = campusName,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BuildingLabelColumn(
    name: String,
    campusName: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = name,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!campusName.isNullOrBlank()) {
            Text(
                text = campusName,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 当前布局中的已显示楼栋是否正好是 [visibleIds] 中连续的一段，且顺序一致。 */
private fun LazyListState.isLaidOutInOrder(visibleIds: List<Long>): Boolean {
    val laidOutIds = layoutInfo.visibleItemsInfo.mapNotNull { item ->
        (item.key as? String)?.takeIf { it.startsWith(VisibleBuildingKeyPrefix) }
            ?.removePrefix(VisibleBuildingKeyPrefix)
            ?.toLongOrNull()
    }
    val firstId = laidOutIds.firstOrNull() ?: return true
    val start = visibleIds.indexOf(firstId)
    return start >= 0 && laidOutIds.withIndex().all { (offset, id) -> visibleIds.getOrNull(start + offset) == id }
}

private fun tryFindSwapOffset(
    listState: LazyListState,
    draggingBuildingId: Long,
    dragOffsetY: Float,
    visibleIds: List<Long>,
    onMoveVisible: (fromIndex: Int, toIndex: Int) -> Unit,
): Float {
    val visibleBuildingItems = listState.layoutInfo.visibleItemsInfo.filter { item ->
        val key = item.key as? String
        key != null && key.startsWith(VisibleBuildingKeyPrefix)
    }
    val draggedKey = "$VisibleBuildingKeyPrefix$draggingBuildingId"
    val draggedInfo = visibleBuildingItems.firstOrNull { it.key == draggedKey } ?: return 0f
    val currentIndex = visibleIds.indexOf(draggingBuildingId)
    if (currentIndex < 0) return 0f

    val draggedCenterY = draggedInfo.offset + draggedInfo.size / 2f + dragOffsetY
    val firstVisibleItem = visibleBuildingItems.first()
    val lastVisibleItem = visibleBuildingItems.last()
    val targetInfo = when {
        draggedCenterY < firstVisibleItem.offset + firstVisibleItem.size / 2f -> firstVisibleItem
        draggedCenterY > lastVisibleItem.offset + lastVisibleItem.size / 2f -> lastVisibleItem
        else -> visibleBuildingItems.firstOrNull { candidate ->
            candidate.key != draggedKey &&
                draggedCenterY >= candidate.offset.toFloat() &&
                draggedCenterY <= (candidate.offset + candidate.size).toFloat()
        }
    } ?: return 0f

    if (targetInfo.key == draggedKey) return 0f
    val targetId = (targetInfo.key as? String)
        ?.removePrefix(VisibleBuildingKeyPrefix)
        ?.toLongOrNull()
        ?: return 0f
    val targetIndex = visibleIds.indexOf(targetId)
    if (targetIndex < 0 || targetIndex == currentIndex) return 0f

    val shouldPinScroll = draggedInfo.index == listState.firstVisibleItemIndex ||
        targetInfo.index == listState.firstVisibleItemIndex
    val savedIndex = listState.firstVisibleItemIndex
    val savedOffset = listState.firstVisibleItemScrollOffset

    onMoveVisible(currentIndex, targetIndex)
    if (shouldPinScroll) {
        listState.requestScrollToItem(savedIndex, savedOffset)
    }
    return (draggedInfo.offset - targetInfo.offset).toFloat()
}

private fun computeEdgeAutoScrollDelta(
    listState: LazyListState,
    draggingBuildingId: Long,
    dragOffsetY: Float,
    edgeThresholdPx: Float,
): Float {
    val draggedKey = "$VisibleBuildingKeyPrefix$draggingBuildingId"
    val layoutInfo = listState.layoutInfo
    val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == draggedKey } ?: return 0f
    val viewportStart = layoutInfo.viewportStartOffset.toFloat()
    val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
    val visualTop = draggedInfo.offset + dragOffsetY
    val visualBottom = draggedInfo.offset + draggedInfo.size + dragOffsetY

    val bottomPenetration = visualBottom - (viewportEnd - edgeThresholdPx)
    val topPenetration = (viewportStart + edgeThresholdPx) - visualTop
    return when {
        bottomPenetration > 0f && listState.canScrollForward -> {
            val fraction = (bottomPenetration / edgeThresholdPx).coerceIn(0f, 1f)
            EdgeScrollMinStepPx + (EdgeScrollMaxStepPx - EdgeScrollMinStepPx) * fraction
        }

        topPenetration > 0f && listState.canScrollBackward -> {
            val fraction = (topPenetration / edgeThresholdPx).coerceIn(0f, 1f)
            -(EdgeScrollMinStepPx + (EdgeScrollMaxStepPx - EdgeScrollMinStepPx) * fraction)
        }

        else -> 0f
    }
}
