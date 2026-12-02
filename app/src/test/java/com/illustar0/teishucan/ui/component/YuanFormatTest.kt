package com.illustar0.teishucan.ui.component

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YuanFormatTest {
    @Test
    fun sanitizeRechargeAmount_allowsUpToTwoDecimalPlaces() {
        assertEquals("12.34", sanitizeRechargeAmount("12.34"))
        assertEquals("12.34", sanitizeRechargeAmount("12.345"))
        assertEquals("0.5", sanitizeRechargeAmount("0.5"))
        assertEquals("0.01", sanitizeRechargeAmount("0.01"))
    }

    @Test
    fun sanitizeRechargeAmount_normalizesLeadingDotAndZeros() {
        assertEquals("", sanitizeRechargeAmount(""))
        assertEquals("0", sanitizeRechargeAmount("0"))
        assertEquals("0", sanitizeRechargeAmount("000"))
        assertEquals("5", sanitizeRechargeAmount("05"))
        assertEquals("0.", sanitizeRechargeAmount("."))
        assertEquals("0.5", sanitizeRechargeAmount(".5"))
        assertEquals("0.5", sanitizeRechargeAmount("00.5"))
    }

    @Test
    fun sanitizeRechargeAmount_stripsExtraDotsAndNonDigits() {
        assertEquals("12.34", sanitizeRechargeAmount("12.3.4"))
        assertEquals("12.3", sanitizeRechargeAmount("12.3."))
        assertEquals("12.3", sanitizeRechargeAmount("a12b.3c"))
    }

    @Test
    fun sanitizeRechargeAmount_capsIntegerPartToSixDigits() {
        assertEquals("123456", sanitizeRechargeAmount("1234567"))
        assertEquals("123456.78", sanitizeRechargeAmount("1234567.789"))
    }

    @Test
    fun parseRechargeAmountYuan_acceptsPositiveUpToTwoDecimalPlaces() {
        assertEquals(BigDecimal("10"), parseRechargeAmountYuan("10"))
        assertEquals(BigDecimal("10"), parseRechargeAmountYuan("10."))
        assertEquals(BigDecimal("0.01"), parseRechargeAmountYuan("0.01"))
        assertEquals(BigDecimal("12.50"), parseRechargeAmountYuan("12.50"))
    }

    @Test
    fun parseRechargeAmountYuan_rejectsZeroNegativeInvalidOrTooManyDecimals() {
        assertNull(parseRechargeAmountYuan(""))
        assertNull(parseRechargeAmountYuan("."))
        assertNull(parseRechargeAmountYuan("0"))
        assertNull(parseRechargeAmountYuan("0."))
        assertNull(parseRechargeAmountYuan("0.00"))
        assertNull(parseRechargeAmountYuan("-1.5"))
        assertNull(parseRechargeAmountYuan("1.234"))
        assertNull(parseRechargeAmountYuan("1e2"))
    }
}
