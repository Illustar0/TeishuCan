package com.illustar0.teishucan.ui.component

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.byValue
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private const val MaxRechargeAmountDigits = 6
private const val MaxRechargeFractionDigits = 2

/** 只保留不带前导 0 的数字，最多 [maxDigits] 位。 */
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

/** 解析大于 0 且最多两位小数的充值金额（元）；不合法时返回 null。 */
fun parseRechargeAmountYuan(input: CharSequence): BigDecimal? = input.toString()
    .toBigDecimalOrNull()
    ?.takeIf { it > BigDecimal.ZERO && it.scale() in 0..MaxRechargeFractionDigits }

/** 校园卡以人民币计价，无论界面语言都按中国大陆的人民币格式显示。 */
fun formatYuan(amount: BigDecimal): String = NumberFormat.getCurrencyInstance(Locale.CHINA).format(amount)
