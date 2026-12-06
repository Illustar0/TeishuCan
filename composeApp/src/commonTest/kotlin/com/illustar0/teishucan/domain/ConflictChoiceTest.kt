package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class ConflictChoiceTest {
    private val wednesday = LocalDate(2026, 11, 25)

    private fun entry(classId: Long, start: LocalTime = LocalTime(10, 10)) = TimetableEntry(
        classId = classId,
        day = DayOfWeek.WEDNESDAY,
        date = wednesday,
        startPeriod = 3,
        startTime = start,
        endTime = LocalTime(11, 50),
        title = "Course $classId",
        teacher = "",
        periodSpan = 2,
    )

    private val dataStructures = entry(classId = 1)
    private val networks = entry(classId = 2)
    private val elective = entry(classId = 3)

    @Test
    fun frontIn_withoutMatchingChoice_isNull() {
        val otherConflict = ConflictChoice(classIds = setOf(7, 8), frontClassId = 7)

        assertNull(listOf(otherConflict).frontIn(listOf(dataStructures, networks)))
    }

    @Test
    fun frontIn_choiceForSameClasses_returnsChosenEntry() {
        val choice = ConflictChoice(classIds = setOf(1, 2), frontClassId = 2)

        assertSame(networks, listOf(choice).frontIn(listOf(dataStructures, networks)))
    }

    @Test
    fun frontIn_choiceFromLargerConflictWithFrontPresent_applies() {
        val choice = ConflictChoice(classIds = setOf(1, 2, 3), frontClassId = 1)

        assertSame(dataStructures, listOf(choice).frontIn(listOf(dataStructures, networks)))
    }

    @Test
    fun frontIn_choiceFromLargerConflictWithFrontMissing_doesNotApply() {
        val choice = ConflictChoice(classIds = setOf(1, 2, 3), frontClassId = 3)

        assertNull(listOf(choice).frontIn(listOf(dataStructures, networks)))
    }

    @Test
    fun frontIn_severalApplicableChoices_latestWins() {
        val earlier = ConflictChoice(classIds = setOf(1, 2), frontClassId = 1)
        val later = ConflictChoice(classIds = setOf(1, 2, 3), frontClassId = 2)

        assertSame(networks, listOf(earlier, later).frontIn(listOf(dataStructures, networks)))
    }

    @Test
    fun withFront_replacesChoiceForSameClassesAndAppendsIt() {
        val sameClasses = ConflictChoice(classIds = setOf(1, 2), frontClassId = 1)
        val unrelated = ConflictChoice(classIds = setOf(3, 4), frontClassId = 4)

        val choices = listOf(sameClasses, unrelated).withFront(listOf(dataStructures, networks), networks)

        assertEquals(listOf(unrelated, ConflictChoice(classIds = setOf(1, 2), frontClassId = 2)), choices)
    }

    @Test
    fun withFront_frontOutsideConflict_isRejected() {
        assertFailsWith<IllegalArgumentException> {
            emptyList<ConflictChoice>().withFront(listOf(dataStructures, networks), elective)
        }
    }

    @Test
    fun frontOfEachStart_simultaneousClassesWithChoice_picksChosenClass() {
        val choices = listOf(ConflictChoice(classIds = setOf(1, 2), frontClassId = 2))

        assertEquals(listOf(networks), listOf(dataStructures, networks).frontOfEachStart(choices))
    }

    @Test
    fun frontOfEachStart_simultaneousClassesWithoutChoice_keepsDataOrder() {
        assertEquals(listOf(dataStructures), listOf(dataStructures, networks).frontOfEachStart(emptyList()))
    }

    @Test
    fun frontOfEachStart_differentStartTimes_keepsEachStartInOrder() {
        val earlier = entry(classId = 4, start = LocalTime(8, 0))
        val choices = listOf(ConflictChoice(classIds = setOf(1, 4), frontClassId = 1))

        assertEquals(listOf(earlier, dataStructures), listOf(earlier, dataStructures).frontOfEachStart(choices))
    }
}
