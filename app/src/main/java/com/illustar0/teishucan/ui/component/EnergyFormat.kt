package com.illustar0.teishucan.ui.component

import kotlin.math.abs
import kotlin.math.roundToLong

private const val HundredScale = 100.0
private const val HundredLong = 100L
private const val TenLong = 10L
private const val GroupSize = 3

private const val KiB = 1024L
private const val MiB = KiB * 1024L
private const val GiB = MiB * 1024L
private const val OneDecimalScale = 10.0
private const val OneDecimalInt = 10L

fun formatKilowattHours(kilowattHours: Double): String {
    if (!kilowattHours.isFinite()) return kilowattHours.toString()
    val scaled = (kilowattHours * HundredScale).roundToLong()
    if (scaled == 0L) return "0"
    val sign = if (scaled < 0L) "-" else ""
    val absScaled = abs(scaled)
    val integerPart = formatGroupedDigits(absScaled / HundredLong)
    val fraction = absScaled % HundredLong
    return when {
        fraction == 0L -> "$sign$integerPart"
        fraction % TenLong == 0L -> "$sign$integerPart.${fraction / TenLong}"
        else -> "$sign$integerPart.${fraction.toString().padStart(2, '0')}"
    }
}

fun formatByteSize(bytes: Long): String {
    val clamped = bytes.coerceAtLeast(0L)
    return when {
        clamped < KiB -> "$clamped B"
        clamped < MiB -> "${formatOneDecimal(clamped.toDouble() / KiB)} KB"
        clamped < GiB -> "${formatOneDecimal(clamped.toDouble() / MiB)} MB"
        else -> "${formatOneDecimal(clamped.toDouble() / GiB)} GB"
    }
}

private fun formatOneDecimal(value: Double): String {
    val tenths = (value * OneDecimalScale).roundToLong()
    val whole = tenths / OneDecimalInt
    val decimal = tenths % OneDecimalInt
    return if (decimal == 0L) whole.toString() else "$whole.$decimal"
}

private fun formatGroupedDigits(nonNegativeValue: Long): String {
    val digits = nonNegativeValue.toString()
    if (digits.length <= GroupSize) return digits
    return buildString(digits.length + (digits.length - 1) / GroupSize) {
        digits.forEachIndexed { index, ch ->
            if (index > 0 && (digits.length - index) % GroupSize == 0) append(',')
            append(ch)
        }
    }
}
