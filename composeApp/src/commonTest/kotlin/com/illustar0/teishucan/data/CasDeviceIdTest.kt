package com.illustar0.teishucan.data

import kotlin.test.Test
import kotlin.test.assertEquals

class CasDeviceIdTest {
    @Test
    fun casDeviceId_androidId_keepsTheReleasedFormat() {
        assertEquals("TeishuCan(0123456789abcdef)", casDeviceId("0123456789abcdef"))
    }
}
