package com.illustar0.teishucan.domain

/**
 * 用户保存的教学楼排序和隐藏设置，所有校区共用一份。
 *
 * [orderedIds] 为空时沿用教务目录的顺序，[hiddenIds] 为空时全部显示。
 */
data class ClassroomBuildingLayout(
    val orderedIds: List<Long> = emptyList(),
    val hiddenIds: Set<Long> = emptySet(),
)

/** 按用户设置分成已显示、已隐藏两组的教学楼，组内按用户设定的顺序排列。 */
data class ResolvedClassroomBuildings(
    val visible: List<ClassroomBuilding> = emptyList(),
    val hidden: List<ClassroomBuilding> = emptyList(),
)

/**
 * 查询教室时允许出现的楼栋。
 *
 * 楼栋全部隐藏时是 [Empty]，不能当成 [Unrestricted]，否则会把隐藏的楼栋也查出来。
 */
sealed interface ClassroomBuildingQueryScope {
    /** 不限楼栋：范围内既没有隐藏的楼栋，也没有勾选的楼栋。 */
    data object Unrestricted : ClassroomBuildingQueryScope

    /** 只查 [buildingIds] 里的楼栋，集合不为空。有勾选时是勾选中未隐藏的楼栋，否则是范围内全部未隐藏的楼栋。 */
    data class Only(val buildingIds: Set<Long>) : ClassroomBuildingQueryScope

    /** 目录还没加载、列不出范围内有哪些楼栋时，只能排除已隐藏的楼栋。 */
    data class Exclude(val hiddenBuildingIds: Set<Long>) : ClassroomBuildingQueryScope

    /** 范围内的楼栋全部隐藏，一栋都不查。 */
    data object Empty : ClassroomBuildingQueryScope

    fun matches(buildingId: Long): Boolean = when (this) {
        Unrestricted -> true
        is Only -> buildingId in buildingIds
        is Exclude -> buildingId !in hiddenBuildingIds
        Empty -> false
    }
}

/** 按 [orderedIds] 里的先后顺序排列。不在 [orderedIds] 里的元素（例如目录新增的楼栋）排在最后，彼此保持原有顺序。 */
internal fun <T> List<T>.sortedByIdOrder(orderedIds: List<Long>, idOf: (T) -> Long): List<T> {
    if (size <= 1 || orderedIds.isEmpty()) return this
    val rankById = HashMap<Long, Int>(orderedIds.size)
    orderedIds.forEachIndexed { index, id -> rankById.getOrPut(id) { index } }
    return sortedBy { rankById[idOf(it)] ?: Int.MAX_VALUE }
}

/** 列出 [campusId] 校区（null 表示全部校区）已显示和已隐藏的教学楼；设置里有、[catalog] 里没有的楼栋不会出现。 */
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

/** 根据目录、筛选条件和用户的楼栋设置，算出查询教室时允许出现的楼栋。 */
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
 * 把一次编辑写回用户的楼栋设置，只改动 [campusId] 校区（null 表示全部校区）的楼栋。
 *
 * 没拖动过就只更新隐藏状态，保存过的顺序不变。目录里已经没有的楼栋会从顺序和隐藏列表里删掉。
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

/** 切换到 [campusId] 校区（null 表示全部校区），已勾选的楼栋只留下新校区里仍显示的。 */
fun ClassroomFilter.withCampus(
    campusId: Long?,
    catalog: ClassroomCatalogData?,
    layout: ClassroomBuildingLayout,
): ClassroomFilter {
    val visibleIds = catalog.buildingsInCampus(campusId)
        .mapNotNullTo(HashSet()) { building -> building.id.takeIf { it !in layout.hiddenIds } }
    return copy(campusId = campusId, buildingIds = buildingIds.intersect(visibleIds))
}

/** 生成发给教务接口的筛选条件；返回 null 表示楼栋全部隐藏，不必发请求。 */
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
 * 编辑楼栋设置时的草稿，由 [mergeEditedBuildingLayout] 写回。
 *
 * [orderedIds] 是编辑范围内全部楼栋（包括已隐藏的）的顺序。隐藏和恢复都不改动它，所以恢复的楼栋会回到原位；
 * 只有拖动会改变顺序，同时把 [hasReordered] 置为 true，写回时才覆盖保存过的顺序。
 * [hiddenDuringEditIds] 记录这次点过隐藏的楼栋，包括之后又恢复的，写回时要取消它们的勾选。
 */
data class ClassroomBuildingEditorDraft(
    val orderedIds: List<Long>,
    val hiddenIds: Set<Long>,
    val hiddenDuringEditIds: Set<Long> = emptySet(),
    val hasReordered: Boolean = false,
) {
    val visibleIds: List<Long> = orderedIds.filter { it !in hiddenIds }
    val orderedHiddenIds: List<Long> = orderedIds.filter { it in hiddenIds }

    /** 把已显示楼栋里的第 [fromIndex] 个移到第 [toIndex] 个的位置；两个下标都只数已显示的楼栋。 */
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
        /** 按 [layout] 的顺序和隐藏状态，为 [campusId] 校区（null 表示全部校区）的楼栋创建草稿。 */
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

private fun ClassroomCatalogData?.buildingsInCampus(campusId: Long?): List<ClassroomBuilding> {
    val all = this?.buildings.orEmpty()
    return if (campusId == null) all else all.filter { it.campusId == campusId }
}
