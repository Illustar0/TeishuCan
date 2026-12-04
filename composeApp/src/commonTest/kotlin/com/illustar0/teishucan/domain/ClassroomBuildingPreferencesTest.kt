package com.illustar0.teishucan.domain

import com.illustar0.teishucan.data.AppPreferencesRepository
import com.illustar0.teishucan.data.JsonDataStoreFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

class ClassroomBuildingPreferencesTest {
    private val catalog = ClassroomCatalogData(
        campuses = listOf(
            ClassroomCampus(id = 1L, name = "主校区"),
            ClassroomCampus(id = 2L, name = "南校区"),
        ),
        buildings = listOf(
            ClassroomBuilding(id = 101L, name = "甲楼", campusId = 1L),
            ClassroomBuilding(id = 102L, name = "乙楼", campusId = 1L),
            ClassroomBuilding(id = 103L, name = "丙楼", campusId = 1L),
            ClassroomBuilding(id = 104L, name = "丁楼", campusId = 1L),
            ClassroomBuilding(id = 105L, name = "戊楼", campusId = 1L),
            ClassroomBuilding(id = 201L, name = "南区1号楼", campusId = 2L),
            ClassroomBuilding(id = 202L, name = "南区2号楼", campusId = 2L),
        ),
    )

    private val rooms = listOf(
        room(id = 1L, name = "甲楼101", buildingId = 101L, buildingName = "甲楼", campusId = 1L, campusName = "主校区"),
        room(id = 2L, name = "乙楼102", buildingId = 102L, buildingName = "乙楼", campusId = 1L, campusName = "主校区"),
        room(id = 3L, name = "丙楼103", buildingId = 103L, buildingName = "丙楼", campusId = 1L, campusName = "主校区"),
        room(id = 4L, name = "丁楼104", buildingId = 104L, buildingName = "丁楼", campusId = 1L, campusName = "主校区"),
        room(id = 5L, name = "戊楼105", buildingId = 105L, buildingName = "戊楼", campusId = 1L, campusName = "主校区"),
        room(id = 6L, name = "南区1_201", buildingId = 201L, buildingName = "南区1号楼", campusId = 2L, campusName = "南校区"),
        room(id = 7L, name = "南区2_202", buildingId = 202L, buildingName = "南区2号楼", campusId = 2L, campusName = "南校区"),
    )

    private val availability = ClassroomAvailabilityContext(
        currentTime = LocalTime(10, 0),
        isToday = true,
    )

    @Test
    fun reorderOnly_changesFilterOptionOrderWhileKeepingQueriedRoomSetIdentical() {
        val filter = ClassroomFilter(campusId = 1L, onlyAvailable = true)
        val initialResolved = resolveBuildingsForCampus(catalog, campusId = 1L, layout = ClassroomBuildingLayout())
        assertEquals(listOf(101L, 102L, 103L, 104L, 105L), initialResolved.visible.map(ClassroomBuilding::id))

        val editor = ClassroomBuildingEditorDraft.create(catalog, campusId = 1L, layout = ClassroomBuildingLayout())
            .moveVisible(0, 4)
            .moveVisible(0, 4)
            .moveVisible(0, 4)
            .moveVisible(0, 4)
        val committed = commitBuildingEditorDraft(
            editorDraft = editor,
            existingLayout = ClassroomBuildingLayout(),
            catalog = catalog,
            draftFilter = filter,
            appliedFilter = filter,
        )

        val reorderedResolved = resolveBuildingsForCampus(catalog, campusId = 1L, layout = committed.layout)
        assertEquals(listOf(105L, 101L, 102L, 103L, 104L), reorderedResolved.visible.map(ClassroomBuilding::id))
        assertTrue(reorderedResolved.hidden.isEmpty())

        val defaultScope = resolveBuildingQueryScope(catalog, filter, ClassroomBuildingLayout())
        val reorderedScope = resolveBuildingQueryScope(catalog, filter, committed.layout)
        assertEquals(ClassroomBuildingQueryScope.Unrestricted, defaultScope)
        assertEquals(ClassroomBuildingQueryScope.Unrestricted, reorderedScope)

        val defaultRooms = filterClassrooms(
            items = rooms,
            filter = filter,
            availability = availability,
            buildingProjection = ClassroomBuildingProjection(scope = defaultScope),
        )
        val reorderedRooms = filterClassrooms(
            items = rooms,
            filter = filter,
            availability = availability,
            buildingProjection = ClassroomBuildingProjection(
                scope = reorderedScope,
                orderedIds = committed.layout.orderedIds,
            ),
        )
        assertEquals(defaultRooms.map(ClassroomItem::id).toSet(), reorderedRooms.map(ClassroomItem::id).toSet())
        assertEquals(listOf(105L, 101L, 102L, 103L, 104L), reorderedRooms.map(ClassroomItem::buildingId))
    }

