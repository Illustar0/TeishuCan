package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.ClassOccurrenceId
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.domain.ColorSpec
import com.illustar0.teishucan.domain.ConflictChoice
import com.illustar0.teishucan.domain.ElectricityMeter
import com.illustar0.teishucan.domain.ExternalLinkMode
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.MeterLocation
import com.illustar0.teishucan.domain.NavigationBarStyle
import com.illustar0.teishucan.domain.PaletteStyle
import com.illustar0.teishucan.domain.PredictiveBackAnimation
import com.illustar0.teishucan.domain.PredictiveBackExitDirection
import com.illustar0.teishucan.domain.PrivacyMask
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.StartDestination
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.domain.TimetableExportReminder
import com.illustar0.teishucan.domain.TimetableExportSettings
import com.illustar0.teishucan.reminder.SavedClassReminders
import com.illustar0.zzu.cas.Tokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.builtins.ListSerializer

/**
 * 固定当前版本写在本机的格式：每份样本都必须原样读回。
 *
 * 样本里的值都不是默认值，字段或枚举改名、类型改变都会让读回的结果对不上。新增字段时把它加进样本；
 * 测试失败说明改动会丢掉用户的数据。确实要改已有的键或类型时，在 `data/migration` 里加一条迁移，
 * 把旧样本移到迁移的测试里，再把这里的样本改成新格式。
 */
class StoredFormatTest {
    @Test
    fun decode_appPreferencesSample_returnsSavedPreferences() {
        val json = """
            {"startDestination":"Timetable","externalLinkMode":"SystemBrowser",
             "isDiagnosticsEnabled":false,"isFileLoggingEnabled":true,"lastClassroomCampusId":42,
             "classroomBuildingOrder":[103,101,102],"hiddenClassroomBuildingIds":[102],
             "isAutoUpdateCheckEnabled":false,"isUpdateBadgeEnabled":false,
             "githubUpdateChannel":"Custom","customGithubProxyUrl":"https://proxy.example.com",
             "privacyMask":"Rover","isAvatarMasked":false,
             "isTimetableRandomized":true,"timetableRandomSeed":987654321}
        """

        val decoded = StoreJson.decodeFromString(AppPreferences.serializer(), json)

        val expected = AppPreferences(
            startDestination = StartDestination.Timetable,
            externalLinkMode = ExternalLinkMode.SystemBrowser,
            isDiagnosticsEnabled = false,
            isFileLoggingEnabled = true,
            lastClassroomCampusId = 42L,
            classroomBuildingOrder = listOf(103L, 101L, 102L),
            hiddenClassroomBuildingIds = setOf(102L),
            isAutoUpdateCheckEnabled = false,
            isUpdateBadgeEnabled = false,
            githubUpdateChannel = GithubUpdateChannel.Custom,
            customGithubProxyUrl = "https://proxy.example.com",
            privacyMask = PrivacyMask.Rover,
            isAvatarMasked = false,
            isTimetableRandomized = true,
            timetableRandomSeed = 987654321L,
        )
        assertEquals(expected, decoded)
    }

    @Test
    fun decode_appPreferencesWithoutBuildingLayout_defaultsToCatalogLayout() {
        val json = """
            {"startDestination":"Timetable","externalLinkMode":"SystemBrowser",
             "isDiagnosticsEnabled":false,"isFileLoggingEnabled":true,"lastClassroomCampusId":42,
             "isAutoUpdateCheckEnabled":false,"isUpdateBadgeEnabled":false,
             "githubUpdateChannel":"Custom","customGithubProxyUrl":"https://proxy.example.com"}
        """

        val decoded = StoreJson.decodeFromString(AppPreferences.serializer(), json)

        assertEquals(emptyList(), decoded.classroomBuildingOrder)
        assertEquals(emptySet(), decoded.hiddenClassroomBuildingIds)
        assertEquals(PrivacyMask.None, decoded.privacyMask)
        assertEquals(true, decoded.isAvatarMasked)
        assertEquals(false, decoded.isTimetableRandomized)
        assertEquals(0L, decoded.timetableRandomSeed)
    }

    @Test
    fun decode_themeSettingsSample_returnsSavedSettings() {
        val json = """
            {"mode":"Dark","isMonetEnabled":true,"isWallpaperColorEnabled":false,"seedColor":"Teal",
             "paletteStyle":"Expressive","colorSpec":"Spec2021","isBlurEnabled":false,
             "navigationBarStyle":"LiquidGlass",
             "predictiveBackAnimation":"Scale","predictiveBackExitDirection":"FollowGesture"}
        """

        val decoded = StoreJson.decodeFromString(ThemeSettings.serializer(), json)

        val expected = ThemeSettings(
            mode = ThemeMode.Dark,
            isMonetEnabled = true,
            isWallpaperColorEnabled = false,
            seedColor = SeedColor.Teal,
            paletteStyle = PaletteStyle.Expressive,
            colorSpec = ColorSpec.Spec2021,
            isBlurEnabled = false,
            navigationBarStyle = NavigationBarStyle.LiquidGlass,
            predictiveBackAnimation = PredictiveBackAnimation.Scale,
            predictiveBackExitDirection = PredictiveBackExitDirection.FollowGesture,
        )
        assertEquals(expected, decoded)
    }

