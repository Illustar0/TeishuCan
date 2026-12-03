package com.illustar0.teishucan.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {
    @Test
    fun fromLanguageTags_emptyTags_followsSystem() {
        assertEquals(AppLanguage.System, AppLanguage.fromLanguageTags(""))
    }

    @Test
    fun fromLanguageTags_exactTag_matchesLanguage() {
        assertEquals(AppLanguage.English, AppLanguage.fromLanguageTags("en"))
        assertEquals(AppLanguage.Chinese, AppLanguage.fromLanguageTags("zh"))
    }

    @Test
    fun fromLanguageTags_regionAndScriptSubtags_areIgnored() {
        assertEquals(AppLanguage.English, AppLanguage.fromLanguageTags("en-US"))
        assertEquals(AppLanguage.Chinese, AppLanguage.fromLanguageTags("zh-Hans-CN"))
    }

    @Test
    fun fromLanguageTags_multipleTags_usesTheFirst() {
        assertEquals(AppLanguage.Chinese, AppLanguage.fromLanguageTags("zh-CN,en"))
    }

    @Test
    fun fromLanguageTags_unsupportedLanguage_followsSystem() {
        assertEquals(AppLanguage.System, AppLanguage.fromLanguageTags("ja-JP"))
    }
}
