package com.illustar0.teishucan.platform

internal interface TextCollationKey : Comparable<TextCollationKey>

internal fun interface TextCollator {
    fun keyOf(text: String): TextCollationKey
}

internal expect fun newChineseTextCollator(): TextCollator
