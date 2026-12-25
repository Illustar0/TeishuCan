package com.illustar0.teishucan.ui.settings

import com.illustar0.teishucan.domain.ElectricityMeter
import com.illustar0.teishucan.domain.MeterLocation
import com.illustar0.teishucan.domain.MeterReading
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val AcMeterReading = MeterReading(
    meter = ElectricityMeter(
        id = "meter-ac",
        name = "空调",
        location = MeterLocation(meterId = "room-301", path = "柳园 / 12号楼 / 3层 / 301"),
    ),
    kilowattHours = 42.5,
)

private val LightMeterReading = MeterReading(
    meter = ElectricityMeter(
        id = "meter-light",
        name = "照明",
        location = MeterLocation(meterId = "room-302", path = "柳园 / 12号楼 / 3层 / 302"),
    ),
    kilowattHours = 18.2,
)

class ElectricityMeterPickerSheetTest {
    @Test
    fun resolveSelectedMeterIdPreservesExistingMeterSelection() {
        val selected = resolveSelectedMeterId(
            meters = listOf(AcMeterReading, LightMeterReading),
            requestedMeterId = "meter-light",
        )

        assertEquals("meter-light", selected)
    }

    @Test
    fun resolveSelectedMeterIdFallsBackToFirstMeterWhenSelectionIsMissingOrStale() {
        val meters = listOf(AcMeterReading, LightMeterReading)

        assertEquals("meter-ac", resolveSelectedMeterId(meters, requestedMeterId = null))
        assertEquals("meter-ac", resolveSelectedMeterId(meters, requestedMeterId = "deleted-meter"))
    }

    @Test
    fun resolveSelectedMeterIdReturnsNullWhenNoMetersExist() {
        assertNull(resolveSelectedMeterId(emptyList(), requestedMeterId = "meter-ac"))
    }
}
