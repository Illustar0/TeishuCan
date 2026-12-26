package com.illustar0.teishucan.ui

import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.AppDeepLink
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.StartDestination
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class StartupStateTest {
    @Test
    fun staysLoading_untilThemePreferencesAndSessionAllComplete() = runTest {
        val theme = MutableSharedFlow<ThemeSettings>(replay = 1)
        val preferences = MutableSharedFlow<AppPreferences>(replay = 1)
        val account = MutableStateFlow<AccountState>(AccountState.Restoring)

        val state = startupStateFlow(theme, preferences, account)
            .stateIn(backgroundScope, SharingStarted.Eagerly, StartupState.Loading)

        runCurrent()
        assertEquals(StartupState.Loading, state.value)

        val initialTheme = ThemeSettings(mode = ThemeMode.Dark)
        theme.emit(initialTheme)
        runCurrent()
        assertEquals(StartupState.Loading, state.value)

        val initialPreferences = AppPreferences(startDestination = StartDestination.Timetable)
        preferences.emit(initialPreferences)
        runCurrent()
        assertEquals(StartupState.Loading, state.value)

        account.value = AccountState.SignedOut
        runCurrent()
        assertEquals(StartupState.Ready(initialTheme, initialPreferences), state.value)
    }

    @Test
    fun readyState_updatesOnThemeOrPreferencesChangesButIgnoresLaterAccountChanges() = runTest {
        val theme = MutableSharedFlow<ThemeSettings>(replay = 1)
        val preferences = MutableSharedFlow<AppPreferences>(replay = 1)
        val account = MutableStateFlow<AccountState>(AccountState.Restoring)
        val emissions = mutableListOf<StartupState>()

        backgroundScope.launch {
            startupStateFlow(theme, preferences, account).collect { emissions.add(it) }
        }

        val initialTheme = ThemeSettings(mode = ThemeMode.System)
        val initialPreferences = AppPreferences()
        theme.emit(initialTheme)
        preferences.emit(initialPreferences)
        account.value = AccountState.SignedOut
        runCurrent()
        assertEquals<List<StartupState>>(listOf(StartupState.Ready(initialTheme, initialPreferences)), emissions)

        account.value = AccountState.SignedIn(
            account = "202300140821",
            profile = StudentProfile(name = "Test", faculty = "CS", identityType = "Undergrad"),
        )
        runCurrent()
        assertEquals(1, emissions.size)

        val updatedTheme = initialTheme.copy(mode = ThemeMode.Light)
        theme.emit(updatedTheme)
        runCurrent()
        assertEquals(2, emissions.size)

        val updatedPreferences = initialPreferences.copy(isDiagnosticsEnabled = false)
        preferences.emit(updatedPreferences)
        runCurrent()
        assertEquals<List<StartupState>>(
            listOf(
                StartupState.Ready(initialTheme, initialPreferences),
                StartupState.Ready(updatedTheme, initialPreferences),
                StartupState.Ready(updatedTheme, updatedPreferences),
            ),
            emissions,
        )
    }

    @Test
    fun toAppDestination_signedOutFallsBackToHomeForProtectedTabs() {
        assertEquals(AppDestination.Home, StartDestination.Home.toAppDestination(isSignedOut = false))
        assertEquals(AppDestination.Timetable, StartDestination.Timetable.toAppDestination(isSignedOut = false))
        assertEquals(AppDestination.Services, StartDestination.Services.toAppDestination(isSignedOut = false))

        assertEquals(AppDestination.Home, StartDestination.Timetable.toAppDestination(isSignedOut = true))
        assertEquals(AppDestination.Home, StartDestination.Services.toAppDestination(isSignedOut = true))
    }

    @Test
    fun toSecondaryRoutes_preservesUndergradEasHierarchyAndRespectsSignIn() {
        assertEquals(
            listOf(Route.UndergradEas, Route.AvailableClassrooms),
            AppDeepLink.AvailableClassrooms.toSecondaryRoutes(isSignedOut = false),
        )
        assertEquals(
            listOf(Route.UndergradEas),
            AppDeepLink.UndergradEas.toSecondaryRoutes(isSignedOut = false),
        )
        assertEquals(
            listOf(Route.ElectricitySettings),
            AppDeepLink.Electricity.toSecondaryRoutes(isSignedOut = false),
        )
        assertEquals(
            emptyList(),
            AppDeepLink.AvailableClassrooms.toSecondaryRoutes(isSignedOut = true),
        )
        assertEquals(
            emptyList(),
            AppDeepLink.CampusCardRecharge.toSecondaryRoutes(isSignedOut = false),
        )
    }

    @Test
    fun campusCardRechargeLink_landsOnHomeAndRequestsSheetOnlyWhenSignedIn() {
        assertEquals(AppDestination.Home, AppDeepLink.CampusCardRecharge.toAppDestination(isSignedOut = false))
        assertEquals(AppDestination.Home, AppDeepLink.CampusCardRecharge.toAppDestination(isSignedOut = true))
        assertTrue(AppDeepLink.CampusCardRecharge.opensCampusCardRecharge(isSignedOut = false))
        assertFalse(AppDeepLink.CampusCardRecharge.opensCampusCardRecharge(isSignedOut = true))
        assertFalse(AppDeepLink.Home.opensCampusCardRecharge(isSignedOut = false))
    }
}