    @Test
    fun decode_themeSettingsWithFloatingBarToggles_switchesToGlassBar() {
        val json = """
            {"mode":"Dark","isFloatingNavigationBarEnabled":true,"isLiquidGlassEnabled":true}
        """

        val decoded = StoreJson.decodeFromString(ThemeSettings.serializer(), json)

        assertEquals(NavigationBarStyle.Glass, decoded.navigationBarStyle)
        assertEquals(ThemeMode.Dark, decoded.mode)
    }

    @Test
    fun decode_electricityMetersSample_returnsSavedMeters() {
        val json = """
            [{"id":"meter-1","name":"Dorm","location":{"meterId":"room-101","path":"Campus/Building 1/101"}}]
        """

        val decoded = StoreJson.decodeFromString(ListSerializer(ElectricityMeter.serializer()), json)

        val expected = listOf(
            ElectricityMeter(
                id = "meter-1",
                name = "Dorm",
                location = MeterLocation(meterId = "room-101", path = "Campus/Building 1/101"),
            ),
        )
        assertEquals(expected, decoded)
    }

    @Test
    fun decode_classRemindersSample_returnsSavedReminders() {
        val json = """
            {"isEnabled":true,"leadTime":"Minutes45",
             "dismissed":[{"classId":7,"startsAt":"2026-11-30T08:00"}]}
        """

        val decoded = StoreJson.decodeFromString(SavedClassReminders.serializer(), json)

        val expected = SavedClassReminders(
            isEnabled = true,
            leadTime = ClassReminderLeadTime.Minutes45,
            dismissed = setOf(ClassOccurrenceId(classId = 7L, startsAt = LocalDateTime(2026, 11, 30, 8, 0))),
        )
        assertEquals(expected, decoded)
    }

    @Test
    fun decode_conflictChoicesSample_returnsSavedChoices() {
        val json = """[{"classIds":[1,2],"frontClassId":2}]"""

        val decoded = StoreJson.decodeFromString(ListSerializer(ConflictChoice.serializer()), json)

        assertEquals(listOf(ConflictChoice(classIds = setOf(1L, 2L), frontClassId = 2L)), decoded)
    }

    @Test
    fun decode_timetableExportSettingsSample_returnsSavedSettings() {
        val json = """
            {"targetCalendarId":"A1B2C3D4-UUID","customCalendarName":"My Schedule",
             "customCalendarColor":"Green","reminder":"Minutes30","onlyPinned":false}
        """

        val decoded = StoreJson.decodeFromString(TimetableExportSettings.serializer(), json)

        val expected = TimetableExportSettings(
            targetCalendarId = "A1B2C3D4-UUID",
            customCalendarName = "My Schedule",
            customCalendarColor = SeedColor.Green,
            reminder = TimetableExportReminder.Minutes30,
            onlyPinned = false,
        )
        assertEquals(expected, decoded)
    }

    @Test
    fun decode_sessionSample_returnsSavedSession() {
        val json = """
            {"signInId":"sign-in-1","account":"20260001","password":"password",
             "tokens":{"userToken":"user-token","refreshToken":"refresh-token"},
             "profile":{"name":"Student","faculty":"Faculty","identityType":"Undergraduate","uid":"20260001"},
             "profileFetchedAt":"2026-11-29T12:00:00Z"}
        """

        val decoded = StoreJson.decodeFromString(StoredSession.serializer(), json)

        val expected = StoredSession(
            signInId = "sign-in-1",
            account = "20260001",
            password = "password",
            tokens = Tokens(userToken = "user-token", refreshToken = "refresh-token"),
            profile = StudentProfile(
                name = "Student",
                faculty = "Faculty",
                identityType = "Undergraduate",
                uid = "20260001",
            ),
            profileFetchedAt = Instant.parse("2026-11-29T12:00:00Z"),
        )
        assertEquals(expected, decoded)
    }

    @Test
    fun decode_sessionWithoutProfileUid_defaultsUidToNull() {
        val json = """
            {"signInId":"sign-in-1","account":"20260001","password":"password",
             "tokens":{"userToken":"user-token","refreshToken":"refresh-token"},
             "profile":{"name":"Student","faculty":"Faculty","identityType":"Undergraduate"},
             "profileFetchedAt":"2026-11-29T12:00:00Z"}
        """

        val decoded = StoreJson.decodeFromString(StoredSession.serializer(), json)

        assertEquals(null, decoded.profile.uid)
    }

    @Test
    fun decode_electricityWidgetBindingsSample_returnsSavedBindings() {
        val json = """
            {"meterByWidgetId":{"17":"meter-ac","23":"meter-light"},
             "pendingClaims":[{"meterId":"meter-next","expiresAt":"2026-12-25T10:00:30Z"}]}
        """

        val decoded = StoreJson.decodeFromString(StoredElectricityWidgetBindings.serializer(), json)

        val expected = StoredElectricityWidgetBindings(
            meterByWidgetId = mapOf(17 to "meter-ac", 23 to "meter-light"),
            pendingClaims = listOf(
                PendingElectricityWidgetClaim(
                    meterId = "meter-next",
                    expiresAt = Instant.parse("2026-12-25T10:00:30Z"),
                ),
            ),
        )
        assertEquals(expected, decoded)
    }
}
