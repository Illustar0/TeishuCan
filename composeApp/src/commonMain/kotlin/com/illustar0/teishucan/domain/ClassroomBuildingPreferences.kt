package com.illustar0.teishucan.domain

/**
 * 用户保存的教学楼选区布局：
 * - [orderedIds]：自定义顺序（按真实楼栋 ID 记录）；为空时沿用教务目录顺序。
 * - [hiddenIds]：已隐藏的楼栋 ID；空集表示全部显示。
 */
data class ClassroomBuildingLayout(
    val orderedIds: List<Long> = emptyList(),
    val hiddenIds: Set<Long> = emptySet(),
) {
    val isDefault: Boolean
        get() = orderedIds.isEmpty() && hiddenIds.isEmpty()
}

/** 结合最新教务目录与用户布局解析后的教学楼列表。 */
data class ResolvedClassroomBuildings(
    val visible: List<ClassroomBuilding> = emptyList(),
    val hidden: List<ClassroomBuilding> = emptyList(),
) {
    val visibleIds: Set<Long>
        get() = visible.mapTo(LinkedHashSet(visible.size), ClassroomBuilding::id)

    val hiddenIds: Set<Long>
        get() = hidden.mapTo(LinkedHashSet(hidden.size), ClassroomBuilding::id)
}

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
 * 按自定义顺序排列 [buildings]：已有楼栋保持自定义相对顺序，目录新增楼栋默认跟在后面并保持目录顺序；
 * [orderedIds] 为空时直接沿用目录默认顺序。
 */
fun resolveOrderedBuildings(
    buildings: List<ClassroomBuilding>,
    orderedIds: List<Long>,
): List<ClassroomBuilding> {
    if (buildings.size <= 1 || orderedIds.isEmpty()) return buildings
    val rankById = HashMap<Long, Int>(orderedIds.size)
    orderedIds.forEachIndexed { index, id ->
        if (id !in rankById) rankById[id] = index
    }
    return buildings
        .withIndex()
        .sortedWith(
            compareBy<IndexedValue<ClassroomBuilding>>(
                { rankById[it.value.id] ?: Int.MAX_VALUE },
                { it.index },
            ),
        )
        .map { it.value }
}

/** 解析 [campusId]（null 表示不限校区）下已显示与已隐藏的教学楼列表，始终以最新目录为准。 */
fun resolveBuildingsForCampus(
    catalog: ClassroomCatalogData?,
    campusId: Long?,
    layout: ClassroomBuildingLayout,
): ResolvedClassroomBuildings {
    val scoped = catalog.buildingsInCampus(campusId)
    if (scoped.isEmpty()) return ResolvedClassroomBuildings()
    val ordered = resolveOrderedBuildings(scoped, layout.orderedIds)
    val (visible, hidden) = ordered.partition { it.id !in layout.hiddenIds }
    return ResolvedClassroomBuildings(visible = visible, hidden = hidden)
}

