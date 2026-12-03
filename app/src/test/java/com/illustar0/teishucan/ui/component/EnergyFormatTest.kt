package com.illustar0.teishucan.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class EnergyFormatTest {
    @Test
    fun formatKilowattHours_trimsTrailingZerosAndRoundsToTwoDecimals() {
        assertEquals("0", formatKilowattHours(0.0))
        assertEquals("0", formatKilowattHours(-0.001))
        assertEquals("12", formatKilowattHours(12.0))
        assertEquals("12.5", formatKilowattHours(12.50))
        assertEquals("12.35", formatKilowattHours(12.346))
        assertEquals("1,234.56", formatKilowattHours(1234.56))
        assertEquals("-3.2", formatKilowattHours(-3.204))
    }

    @Test
    fun formatByteSize_scalesAcrossUnitsWithOneDecimal() {
        assertEquals("0 B", formatByteSize(0L))
        assertEquals("512 B", formatByteSize(512L))
        assertEquals("1 KB", formatByteSize(1024L))
        assertEquals("1.5 KB", formatByteSize(1536L))
        assertEquals("2.5 MB", formatByteSize(2L * 1024L * 1024L + 512L * 1024L))
        assertEquals("1.2 GB", formatByteSize(1_288_490_189L))
    }
}
