package com.illustar0.teishucan.platform

import platform.Foundation.NSCaseInsensitiveSearch
import platform.Foundation.NSLocale
import platform.Foundation.NSMakeRange
import platform.Foundation.NSString
import platform.Foundation.compare
import platform.Foundation.create

private val ChineseLocale = NSLocale(localeIdentifier = "zh_CN")

/** 按简体中文规则（汉字按拼音）比较，忽略大小写，与 Android 端 `Collator.SECONDARY` 强度一致。 */
private class FoundationCollationKey(private val text: String) : TextCollationKey {
    private val nativeText = NSString.create(string = text)

    override fun compareTo(other: TextCollationKey): Int = nativeText.compare(
        string = (other as FoundationCollationKey).text,
        options = NSCaseInsensitiveSearch,
        range = NSMakeRange(0u, nativeText.length),
        locale = ChineseLocale,
    ).toInt()
}

internal actual fun newChineseTextCollator(): TextCollator = TextCollator(::FoundationCollationKey)
