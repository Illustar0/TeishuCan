package com.illustar0.teishucan.domain

import com.illustar0.zzu.Decimal
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CampusCardTest {
    @Test
    fun isLowCampusCardBalance_flagsBalancesStrictlyBelowTwentyYuanIncludingOverdraft() {
        assertTrue(isLowCampusCardBalance(Decimal.parse("19.99")))
        assertTrue(isLowCampusCardBalance(Decimal.parse("8.50")))
        assertTrue(isLowCampusCardBalance(Decimal.ZERO))
        assertTrue(isLowCampusCardBalance(Decimal.parse("-1.50")))
    }

    @Test
    fun isLowCampusCardBalance_treatsTwentyYuanAndAboveAsNormal() {
        assertFalse(isLowCampusCardBalance(Decimal.parse("20.00")))
        assertFalse(isLowCampusCardBalance(Decimal.parse("56.78")))
        assertFalse(isLowCampusCardBalance(Decimal.parse("1248.50")))
    }
}
