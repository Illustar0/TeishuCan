package com.illustar0.teishucan.concurrency

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundFlowsTest {
    @Test
    fun repeatOnForeground_emitsOnUpstreamChangesAndForegroundEntriesOnly() = runTest {
        val values = MutableStateFlow("a")
        val isForeground = MutableStateFlow(false)
        val collected = mutableListOf<String>()

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            values.repeatOnForeground(isForeground).collect(collected::add)
        }

        assertEquals(listOf("a"), collected)

        isForeground.value = false
        assertEquals(listOf("a"), collected)

        isForeground.value = true
        assertEquals(listOf("a", "a"), collected)

        isForeground.value = true
        assertEquals(listOf("a", "a"), collected)

        isForeground.value = false
        assertEquals(listOf("a", "a"), collected)

        values.value = "b"
        assertEquals(listOf("a", "a", "b"), collected)

        isForeground.value = true
        assertEquals(listOf("a", "a", "b", "b"), collected)
    }
}