    @Test
    fun queryScope_handlesHiddenWithoutSelection_hiddenWithSelection_andHidingLastSelected() {
        val layoutWithHidden = ClassroomBuildingLayout(hiddenIds = setOf(101L, 102L))

        val campusOnlyFilter = ClassroomFilter(campusId = 1L)
        val campusScope = resolveBuildingQueryScope(catalog, campusOnlyFilter, layoutWithHidden)
        assertEquals(ClassroomBuildingQueryScope.Only(setOf(103L, 104L, 105L)), campusScope)
        val campusRooms = filterClassrooms(
            items = rooms,
            filter = campusOnlyFilter,
            availability = availability,
            buildingProjection = ClassroomBuildingProjection(scope = campusScope),
        )
        assertEquals(setOf(103L, 104L, 105L), campusRooms.map(ClassroomItem::buildingId).toSet())

        val allCampusesFilter = ClassroomFilter(campusId = null)
        val allCampusesScope = resolveBuildingQueryScope(catalog, allCampusesFilter, layoutWithHidden)
        assertEquals(ClassroomBuildingQueryScope.Only(setOf(103L, 104L, 105L, 201L, 202L)), allCampusesScope)
        val allCampusesRooms = filterClassrooms(
            items = rooms,
            filter = allCampusesFilter,
            availability = availability,
            buildingProjection = ClassroomBuildingProjection(scope = allCampusesScope),
        )
        assertEquals(setOf(103L, 104L, 105L, 201L, 202L), allCampusesRooms.map(ClassroomItem::buildingId).toSet())

        val mixedFilter = ClassroomFilter(campusId = 1L, buildingIds = setOf(101L, 103L))
        val mixedScope = resolveBuildingQueryScope(catalog, mixedFilter, layoutWithHidden)
        assertEquals(ClassroomBuildingQueryScope.Only(setOf(103L)), mixedScope)
        val mixedRooms = filterClassrooms(
            items = rooms,
            filter = mixedFilter,
            availability = availability,
            buildingProjection = ClassroomBuildingProjection(scope = mixedScope),
        )
        assertEquals(listOf(3L), mixedRooms.map(ClassroomItem::id))

        val lastCheckedHiddenFilter = ClassroomFilter(campusId = 1L, buildingIds = setOf(101L))
        val fallbackScope = resolveBuildingQueryScope(catalog, lastCheckedHiddenFilter, layoutWithHidden)
        assertEquals(ClassroomBuildingQueryScope.Only(setOf(103L, 104L, 105L)), fallbackScope)

        val allMainHidden = ClassroomBuildingLayout(hiddenIds = setOf(101L, 102L, 103L, 104L, 105L))
        val emptyScope = resolveBuildingQueryScope(catalog, lastCheckedHiddenFilter, allMainHidden)
        assertEquals(ClassroomBuildingQueryScope.Empty, emptyScope)
        assertNull(lastCheckedHiddenFilter.copy(floors = setOf(2)).forServerQuery(emptyScope))
        assertNull(lastCheckedHiddenFilter.forServerQuery(emptyScope))
        val emptyRooms = filterClassrooms(
            items = rooms,
            filter = lastCheckedHiddenFilter,
            availability = availability,
            buildingProjection = ClassroomBuildingProjection(scope = emptyScope),
        )
        assertTrue(emptyRooms.isEmpty())
    }

