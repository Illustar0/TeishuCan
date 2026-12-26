package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppDeepLinkTest {
    @Test
    fun parse_mapsTopLevelAndNestedRoutesIgnoringCaseQueriesAndFragments() {
        assertEquals(AppDeepLink.Home, AppDeepLink.parse("teishucan://home"))
        assertEquals(
            AppDeepLink.CampusCardRecharge,
            AppDeepLink.parse("TEISHUCAN://Home/Campus-Card-Recharge?from=widget"),
        )
        assertEquals(AppDeepLink.Timetable, AppDeepLink.parse("teishucan://timetable"))
        assertEquals(
            AppDeepLink.Timetable,
            AppDeepLink.parse("teishucan://timetable/term/2026-1/class/42/start/2026-09-07T08:00"),
        )
        assertEquals(AppDeepLink.Services, AppDeepLink.parse("TEISHUCAN://Services?from=shortcut"))
        assertEquals(AppDeepLink.UndergradEas, AppDeepLink.parse("teishucan://services/undergrad-eas"))
        assertEquals(
            AppDeepLink.AvailableClassrooms,
            AppDeepLink.parse("teishucan://services/undergrad-eas/available-classrooms?campus=1"),
        )
        assertEquals(AppDeepLink.Settings, AppDeepLink.parse("teishucan://settings#assistant"))
        assertEquals(AppDeepLink.Electricity, AppDeepLink.parse("teishucan://settings/electricity"))
    }

    @Test
    fun parse_rejectsUnknownSchemesHostsAndAmbiguousSubpaths() {
        assertNull(AppDeepLink.parse("https://teishucan.example/timetable"))
        assertNull(AppDeepLink.parse("teishucan://"))
        assertNull(AppDeepLink.parse("teishucan://unknown"))
        assertNull(AppDeepLink.parse("teishucan://classrooms"))
        assertNull(AppDeepLink.parse("teishucan://services/eas"))
        assertNull(AppDeepLink.parse("teishucan://services/eas/classrooms"))
        assertNull(AppDeepLink.parse("teishucan://services/unknown"))
        assertNull(AppDeepLink.parse("teishucan://services/undergrad-eas/classrooms"))
        assertNull(AppDeepLink.parse("teishucan://services/undergrad-eas/unknown"))
        assertNull(AppDeepLink.parse("teishucan://home/campus-card-recharge/extra"))
        assertNull(AppDeepLink.parse("teishucan://settings/unknown"))
        assertNull(AppDeepLink.parse("timetable"))
    }

    @Test
    fun url_roundTripsThroughParse() {
        for (link in AppDeepLink.entries) {
            assertEquals(link, AppDeepLink.parse(link.url))
        }
    }
}
