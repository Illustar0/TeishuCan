package com.illustar0.teishucan.ui.classrooms

import com.illustar0.teishucan.domain.ClassroomFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class ClassroomLoadCommandsTest {
    private val dayA = LocalDate(2026, 11, 24)
    private val dayB = LocalDate(2026, 11, 25)
    private val serverFilter = ClassroomFilter(floors = setOf(2))

    @Test
    fun refreshWhileNothingIsQueryable_doesNotForceTheNextLoad() = runTest {
        val requests = flowOf(
            LoadRequest(date = dayA, filter = null, refreshNonce = 0),
            LoadRequest(date = dayA, filter = null, refreshNonce = 1),
            LoadRequest(date = dayA, filter = serverFilter, refreshNonce = 1),
        )

        val commands = requests.toLoadCommands().toList()

        assertEquals(listOf(LoadCommand(date = dayA, filter = serverFilter, force = false)), commands)
    }

    @Test
    fun refresh_forcesOnlyTheLoadIssuedForIt() = runTest {
        val requests = flowOf(
            LoadRequest(date = dayA, filter = serverFilter, refreshNonce = 0),
            LoadRequest(date = dayA, filter = serverFilter, refreshNonce = 1),
            LoadRequest(date = dayB, filter = serverFilter, refreshNonce = 1),
        )

        val commands = requests.toLoadCommands().toList()

        assertEquals(
            listOf(
                LoadCommand(date = dayA, filter = serverFilter, force = false),
                LoadCommand(date = dayA, filter = serverFilter, force = true),
                LoadCommand(date = dayB, filter = serverFilter, force = false),
            ),
            commands,
        )
    }
}
