package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ElectricityTest {
    @Test
    fun compactMeterLocationPath_fourLevelCampusPath_omitsRedundantFloorLevel() {
        assertEquals("柳园 12号楼 · 301", compactMeterLocationPath("柳园 / 12号楼 / 3层 / 301"))
    }

    @Test
    fun compactMeterLocationPath_threeLevelPath_keepsAreaBuildingAndRoom() {
        assertEquals("北校区 5号楼 · 214", compactMeterLocationPath("北校区 / 5号楼 / 214"))
    }

    @Test
    fun compactMeterLocationPath_twoAndSingleLevelPaths_preserveSegmentsWithoutTrailingSeparators() {
        assertEquals("柳园 · 301", compactMeterLocationPath(" 柳园 / 301 "))
        assertEquals("301", compactMeterLocationPath("301"))
        assertEquals("", compactMeterLocationPath("   "))
    }

    @Test
    fun isLowElectricity_triggersStrictlyBelowThresholdForFiniteReadings() {
        assertTrue(isLowElectricity(9.99))
        assertTrue(isLowElectricity(0.0))
        assertTrue(isLowElectricity(-1.5))
        assertFalse(isLowElectricity(10.0))
        assertFalse(isLowElectricity(42.5))
        assertFalse(isLowElectricity(Double.NaN))
        assertFalse(isLowElectricity(Double.POSITIVE_INFINITY))
    }
}
