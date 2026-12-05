package com.illustar0.teishucan.domain

import kotlinx.serialization.Serializable

/**
 * 用户在一组时段冲突的课程里选定放在最上层的那门：[classIds] 是这组课的教学班，[frontClassId] 是其中置顶的那个。
 *
 * 选择按教学班记录，不按某一周记录，所以同一组课每周冲突时都沿用它。教学班只属于一个学期，换学期后自然不再匹配。
 */
@Serializable
data class ConflictChoice(val classIds: Set<Long>, val frontClassId: Long)

/** [classIds] 这组冲突教学班里置顶的教学班 ID，没有适用的选择时为 null。 */
fun List<ConflictChoice>.frontClassIdIn(classIds: Set<Long>): Long? =
    lastOrNull { it.frontClassId in classIds && it.classIds.containsAll(classIds) }?.frontClassId

/**
 * [conflict] 这组冲突课程里置顶的那门，没有适用的选择时为 null。
 *
 * 一个选择要适用于这组课，须涵盖这组课的全部教学班，且它置顶的那门就在这组课里。同一组课在不同的周
 * 可能与更多课程冲突，按这条规则，在更大的冲突里做的选择也覆盖较小的那组。几个选择都适用时，以最后做的为准。
 */
fun List<ConflictChoice>.frontIn(conflict: List<TimetableEntry>): TimetableEntry? {
    val frontClassId = frontClassIdIn(conflict.mapTo(HashSet(), TimetableEntry::classId)) ?: return null
    return conflict.first { it.classId == frontClassId }
}

/**
 * 几门课同时开始时只留一门：用户在 [conflictChoices] 里置顶的那门，没有置顶就取教务数据里排在前面的那门。
 * 开始时刻不同的冲突课程各自保留，结果按各开始时刻首次出现的先后排列。
 */
internal fun List<TimetableEntry>.frontOfEachStart(conflictChoices: List<ConflictChoice>): List<TimetableEntry> =
    groupBy { it.startsAt }.map { (_, sameStart) -> conflictChoices.frontIn(sameStart) ?: sameStart.first() }

/** 把 [front] 置顶在 [conflict] 这组课里：替换这组课原有的选择，新选择排在末尾，成为最后做的那个。 */
fun List<ConflictChoice>.withFront(conflict: List<TimetableEntry>, front: TimetableEntry): List<ConflictChoice> {
    val classIds = conflict.mapTo(HashSet()) { it.classId }
    require(front.classId in classIds) { "The front entry must belong to the conflict" }
    return filterNot { it.classIds == classIds } + ConflictChoice(classIds, front.classId)
}