    @Test
    fun hideCheckedThenRestore_keepsUncheckedOnSaveAndPreservesOtherDraftConditions() {
        val appliedFilter = ClassroomFilter(
            campusId = 1L,
            buildingIds = setOf(101L, 102L),
            floors = setOf(1),
        )
        val draftFilter = ClassroomFilter(
            campusId = 1L,
            buildingIds = setOf(101L, 103L),
            floors = setOf(3),
            minSeats = 50,
            maxSeats = 120,
            timeFilter = ClassroomTimeFilter.Periods(setOf(3, 4)),
            onlyAvailable = false,
        )
        val editor = ClassroomBuildingEditorDraft.create(catalog, campusId = 1L, layout = ClassroomBuildingLayout())
            .hide(101L)
            .restore(101L)
        val committed = commitBuildingEditorDraft(
            editorDraft = editor,
            existingLayout = ClassroomBuildingLayout(),
            catalog = catalog,
            draftFilter = draftFilter,
            appliedFilter = appliedFilter,
        )

        assertEquals(ClassroomBuildingLayout(), committed.layout)
        assertEquals(setOf(103L), committed.draftFilter.buildingIds)
        assertEquals(setOf(102L), committed.appliedFilter.buildingIds)
        assertEquals(setOf(3), committed.draftFilter.floors)
        assertEquals(50, committed.draftFilter.minSeats)
        assertEquals(120, committed.draftFilter.maxSeats)
        assertEquals(ClassroomTimeFilter.Periods(setOf(3, 4)), committed.draftFilter.timeFilter)
        assertFalse(committed.draftFilter.onlyAvailable)
        assertEquals(setOf(1), committed.appliedFilter.floors)
        assertNull(committed.appliedFilter.minSeats)
    }

    @Test
    fun hideThenRestoreInLaterEdit_keepsCatalogOrderUnsaved() {
        val hiddenLayout = mergeEditedBuildingLayout(
            existingLayout = ClassroomBuildingLayout(),
            catalog = catalog,
            campusId = 1L,
            editorDraft = ClassroomBuildingEditorDraft.create(catalog, 1L, ClassroomBuildingLayout()).hide(101L),
        )
        val restoredDraft = ClassroomBuildingEditorDraft.create(catalog, 1L, hiddenLayout).restore(101L)
        val restoredLayout = mergeEditedBuildingLayout(hiddenLayout, catalog, 1L, restoredDraft)

        assertEquals(ClassroomBuildingLayout(hiddenIds = setOf(101L)), hiddenLayout)
        assertEquals(listOf(101L, 102L, 103L, 104L, 105L), restoredDraft.visibleIds)
        assertEquals(ClassroomBuildingLayout(), restoredLayout)
    }

    @Test
    fun hideAndRestoreWithoutDragging_keepsSavedOrder() {
        val savedLayout = ClassroomBuildingLayout(orderedIds = listOf(202L, 201L, 103L, 101L, 102L, 104L, 105L))
        val editor = ClassroomBuildingEditorDraft.create(catalog, campusId = 1L, layout = savedLayout)
            .hide(101L)
            .restore(101L)
            .hide(104L)

        val merged = mergeEditedBuildingLayout(savedLayout, catalog, 1L, editor)

        assertEquals(ClassroomBuildingLayout(orderedIds = savedLayout.orderedIds, hiddenIds = setOf(104L)), merged)
    }

    @Test
    fun save_dropsBuildingsMissingFromCatalog() {
        val savedLayout = ClassroomBuildingLayout(
            orderedIds = listOf(999L, 103L, 101L, 102L, 104L, 105L, 201L, 202L),
            hiddenIds = setOf(998L, 201L),
        )
        val editor = ClassroomBuildingEditorDraft.create(catalog, campusId = 1L, layout = savedLayout).hide(102L)

        val merged = mergeEditedBuildingLayout(savedLayout, catalog, 1L, editor)

        assertEquals(
            ClassroomBuildingLayout(
                orderedIds = listOf(103L, 101L, 102L, 104L, 105L, 201L, 202L),
                hiddenIds = setOf(201L, 102L),
            ),
            merged,
        )
    }

    @Test
    fun restoreAfterDragging_returnsBuildingToItsSlot() {
        val layout = ClassroomBuildingLayout(hiddenIds = setOf(102L))
        val editor = ClassroomBuildingEditorDraft.create(catalog, campusId = 1L, layout = layout)
            .moveVisible(0, 1)
            .restore(102L)

        assertEquals(listOf(102L, 103L, 101L, 104L, 105L), editor.visibleIds)
        assertEquals(
            listOf(102L, 103L, 101L, 104L, 105L, 201L, 202L),
            mergeEditedBuildingLayout(layout, catalog, 1L, editor).orderedIds,
        )
    }

