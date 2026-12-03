package com.illustar0.teishucan.ui.settings

import com.illustar0.teishucan.platform.applyPlatformAppLanguage
import com.illustar0.teishucan.platform.currentPlatformAppLanguage

enum class AppLanguage(val languageTag: String) {
    System(""),
    Japanese("ja"),
    Chinese("zh");

    companion object {
        /** 把逗号分隔的 [languageTags] 映射到语言，忽略地区和文字子标签。 */
        fun fromLanguageTags(languageTags: String): AppLanguage {
            val language = languageTags.substringBefore(',').substringBefore('-')
            return entries.find { it.languageTag == language } ?: System
        }
    }
}

fun currentAppLanguage(): AppLanguage = currentPlatformAppLanguage()

/** 保存并应用 [language]，须在主线程调用。 */
fun applyAppLanguage(language: AppLanguage) {
    applyPlatformAppLanguage(language)
}
