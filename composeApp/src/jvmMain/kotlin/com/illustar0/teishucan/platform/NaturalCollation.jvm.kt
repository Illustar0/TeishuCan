package com.illustar0.teishucan.platform

import java.text.CollationKey
import java.text.Collator
import java.util.Locale

private class JvmCollationKey(val delegate: CollationKey) : TextCollationKey {
    override fun compareTo(other: TextCollationKey): Int =
        delegate.compareTo((other as JvmCollationKey).delegate)
}

internal actual fun newChineseTextCollator(): TextCollator {
    val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
    return TextCollator { text -> JvmCollationKey(collator.getCollationKey(text)) }
}
