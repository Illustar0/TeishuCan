package com.illustar0.teishucan.ui.component

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.byValue
import com.illustar0.zzu.Decimal

private const val MaxRechargeAmountDigits = 6
private const val MaxRechargeFractionDigits = 2
private const val GroupingSize = 3
private const val HalfDigit = '5'

/** 仅接受无前导 0 的正整数输入（单独输入 `0` 时清空），最多保留 [maxDigits] 位数字。 */
fun positiveIntInput(maxDigits: Int): InputTransformation = InputTransformation.byValue { _, proposed ->
    proposed.filter { it in '0'..'9' }
        .dropWhile { it == '0' }
        .take(maxDigits)
}

/** 规范化人民币金额输入：最多 [MaxRechargeAmountDigits] 位整数和 [MaxRechargeFractionDigits] 位小数。 */
internal fun sanitizeRechargeAmount(input: CharSequence): String {
    val dotIndex = input.indexOf('.')
    return if (dotIndex < 0) {
        val digits = input.filter { it in '0'..'9' }
        if (digits.isEmpty()) {
            ""
        } else {
            digits.dropWhile { it == '0' }.take(MaxRechargeAmountDigits).ifEmpty { "0" }.toString()
        }
    } else {
        val integerPart = input.subSequence(0, dotIndex)
            .filter { it in '0'..'9' }
            .dropWhile { it == '0' }
            .take(MaxRechargeAmountDigits)
            .ifEmpty { "0" }
        val fractionPart = input.subSequence(dotIndex + 1, input.length)
            .filter { it in '0'..'9' }
            .take(MaxRechargeFractionDigits)
        "$integerPart.$fractionPart"
    }
}

val RechargeAmountInput = InputTransformation.byValue { _, proposed ->
    sanitizeRechargeAmount(proposed)
}

/** 解析大于 0 且最多两位小数的充值金额（元）；不合法或含指数记法时返回 null。 */
fun parseRechargeAmountYuan(input: CharSequence): Decimal? {
    val text = input.toString()
    if (text.isEmpty() || text.any { it != '.' && it !in '0'..'9' }) return null
    val parsed = try {
        Decimal.parse(text)
    } catch (_: NumberFormatException) {
        return null
    }
    return parsed.takeIf { it > Decimal.ZERO && it.scale in 0..MaxRechargeFractionDigits }
}

/** 拆分后的人民币符号前缀 [prefix]（`¥` 或 `-¥`）与带千分位两位小数的金额数字 [amount]。 */
data class FormattedYuan(val prefix: String, val amount: String)

/** 将人民币金额拆分为符号前缀与数值主体，便于小组件将 `¥` 与大号数字按基线独立排版。 */
fun splitYuan(amount: Decimal): FormattedYuan {
    val isNegative = amount < Decimal.ZERO
    val plain = (if (isNegative) -amount else amount).toPlainString()
    val dotIndex = plain.indexOf('.')
    val rawInt = if (dotIndex < 0) plain else plain.substring(0, dotIndex)
    val rawFrac = if (dotIndex < 0) "" else plain.substring(dotIndex + 1)
    val (roundedInt, roundedFrac) = roundToTwoDecimalsHalfEven(rawInt, rawFrac)
    val groupedInt = groupThousands(roundedInt)
    return FormattedYuan(
        prefix = if (isNegative) "-¥" else "¥",
        amount = "$groupedInt.$roundedFrac",
    )
}

/** 校园卡以人民币计价，无论界面语言都按中国大陆的人民币格式（`¥1,234.50`）显示。 */
fun formatYuan(amount: Decimal): String {
    val parts = splitYuan(amount)
    return "${parts.prefix}${parts.amount}"
}

private fun roundToTwoDecimalsHalfEven(intPart: String, fracPart: String): Pair<String, String> {
    if (fracPart.length <= MaxRechargeFractionDigits) {
        return intPart to fracPart.padEnd(MaxRechargeFractionDigits, '0')
    }
    val kept = intPart + fracPart.substring(0, MaxRechargeFractionDigits)
    val guard = fracPart[MaxRechargeFractionDigits]
    val hasStickyRemainder = fracPart.drop(MaxRechargeFractionDigits + 1).any { it != '0' }
    val lastKeptIsOdd = (kept.last() - '0') % 2 == 1
    val shouldRoundUp = guard > HalfDigit || (guard == HalfDigit && (hasStickyRemainder || lastKeptIsOdd))
    val roundedDigits = if (shouldRoundUp) incrementDigits(kept) else kept
    val padded = roundedDigits.padStart(MaxRechargeFractionDigits + 1, '0')
    val split = padded.length - MaxRechargeFractionDigits
    return padded.substring(0, split) to padded.substring(split)
}

private fun incrementDigits(digits: String): String {
    val chars = digits.toCharArray()
    for (index in chars.indices.reversed()) {
        if (chars[index] < '9') {
            chars[index] = chars[index] + 1
            return chars.concatToString()
        }
        chars[index] = '0'
    }
    return "1${chars.concatToString()}"
}

private fun groupThousands(intDigits: String): String {
    if (intDigits.length <= GroupingSize) return intDigits
    return buildString(intDigits.length + (intDigits.length - 1) / GroupingSize) {
        intDigits.forEachIndexed { index, ch ->
            if (index > 0 && (intDigits.length - index) % GroupingSize == 0) append(',')
            append(ch)
        }
    }
}
