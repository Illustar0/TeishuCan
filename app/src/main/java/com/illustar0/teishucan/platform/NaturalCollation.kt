package com.illustar0.teishucan.platform

import java.text.CollationKey
import java.text.Collator
import java.util.Locale

internal interface TextCollationKey : Comparable<TextCollationKey>

internal fun interface TextCollator {
    fun keyOf(text: String): TextCollationKey
}

private class JvmCollationKey(val delegate: CollationKey) : TextCollationKey {
    override fun compareTo(other: TextCollationKey): Int =
        delegate.compareTo((other as JvmCollationKey).delegate)
}

internal fun newChineseTextCollator(): TextCollator {
    val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
    return TextCollator { text -> JvmCollationKey(collator.getCollationKey(text)) }
}