    @Test
    fun resetSelection_clearsLayoutAndBuildingChecksWhileKeepingOtherConditions() {
        val draftFilter = ClassroomFilter(
            campusId = 1L,
            buildingIds = setOf(102L),
            floors = setOf(2),
            minSeats = 40,
            timeFilter = ClassroomTimeFilter.Periods(setOf(1, 2)),
        )
        val appliedFilter = ClassroomFilter(
            campusId = 1L,
            buildingIds = setOf(103L),
            floors = setOf(1),
        )

        val resetResult = resetBuildingSelection(draftFilter = draftFilter, appliedFilter = appliedFilter)
        assertEquals(ClassroomBuildingLayout(), resetResult.layout)
        assertTrue(resetResult.draftFilter.buildingIds.isEmpty())
        assertTrue(resetResult.appliedFilter.buildingIds.isEmpty())
        assertEquals(1L, resetResult.draftFilter.campusId)
        assertEquals(setOf(2), resetResult.draftFilter.floors)
        assertEquals(40, resetResult.draftFilter.minSeats)
        assertEquals(ClassroomTimeFilter.Periods(setOf(1, 2)), resetResult.draftFilter.timeFilter)
        assertEquals(1L, resetResult.appliedFilter.campusId)
        assertEquals(setOf(1), resetResult.appliedFilter.floors)
    }

    @Test
    fun preferencesPersistence_saveAndResetRoundTripAcrossRestart() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val firstDir = "/prefs-save".toPath()
        val reopenedDir = "/prefs-reopen".toPath()
        val afterResetDir = "/prefs-after-reset".toPath()

        val firstFs = FakeFileSystem()
        val firstRepo = AppPreferencesRepository(
            JsonDataStoreFactory(firstDir, firstFs, backgroundScope, dispatcher),
        )
        val customLayout = ClassroomBuildingLayout(
            orderedIds = listOf(103L, 101L, 102L),
            hiddenIds = setOf(102L),
        )
        firstRepo.update { current ->
            current.copy(
                classroomBuildingOrder = customLayout.orderedIds,
                hiddenClassroomBuildingIds = customLayout.hiddenIds,
            )
        }
        val savedJson = firstFs.source(firstDir / "app_preferences.json").buffer().use { it.readUtf8() }

        val reopenedFs = FakeFileSystem().apply {
            createDirectories(reopenedDir)
            sink(reopenedDir / "app_preferences.json").buffer().use { it.writeUtf8(savedJson) }
        }
        val reopenedRepo = AppPreferencesRepository(
            JsonDataStoreFactory(reopenedDir, reopenedFs, backgroundScope, dispatcher),
        )
        assertEquals(customLayout, reopenedRepo.preferences.first().classroomBuildingLayout)

        reopenedRepo.update { current ->
            current.copy(
                classroomBuildingOrder = emptyList(),
                hiddenClassroomBuildingIds = emptySet(),
            )
        }
        val resetJson = reopenedFs.source(reopenedDir / "app_preferences.json").buffer().use { it.readUtf8() }
        val afterResetFs = FakeFileSystem().apply {
            createDirectories(afterResetDir)
            sink(afterResetDir / "app_preferences.json").buffer().use { it.writeUtf8(resetJson) }
        }
        val afterResetRepo = AppPreferencesRepository(
            JsonDataStoreFactory(afterResetDir, afterResetFs, backgroundScope, dispatcher),
        )
        assertEquals(ClassroomBuildingLayout(), afterResetRepo.preferences.first().classroomBuildingLayout)
    }

    @Test
    fun catalogUpdates_preserveCustomOrderAndShowNewBuildings() {
        val savedLayout = ClassroomBuildingLayout(
            orderedIds = listOf(103L, 101L, 102L),
            hiddenIds = setOf(102L),
        )
        val updatedCatalog = ClassroomCatalogData(
            campuses = catalog.campuses,
            buildings = listOf(
                ClassroomBuilding(id = 101L, name = "甲楼（新名）", campusId = 1L),
                ClassroomBuilding(id = 102L, name = "乙楼", campusId = 1L),
                ClassroomBuilding(id = 103L, name = "丙楼", campusId = 1L),
                ClassroomBuilding(id = 106L, name = "己楼（新增）", campusId = 1L),
            ),
        )
        val resolvedAfterUpdate = resolveBuildingsForCampus(
            catalog = updatedCatalog,
            campusId = 1L,
            layout = savedLayout,
        )
        assertEquals(listOf(103L, 101L, 106L), resolvedAfterUpdate.visible.map(ClassroomBuilding::id))
        assertEquals("甲楼（新名）", resolvedAfterUpdate.visible[1].name)
        assertEquals(listOf(102L), resolvedAfterUpdate.hidden.map(ClassroomBuilding::id))
    }

    private fun room(
        id: Long,
        name: String,
        buildingId: Long,
        buildingName: String,
        campusId: Long,
        campusName: String,
    ) = ClassroomItem(
        id = id,
        code = "C$id",
        name = name,
        buildingId = buildingId,
        buildingName = buildingName,
        campusId = campusId,
        campusName = campusName,
    )
}
