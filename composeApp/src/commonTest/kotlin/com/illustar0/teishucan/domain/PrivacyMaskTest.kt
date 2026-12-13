package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class PrivacyMaskTest {
    private val sampleAccount = AccountState.SignedIn(
        account = "202300140821",
        profile = StudentProfile(
            name = "林知夏",
            faculty = "计算机与人工智能学院",
            identityType = "本科生",
            uid = "202300140821",
        ),
    )

    @Test
    fun maskedWith_none_preservesRealIdentityAndAllowsPortrait() {
        val displayed = sampleAccount.maskedWith(PrivacyMask.None) {
            fail("Role resolver should not be called when privacy mask is disabled")
        }

        assertFalse(PrivacyMask.None.isEnabled)
        assertEquals("202300140821", displayed.account)
        assertEquals(sampleAccount.profile, displayed.profile)
        assertEquals("知夏", displayed.avatarLabel)
        assertTrue(displayed.canShowPortrait)
    }

    @Test
    fun maskedWith_rolePreset_replacesNameAndFacultyWhilePreservingIdentityType() {
        val displayed = sampleAccount.maskedWith(PrivacyMask.Rover) { mask ->
            assertEquals(PrivacyMask.Rover, mask)
            PrivacyDisguise(name = "漂泊者", faculty = "拉贝尔学部")
        }

        assertTrue(PrivacyMask.Rover.isEnabled)
        assertEquals("********", displayed.account)
        assertEquals("漂泊者", displayed.profile.name)
        assertEquals("拉贝尔学部", displayed.profile.faculty)
        assertEquals("本科生", displayed.profile.identityType)
        assertNull(displayed.profile.uid)
        assertEquals("漂泊", displayed.avatarLabel)
        assertFalse(displayed.canShowPortrait)
    }

    @Test
    fun maskedWith_englishRolePreset_usesUppercaseInitialForAvatarLabel() {
        val displayed = sampleAccount.maskedWith(PrivacyMask.Rover) {
            PrivacyDisguise(name = "Rover", faculty = "Rabelle College")
        }

        assertEquals("Rover", displayed.profile.name)
        assertEquals("Rabelle College", displayed.profile.faculty)
        assertEquals("R", displayed.avatarLabel)
        assertFalse(displayed.canShowPortrait)
    }

    @Test
    fun maskedWith_symbolMasks_useFixedLengthRegardlessOfRealTextLength() {
        val shortAccount = AccountState.SignedIn(
            account = "1001",
            profile = StudentProfile(
                name = "李明",
                faculty = "文学院",
                identityType = "研究生",
                uid = "1001",
            ),
        )

        val asterisksFromLong = sampleAccount.maskedWith(PrivacyMask.Asterisks) {
            fail("Role resolver should not be called for Asterisks")
        }
        val asterisksFromShort = shortAccount.maskedWith(PrivacyMask.Asterisks) {
            fail("Role resolver should not be called for Asterisks")
        }
        assertEquals("***", asterisksFromLong.profile.name)
        assertEquals("******", asterisksFromLong.profile.faculty)
        assertEquals("********", asterisksFromLong.account)
        assertEquals("*", asterisksFromLong.avatarLabel)
        assertFalse(asterisksFromLong.canShowPortrait)
        assertNull(asterisksFromLong.profile.uid)
        assertEquals(asterisksFromLong.profile.name, asterisksFromShort.profile.name)
        assertEquals(asterisksFromLong.profile.faculty, asterisksFromShort.profile.faculty)
        assertEquals(asterisksFromLong.account, asterisksFromShort.account)

        val redactedFromLong = sampleAccount.maskedWith(PrivacyMask.Redacted) {
            fail("Role resolver should not be called for Redacted")
        }
        val redactedFromShort = shortAccount.maskedWith(PrivacyMask.Redacted) {
            fail("Role resolver should not be called for Redacted")
        }
        assertEquals("▇▇▇", redactedFromLong.profile.name)
        assertEquals("▇▇▇▇▇", redactedFromLong.profile.faculty)
        assertEquals("▇▇▇▇▇▇", redactedFromLong.account)
        assertEquals("▇", redactedFromLong.avatarLabel)
        assertFalse(redactedFromLong.canShowPortrait)
        assertNull(redactedFromLong.profile.uid)
        assertEquals(redactedFromLong.profile.name, redactedFromShort.profile.name)
        assertEquals(redactedFromLong.profile.faculty, redactedFromShort.profile.faculty)
        assertEquals(redactedFromLong.account, redactedFromShort.account)
    }

    @Test
    fun maskedWith_avatarMaskDisabled_preservesPortraitAndRealAvatarLabel() {
        val displayed = sampleAccount.maskedWith(mask = PrivacyMask.Rover, isAvatarMasked = false) {
            PrivacyDisguise(name = "漂泊者", faculty = "拉贝尔学部")
        }

        assertEquals("********", displayed.account)
        assertEquals("漂泊者", displayed.profile.name)
        assertEquals("拉贝尔学部", displayed.profile.faculty)
        assertEquals("知夏", displayed.avatarLabel)
        assertTrue(displayed.canShowPortrait)
    }

    @Test
    fun effectiveTimetableDisguise_requiresBothPrivacyMaskAndTimetableToggle() {
        assertNull(
            AppPreferences(privacyMask = PrivacyMask.None, isTimetableRandomized = true).effectiveTimetableDisguise,
        )
        assertNull(
            AppPreferences(privacyMask = PrivacyMask.Rover, isTimetableRandomized = false).effectiveTimetableDisguise,
        )
        assertEquals(
            TimetableDisguise(mask = PrivacyMask.Rover, seed = 42L),
            AppPreferences(
                privacyMask = PrivacyMask.Rover,
                isTimetableRandomized = true,
                timetableRandomSeed = 42L,
            ).effectiveTimetableDisguise,
        )
    }

    @Test
    fun disguiseAvatarShortName_extractsLeadingRootForChineseTitles() {
        assertEquals("旅行", disguiseAvatarShortName("旅行者"))
        assertEquals("漂泊", disguiseAvatarShortName("漂泊者"))
        assertEquals("鉴定", disguiseAvatarShortName("鉴定师"))
        assertEquals("开拓", disguiseAvatarShortName("开拓者"))
        assertEquals("法厄", disguiseAvatarShortName("法厄同"))
        assertEquals("舰长", disguiseAvatarShortName("舰长"))
        assertEquals("博士", disguiseAvatarShortName("博士"))
        assertEquals("管理", disguiseAvatarShortName("管理员"))
    }
}
