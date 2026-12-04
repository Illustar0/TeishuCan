package com.illustar0.teishucan.domain

/**
 * 用户保存的教学楼选区布局：
 * - [orderedIds]：自定义顺序（按真实楼栋 ID 记录）；为空时沿用教务目录顺序。
 * - [hiddenIds]：已隐藏的楼栋 ID；空集表示全部显示。
 */
data class ClassroomBuildingLayout(
    val orderedIds: List<Long> = emptyList(),
    val hiddenIds: Set<Long> = emptySet(),
)

/** 结合最新教务目录与用户布局解析后的教学楼列表。 */
data class ResolvedClassroomBuildings(
    val visible: List<ClassroomBuilding> = emptyList(),
    val hidden: List<ClassroomBuilding> = emptyList(),
)

/**
 * 查询时的楼栋可见性范围：
 * 明确区分「未限定教学楼」（[Unrestricted]）与「可查询楼栋为零」（[Empty]），避免全部隐藏后误查全部。
 */
sealed interface ClassroomBuildingQueryScope {
    /** 当前范围内没有隐藏楼栋，也没有勾选任何楼栋：不限教学楼。 */
    data object Unrestricted : ClassroomBuildingQueryScope

    /** 仅查询这组勾选且可见（或全部仍可见）的楼栋 ID（非空）。 */
    data class Only(val buildingIds: Set<Long>) : ClassroomBuildingQueryScope

    /** 目录尚未加载但存在已保存的隐藏楼栋时，先按排除集过滤缓存结果。 */
    data class Exclude(val hiddenBuildingIds: Set<Long>) : ClassroomBuildingQueryScope

    /** 当前目录范围内的教学楼已全部隐藏，可查询楼栋为零。 */
    data object Empty : ClassroomBuildingQueryScope

    fun matches(buildingId: Long): Boolean = when (this) {
        Unrestricted -> true
        is Only -> buildingId in buildingIds
        is Exclude -> buildingId !in hiddenBuildingIds
        Empty -> false
    }
}

/**
 * 按 [orderedIds] 中的先后排列元素：不在 [orderedIds] 里的（如目录新增的楼栋）排在最后，
 * 同一名次的元素保持原有相对顺序；[orderedIds] 为空时原样返回。
 */
internal fun <T> List<T>.sortedByIdOrder(orderedIds: List<Long>, idOf: (T) -> Long): List<T> {
    if (size <= 1 || orderedIds.isEmpty()) return this
    val rankById = HashMap<Long, Int>(orderedIds.size)
    orderedIds.forEachIndexed { index, id -> rankById.getOrPut(id) { index } }
    return sortedBy { rankById[idOf(it)] ?: Int.MAX_VALUE }
}

/** 解析 [campusId]（null 表示不限校区）下已显示与已隐藏的教学楼列表，始终以最新目录为准。 */
fun resolveBuildingsForCampus(
    catalog: ClassroomCatalogData?,
    campusId: Long?,
    layout: ClassroomBuildingLayout,
): ResolvedClassroomBuildings {
    val scoped = catalog.buildingsInCampus(campusId)
    if (scoped.isEmpty()) return ResolvedClassroomBuildings()
    val ordered = scoped.sortedByIdOrder(layout.orderedIds, ClassroomBuilding::id)
    val (visible, hidden) = ordered.partition { it.id !in layout.hiddenIds }
    return ResolvedClassroomBuildings(visible = visible, hidden = hidden)
}

/**
 * 根据目录、筛选条件与用户楼栋布局，计算普通列表、搜索和服务端请求共用的楼栋查询范围。
 */
fun resolveBuildingQueryScope(
    catalog: ClassroomCatalogData?,
    filter: ClassroomFilter,
    layout: ClassroomBuildingLayout,
): ClassroomBuildingQueryScope {
    if (catalog == null) {
        val visibleSelected = filter.buildingIds - layout.hiddenIds
        return when {
            visibleSelected.isNotEmpty() -> ClassroomBuildingQueryScope.Only(visibleSelected)
            layout.hiddenIds.isEmpty() -> ClassroomBuildingQueryScope.Unrestricted
            else -> ClassroomBuildingQueryScope.Exclude(layout.hiddenIds)
        }
    }

    val scoped = catalog.buildingsInCampus(filter.campusId)
    val visibleScopedIds = scoped.asSequence()
        .map(ClassroomBuilding::id)
        .filter { it !in layout.hiddenIds }
        .toCollection(LinkedHashSet())
    val visibleSelected = if (scoped.isEmpty()) {
        filter.buildingIds - layout.hiddenIds
    } else {
        filter.buildingIds.filterTo(LinkedHashSet()) { it in visibleScopedIds }
    }
    return when {
        scoped.isEmpty() && visibleSelected.isNotEmpty() -> ClassroomBuildingQueryScope.Only(visibleSelected)
        scoped.isEmpty() -> ClassroomBuildingQueryScope.Unrestricted
        visibleScopedIds.isEmpty() -> ClassroomBuildingQueryScope.Empty
        visibleSelected.isNotEmpty() -> ClassroomBuildingQueryScope.Only(visibleSelected)
        visibleScopedIds.size < scoped.size -> ClassroomBuildingQueryScope.Only(visibleScopedIds)
        else -> ClassroomBuildingQueryScope.Unrestricted
    }
}

