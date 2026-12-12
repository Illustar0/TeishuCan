package com.illustar0.teishucan.ui.settings

import com.illustar0.teishucan.domain.avatarShortName
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsAvatarTest {
    @Test
    fun avatarShortName_extractsExpectedLabelAcrossNameShapes() {
        assertEquals("知夏", avatarShortName("林知夏"))
        assertEquals("知夏", avatarShortName("欧阳知夏"))
        assertEquals("李明", avatarShortName("李明"))
        assertEquals("A", avatarShortName("alice smith"))
        assertEquals("", avatarShortName("   "))
    }
}