/** 仅当目录已加载、当前校区存在楼栋且这些楼栋全部被隐藏时返回 true。 */
fun isAllCampusBuildingsHidden(
    catalog: ClassroomCatalogData?,
    campusId: Long?,
    layout: ClassroomBuildingLayout,
): Boolean {
    if (catalog == null) return false
    val scoped = catalog.buildingsInCampus(campusId)
    return scoped.isNotEmpty() && scoped.all { it.id in layout.hiddenIds }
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
 * 将编辑页对当前校区（或全部校区）的排序与隐藏改动合并回全局 [ClassroomBuildingLayout]，
 * 保留其他校区的自定义顺序与隐藏状态。
 */
fun mergeEditedBuildingLayout(
    existingLayout: ClassroomBuildingLayout,
    catalog: ClassroomCatalogData?,
    campusId: Long?,
    editedVisibleIds: List<Long>,
    editedHiddenIds: List<Long>,
): ClassroomBuildingLayout {
    val allBuildings = catalog?.buildings.orEmpty()
    val scopedBuildings = catalog.buildingsInCampus(campusId)
    if (scopedBuildings.isEmpty()) return existingLayout

    val scopeIdSet = scopedBuildings.mapTo(HashSet(scopedBuildings.size), ClassroomBuilding::id)
    val sanitizedVisible = editedVisibleIds.filter { it in scopeIdSet }.distinct()
    val sanitizedHidden = editedHiddenIds.filter { it in scopeIdSet && it !in sanitizedVisible }.distinct()
    val coveredIds = (sanitizedVisible + sanitizedHidden).toHashSet()
    val missingScopeIds = scopedBuildings.map(ClassroomBuilding::id).filter { it !in coveredIds }
    val finalVisibleIds = sanitizedVisible + missingScopeIds

    val nextHiddenIds = (existingLayout.hiddenIds - scopeIdSet) + sanitizedHidden

    val defaultScopedVisible = scopedBuildings.map(ClassroomBuilding::id).filter { it !in nextHiddenIds }
    val shouldKeepEmptyOrder = existingLayout.orderedIds.isEmpty() && finalVisibleIds == defaultScopedVisible
    if (shouldKeepEmptyOrder) {
        return ClassroomBuildingLayout(orderedIds = emptyList(), hiddenIds = nextHiddenIds)
    }

    val editedScopeOrder = finalVisibleIds + sanitizedHidden
    val baseGlobalOrder = resolveOrderedBuildings(allBuildings, existingLayout.orderedIds)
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
 * 为服务端属性筛选（教室类型、楼层、座位数）解析实际发往教务接口的筛选条件；
 * 返回 null 表示当前范围可查询楼栋为零，不应向接口发空楼栋查询。
 */
fun ClassroomFilter.forServerQuery(buildingScope: ClassroomBuildingQueryScope): ClassroomFilter? {
    if (!hasServerAttributes) return ClassroomFilter()
    return when (buildingScope) {
        ClassroomBuildingQueryScope.Unrestricted,
        is ClassroomBuildingQueryScope.Exclude,
        -> copy(buildingIds = emptySet())

        is ClassroomBuildingQueryScope.Only -> copy(buildingIds = buildingScope.buildingIds)
        ClassroomBuildingQueryScope.Empty -> null
    }
}

/** 编辑教学楼选区时的纯状态草稿：隐藏已勾选楼栋会同步记录，恢复后保持未勾选，取消整轮编辑可直接丢弃。 */
data class ClassroomBuildingEditorDraft(
    val visibleIds: List<Long>,
    val hiddenIds: List<Long>,
    val removedSelectedIds: Set<Long> = emptySet(),
) {
    fun moveVisible(fromIndex: Int, toIndex: Int): ClassroomBuildingEditorDraft {
        if (fromIndex == toIndex) return this
        if (fromIndex !in visibleIds.indices || toIndex !in visibleIds.indices) return this
        val next = visibleIds.toMutableList()
        val moved = next.removeAt(fromIndex)
        next.add(toIndex, moved)
        return copy(visibleIds = next)
    }

    fun hide(buildingId: Long): ClassroomBuildingEditorDraft {
        if (buildingId !in visibleIds) return this
        return copy(
            visibleIds = visibleIds - buildingId,
            hiddenIds = if (buildingId in hiddenIds) hiddenIds else hiddenIds + buildingId,
            removedSelectedIds = removedSelectedIds + buildingId,
        )
    }

    fun restore(buildingId: Long): ClassroomBuildingEditorDraft {
        if (buildingId !in hiddenIds) return this
        return copy(
            visibleIds = if (buildingId in visibleIds) visibleIds else visibleIds + buildingId,
            hiddenIds = hiddenIds - buildingId,
        )
    }

    companion object {
        fun fromResolved(resolved: ResolvedClassroomBuildings): ClassroomBuildingEditorDraft =
            ClassroomBuildingEditorDraft(
                visibleIds = resolved.visible.map(ClassroomBuilding::id),
                hiddenIds = resolved.hidden.map(ClassroomBuilding::id),
            )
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
        editedVisibleIds = editorDraft.visibleIds,
        editedHiddenIds = editorDraft.hiddenIds,
    )
    val uncheckedIds = editorDraft.removedSelectedIds + nextLayout.hiddenIds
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