/**
 * 把一轮编辑合并回全局布局，只改动 [campusId] 范围内的楼栋（null 表示全部校区）。
 *
 * 没有拖动排序时只更新隐藏状态，已保存的顺序原样保留。目录里已经没有的楼栋会从顺序和隐藏列表中一并删除。
 */
fun mergeEditedBuildingLayout(
    existingLayout: ClassroomBuildingLayout,
    catalog: ClassroomCatalogData?,
    campusId: Long?,
    editorDraft: ClassroomBuildingEditorDraft,
): ClassroomBuildingLayout {
    val allBuildings = catalog?.buildings.orEmpty()
    val scopedBuildings = catalog.buildingsInCampus(campusId)
    if (scopedBuildings.isEmpty()) return existingLayout

    val catalogIdSet = allBuildings.mapTo(HashSet(allBuildings.size), ClassroomBuilding::id)
    val scopeIdSet = scopedBuildings.mapTo(HashSet(scopedBuildings.size), ClassroomBuilding::id)
    val keptHiddenIds = existingLayout.hiddenIds.filterTo(HashSet()) { it in catalogIdSet && it !in scopeIdSet }
    val nextHiddenIds = keptHiddenIds + editorDraft.hiddenIds.intersect(scopeIdSet)
    if (!editorDraft.hasReordered) {
        return ClassroomBuildingLayout(
            orderedIds = existingLayout.orderedIds.filter { it in catalogIdSet },
            hiddenIds = nextHiddenIds,
        )
    }

    val editedIds = editorDraft.orderedIds.filter { it in scopeIdSet }
    val editedIdSet = editedIds.toHashSet()
    val editedScopeOrder = editedIds + scopedBuildings.map(ClassroomBuilding::id).filter { it !in editedIdSet }
    val baseGlobalOrder = allBuildings.sortedByIdOrder(existingLayout.orderedIds, ClassroomBuilding::id)
        .map(ClassroomBuilding::id)
    val scopeIterator = editedScopeOrder.iterator()
    val mergedGlobalOrder = baseGlobalOrder.map { id ->
        if (id in scopeIdSet && scopeIterator.hasNext()) scopeIterator.next() else id
    }
    val defaultGlobalOrder = allBuildings.map(ClassroomBuilding::id)
    val nextOrderedIds = if (mergedGlobalOrder == defaultGlobalOrder) emptyList() else mergedGlobalOrder
    return ClassroomBuildingLayout(orderedIds = nextOrderedIds, hiddenIds = nextHiddenIds)
}

/**
 * 解析实际发往教务接口的筛选条件：没有服务端属性筛选（教室类型、楼层、座位数）时查询当日全部教室。
 *
 * 返回 null 表示当前范围可查询楼栋为零，不发请求。
 */
fun ClassroomFilter.forServerQuery(buildingScope: ClassroomBuildingQueryScope): ClassroomFilter? {
    if (!hasServerAttributes) {
        return ClassroomFilter().takeUnless { buildingScope == ClassroomBuildingQueryScope.Empty }
    }
    return when (buildingScope) {
        ClassroomBuildingQueryScope.Unrestricted,
        is ClassroomBuildingQueryScope.Exclude,
        -> copy(buildingIds = emptySet())

        is ClassroomBuildingQueryScope.Only -> copy(buildingIds = buildingScope.buildingIds)
        ClassroomBuildingQueryScope.Empty -> null
    }
}

/**
 * 编辑教学楼选区时的草稿，取消编辑时直接丢弃。
 *
 * [orderedIds] 是范围内全部楼栋（含已隐藏的）的顺序。隐藏和恢复都不改动它，恢复的楼栋回到原位；
 * 只有拖动排序会改变顺序，并让保存时写入新顺序。
 * [hiddenDuringEditIds] 记录本轮点过隐藏的楼栋（含之后又恢复的），保存时取消它们的勾选。
 */
