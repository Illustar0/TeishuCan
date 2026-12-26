package com.illustar0.teishucan.ui.component

import com.illustar0.zzu.Decimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
        assertEquals(Decimal.parse("10"), parseRechargeAmountYuan("10"))
        assertEquals(Decimal.parse("10"), parseRechargeAmountYuan("10."))
        assertEquals(Decimal.parse("0.01"), parseRechargeAmountYuan("0.01"))
        assertEquals(Decimal.parse("12.50"), parseRechargeAmountYuan("12.50"))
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

    @Test
    fun formatYuan_formatsGroupingFixedScaleAndHalfEvenRounding() {
        assertEquals("¥0.00", formatYuan(Decimal.ZERO))
        assertEquals("¥10.00", formatYuan(Decimal.parse("10")))
        assertEquals("¥56.78", formatYuan(Decimal.parse("56.78")))
        assertEquals("¥1,234,567.50", formatYuan(Decimal.parse("1234567.5")))
        assertEquals("-¥5.20", formatYuan(Decimal.parse("-5.2")))
        assertEquals("¥1.22", formatYuan(Decimal.parse("1.225")))
        assertEquals("¥1.24", formatYuan(Decimal.parse("1.235")))
        assertEquals("¥10.00", formatYuan(Decimal.parse("9.995")))
    }

    @Test
    fun splitYuan_separatesCurrencySignPrefixFromGroupedTwoDecimalDigits() {
        assertEquals(FormattedYuan(prefix = "¥", amount = "0.00"), splitYuan(Decimal.ZERO))
        assertEquals(FormattedYuan(prefix = "¥", amount = "56.78"), splitYuan(Decimal.parse("56.78")))
        assertEquals(FormattedYuan(prefix = "¥", amount = "1,248.50"), splitYuan(Decimal.parse("1248.5")))
        assertEquals(FormattedYuan(prefix = "-¥", amount = "5.20"), splitYuan(Decimal.parse("-5.2")))
        assertEquals(FormattedYuan(prefix = "¥", amount = "10.00"), splitYuan(Decimal.parse("9.995")))
    }
}
