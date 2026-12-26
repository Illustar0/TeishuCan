package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StartDestinationUrlTest {
    @Test
    fun fromUrl_mapsKnownHostsAndIgnoresCasePathsAndQueries() {
        assertEquals(StartDestination.Timetable, StartDestination.fromUrl("teishucan://timetable"))
        assertEquals(StartDestination.Timetable, StartDestination.fromUrl("TEISHUCAN://Timetable?from=widget"))
        assertEquals(StartDestination.Home, StartDestination.fromUrl("teishucan://home/today"))
        assertEquals(StartDestination.Services, StartDestination.fromUrl("teishucan://services"))
    }

    @Test
    fun fromUrl_rejectsOtherSchemesAndUnknownHosts() {
        assertNull(StartDestination.fromUrl("https://teishucan.example/timetable"))
        assertNull(StartDestination.fromUrl("teishucan://home/campus-card-recharge"))
        assertNull(StartDestination.fromUrl("teishucan://unknown"))
        assertNull(StartDestination.fromUrl("teishucan://"))
    }
}