data class ClassroomBuildingEditorDraft(
    val orderedIds: List<Long>,
    val hiddenIds: Set<Long>,
    val hiddenDuringEditIds: Set<Long> = emptySet(),
    val hasReordered: Boolean = false,
) {
    val visibleIds: List<Long> = orderedIds.filter { it !in hiddenIds }
    val orderedHiddenIds: List<Long> = orderedIds.filter { it in hiddenIds }

    /** 把已显示列表中下标为 [fromIndex] 的楼栋移到 [toIndex]，两个下标都按已显示列表计算。 */
    fun moveVisible(fromIndex: Int, toIndex: Int): ClassroomBuildingEditorDraft {
        if (fromIndex == toIndex) return this
        if (fromIndex !in visibleIds.indices || toIndex !in visibleIds.indices) return this
        val movedId = visibleIds[fromIndex]
        val targetId = visibleIds[toIndex]
        val next = orderedIds.toMutableList()
        next.remove(movedId)
        val targetPosition = next.indexOf(targetId)
        next.add(if (toIndex > fromIndex) targetPosition + 1 else targetPosition, movedId)
        return copy(orderedIds = next, hasReordered = true)
    }

    fun hide(buildingId: Long): ClassroomBuildingEditorDraft {
        if (buildingId !in visibleIds) return this
        return copy(
            hiddenIds = hiddenIds + buildingId,
            hiddenDuringEditIds = hiddenDuringEditIds + buildingId,
        )
    }

    fun restore(buildingId: Long): ClassroomBuildingEditorDraft {
        if (buildingId !in hiddenIds) return this
        return copy(hiddenIds = hiddenIds - buildingId)
    }

    companion object {
        /** 按 [layout] 的顺序与隐藏状态，为 [campusId]（null 表示全部校区）范围内的楼栋创建草稿。 */
        fun create(
            catalog: ClassroomCatalogData?,
            campusId: Long?,
            layout: ClassroomBuildingLayout,
        ): ClassroomBuildingEditorDraft {
            val orderedIds = catalog.buildingsInCampus(campusId)
                .sortedByIdOrder(layout.orderedIds, ClassroomBuilding::id)
                .map(ClassroomBuilding::id)
            return ClassroomBuildingEditorDraft(
                orderedIds = orderedIds,
                hiddenIds = orderedIds.filterTo(HashSet()) { it in layout.hiddenIds },
            )
        }
    }
}

/** 保存楼栋编辑后的结果：包含持久化布局，以及同步清理了被隐藏楼栋后的筛选草稿与已应用筛选。 */
data class BuildingLayoutCommitResult(
    val layout: ClassroomBuildingLayout,
    val uncheckedBuildingIds: Set<Long>,
    val draftFilter: ClassroomFilter,
    val appliedFilter: ClassroomFilter,
)

/** 提交一轮教学楼编辑：合并布局并同步移除被隐藏（含隐藏后又恢复）的楼栋勾选，保留其他筛选条件与草稿。 */
fun commitBuildingEditorDraft(
    editorDraft: ClassroomBuildingEditorDraft,
    existingLayout: ClassroomBuildingLayout,
    catalog: ClassroomCatalogData?,
    draftFilter: ClassroomFilter,
    appliedFilter: ClassroomFilter,
): BuildingLayoutCommitResult {
    val nextLayout = mergeEditedBuildingLayout(
        existingLayout = existingLayout,
        catalog = catalog,
        campusId = draftFilter.campusId,
        editorDraft = editorDraft,
    )
    val uncheckedIds = editorDraft.hiddenDuringEditIds + nextLayout.hiddenIds
    return BuildingLayoutCommitResult(
        layout = nextLayout,
        uncheckedBuildingIds = uncheckedIds,
        draftFilter = draftFilter.copy(buildingIds = draftFilter.buildingIds - uncheckedIds),
        appliedFilter = appliedFilter.copy(buildingIds = appliedFilter.buildingIds - uncheckedIds),
    )
}

/** 重置教学楼选区：清空自定义顺序与隐藏状态，清除草稿和已应用中的楼栋勾选，保留其他所有条件。 */
fun resetBuildingSelection(
    draftFilter: ClassroomFilter,
    appliedFilter: ClassroomFilter,
): BuildingLayoutCommitResult = BuildingLayoutCommitResult(
    layout = ClassroomBuildingLayout(),
    uncheckedBuildingIds = draftFilter.buildingIds + appliedFilter.buildingIds,
    draftFilter = draftFilter.copy(buildingIds = emptySet()),
    appliedFilter = appliedFilter.copy(buildingIds = emptySet()),
)

private fun ClassroomCatalogData?.buildingsInCampus(campusId: Long?): List<ClassroomBuilding> {
    val all = this?.buildings.orEmpty()
    return if (campusId == null) all else all.filter { it.campusId == campusId }
}
