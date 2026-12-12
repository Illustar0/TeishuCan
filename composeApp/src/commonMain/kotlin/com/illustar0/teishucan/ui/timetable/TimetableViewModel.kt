package com.illustar0.teishucan.ui.timetable

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.concurrency.RefreshQueue
import com.illustar0.teishucan.data.CalendarAccessState
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.TimetableCalendarRepository
import com.illustar0.teishucan.data.TimetableExportSettingsRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.data.campusDateTicks
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.CalendarEventFormatting
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableDisguise
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableExportSettings
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.calendarSyncFingerprint
import com.illustar0.teishucan.domain.defaultTerm
import com.illustar0.teishucan.domain.fromEnrollmentOf
import com.illustar0.teishucan.domain.isCalendarSyncOutdated
import com.illustar0.teishucan.domain.lessonsForExport
import com.illustar0.teishucan.domain.randomized
import com.illustar0.teishucan.platform.DocumentExporter
import com.illustar0.teishucan.platform.rememberPlatformToastPresenter
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.app_name
import com.illustar0.teishucan.resources.destination_timetable
import com.illustar0.teishucan.resources.timetable_calendar_field_period
import com.illustar0.teishucan.resources.timetable_calendar_field_source
import com.illustar0.teishucan.resources.timetable_calendar_field_teacher
import com.illustar0.teishucan.resources.timetable_calendar_field_term
import com.illustar0.teishucan.resources.timetable_calendar_field_week
import com.illustar0.teishucan.resources.timetable_export_calendar_imported
import com.illustar0.teishucan.resources.timetable_export_calendar_removed
import com.illustar0.teishucan.resources.timetable_export_calendar_updated
import com.illustar0.teishucan.resources.timetable_export_ics_file_name
import com.illustar0.teishucan.resources.timetable_export_ics_succeeded
import com.illustar0.teishucan.resources.timetable_period
import com.illustar0.teishucan.resources.timetable_periods_range
import com.illustar0.teishucan.resources.timetable_term_name
import com.illustar0.teishucan.resources.timetable_week_number
import com.illustar0.teishucan.ui.component.ActionOutcome
import com.illustar0.teishucan.ui.component.FailureToasts
import com.illustar0.teishucan.ui.component.IcsExportException
import com.illustar0.teishucan.ui.component.OutcomeHaptics
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource

private const val SelectedTermIdKey = "selectedTermId"
private const val ICalendarExtension = "ics"
private const val ChineseLanguageCode = "zh"
private val NoOpPutInFront: (List<TimetableEntry>, TimetableEntry) -> Unit = { _, _ -> }

private enum class TermLoad { Loading, Failed }

sealed interface TimetableExportNotice {
    data class CalendarSynced(
        val calendarName: String,
        val count: Int,
        val wasAlreadySynced: Boolean,
    ) : TimetableExportNotice

    data class CalendarRemoved(val count: Int) : TimetableExportNotice

    data class IcsExported(val count: Int) : TimetableExportNotice
}

@AssistedInject
class TimetableViewModel(
    @Assisted savedState: SavedStateHandle,
    session: ZzuSession,
    private val timetable: TimetableRepository,
    private val calendar: TimetableCalendarRepository,
    private val exportSettings: TimetableExportSettingsRepository,
    private val documentExporter: DocumentExporter,
) : ViewModel() {
    @AssistedFactory
    @ViewModelAssistedFactoryKey(TimetableViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): TimetableViewModel = create(extras.createSavedStateHandle())

        fun create(@Assisted savedState: SavedStateHandle): TimetableViewModel
    }

    /** 用户选中的学期，null 时打开默认学期。这里只存 id，内容在进程重建后从数据层重新加载。 */
    private val selectedTermId = savedState.getMutableStateFlow<String?>(SelectedTermIdKey, null)

    /** 各学期课程的加载情况，没有记录的学期既不在加载也没有失败。 */
    private val termLoads = MutableStateFlow<Map<String, TermLoad>>(emptyMap())

    private val isExportSheetOpen = MutableStateFlow(false)
    private val calendarAccess = MutableStateFlow(CalendarAccessState.Promptable)
    private val permissionDeniedExplicitly = MutableStateFlow(false)
    private val deviceCalendars = MutableStateFlow<List<DeviceCalendar>>(emptyList())
    private val syncedStatus = MutableStateFlow<SyncedCalendarStatus?>(null)
    private val isExportBusy = MutableStateFlow(false)
    private val outcomeChannel = Channel<ActionOutcome>(Channel.CONFLATED)
    private val noticeChannel = Channel<TimetableExportNotice>(Channel.CONFLATED)

    val failure = PendingFailure()
    val exportOutcomes: Flow<ActionOutcome> = outcomeChannel.receiveAsFlow()
    val exportNotices: Flow<TimetableExportNotice> = noticeChannel.receiveAsFlow()

    private val refreshQueue = RefreshQueue { failure.capture { refreshPage() } }

    private val isRefreshing = combine(refreshQueue.isRefreshing, timetable.isRefreshing) { page, timetable ->
        page || timetable
    }

    /** 默认学期与本周都以今天为准，跨过零点时随之更新。 */
    private val today = campusDateTicks()

    private val studentId = session.account
        .map { account ->
            val signedIn = account as? AccountState.SignedIn ?: return@map null
            signedIn.profile.uid?.takeIf(String::isNotBlank) ?: signedIn.account
        }
        .distinctUntilChanged()

    private val visibleTerms = combine(timetable.terms, studentId, today) { terms, studentId, today ->
        terms.fromEnrollmentOf(studentId = studentId, today = today)
    }

    private val exportUiState: Flow<TimetableExportUiState> = combine(
        isExportSheetOpen,
        exportSettings.settings,
        deviceCalendars,
        syncedStatus,
        combine(calendarAccess, permissionDeniedExplicitly, isExportBusy, ::Triple),
    ) { sheetOpen, settings, calendars, synced, flags ->
        val (access, deniedExplicitly, busy) = flags
        val granted = access == CalendarAccessState.Granted
        TimetableExportUiState(
            isSheetOpen = sheetOpen,
            isSystemCalendarSupported = calendar.isSupported,
            settings = settings,
            deviceCalendars = calendars,
            syncedStatus = synced,
            hasCalendarPermission = granted,
            isPermissionDenied = !granted && (deniedExplicitly || access == CalendarAccessState.DeniedInSettings),
            isBusy = busy,
        )
    }

    val state: StateFlow<TimetableState> = combine(
        visibleTerms,
        selectedTermId,
        termLoads,
        isRefreshing,
        today,
    ) { terms, selectedId, loads, isRefreshing, today ->
        val term = terms.find { it.id == selectedId } ?: terms.defaultTerm(today)
        TimetableState(
            today = today,
            terms = terms,
            term = term,
            status = statusOf(term, term?.let { loads[it.id] }, isRefreshing),
            isRefreshing = isRefreshing,
        )
    }.combine(timetable.conflictChoices) { state, choices ->
        state.copy(conflictChoices = choices)
    }.combine(exportUiState) { state, export ->
        val readyTerm = state.term?.takeIf { state.status == TimetableStatus.Ready }
        val currentLessons = readyTerm?.lessonsForExport(state.conflictChoices, export.settings.onlyPinned).orEmpty()
        val currentFingerprint = readyTerm?.let { term ->
            calendarSyncFingerprint(term.id, currentLessons, export.settings.reminder.minutes)
        }
        val recordedFingerprint = readyTerm?.let { export.settings.syncedTermFingerprints[it.id] }
        state.copy(
            export = export.copy(
                exportedLessonCount = currentLessons.size,
                isSyncOutdated = isCalendarSyncOutdated(
                    syncedStatus = export.syncedStatus,
                    recordedFingerprint = recordedFingerprint,
                    currentFingerprint = currentFingerprint,
                    currentLessonCount = currentLessons.size,
                ),
            ),
        )
    }.stateIn(
        viewModelScope,
        // init 与 runSignedIn 在 ViewModel 存续期间一直收集 state，按订阅停止不会生效。
        SharingStarted.Eagerly,
        TimetableState(today = Clock.System.todayIn(CampusZone)),
    )

    init {
        viewModelScope.launch {
            session.account
                .filter { it != AccountState.Restoring }
                .map { it is AccountState.SignedIn }
                .distinctUntilChanged()
                .collectLatest { isSignedIn ->
                    if (isSignedIn) runSignedIn() else forgetSignIn()
                }
        }
        viewModelScope.launch {
            combine(
                state.map { it.term?.id }.distinctUntilChanged(),
                calendarAccess.map { it == CalendarAccessState.Granted }.distinctUntilChanged(),
            ) { termId, granted -> termId to granted }
                .collectLatest { (termId, granted) ->
                    syncedStatus.value = if (granted && termId != null) {
                        calendar.queryTermSyncStatus(termId)
                    } else {
                        null
                    }
                }
        }
    }

    fun selectTerm(term: TimetableTerm) {
        selectedTermId.value = term.id
    }

    fun refresh() = refreshQueue.request()

    fun putInFront(conflict: List<TimetableEntry>, front: TimetableEntry) {
        viewModelScope.launch { failure.capture { timetable.putInFront(conflict, front) } }
    }

    fun setExportSheetOpen(isOpen: Boolean) {
        if (isOpen) {
            isExportSheetOpen.value = true
            refreshCalendarAccess()
        } else if (!isExportBusy.value) {
            isExportSheetOpen.value = false
        }
    }

    fun updateExportSettings(transform: (TimetableExportSettings) -> TimetableExportSettings) {
        viewModelScope.launch { exportSettings.update(transform) }
    }

    fun refreshCalendarAccess() {
        // 每次打开导出面板都会调用，没有系统日历时只能导出 .ics 文件。
        if (!calendar.isSupported) return
        viewModelScope.launch {
            applyCalendarAccess(calendar.checkAccess(), fromPrompt = false)
        }
    }

    fun requestCalendarPermission() {
        viewModelScope.launch {
            applyCalendarAccess(calendar.requestAccess(), fromPrompt = true)
        }
    }

    fun fixCalendarPermission() {
        viewModelScope.launch {
            when (val current = calendar.checkAccess()) {
                CalendarAccessState.Granted -> applyCalendarAccess(current, fromPrompt = false)
                CalendarAccessState.Promptable -> applyCalendarAccess(calendar.requestAccess(), fromPrompt = true)
                CalendarAccessState.DeniedInSettings -> calendar.openAccessSettings()
            }
        }
    }

    fun syncCalendar(
        defaultCalendarName: String,
        formatting: CalendarEventFormatting,
    ) {
        viewModelScope.launch {
            val access = if (calendarAccess.value == CalendarAccessState.Granted) {
                CalendarAccessState.Granted
            } else {
                calendar.requestAccess().also { applyCalendarAccess(it, fromPrompt = true) }
            }
            if (access != CalendarAccessState.Granted) return@launch

            val currentState = state.value
            val term = currentState.term?.takeIf { currentState.status == TimetableStatus.Ready } ?: return@launch
            val settings = exportSettings.settings.value
            val lessons = term.lessonsForExport(currentState.conflictChoices, settings.onlyPinned)
            if (lessons.isEmpty()) return@launch
            val wasAlreadySynced = syncedStatus.value != null

            runExportAction {
                val status = calendar.syncTerm(
                    CalendarSyncRequest(
                        term = term,
                        lessons = lessons,
                        targetCalendarId = settings.targetCalendarId,
                        customCalendarName = settings.resolvedCustomCalendarName(defaultCalendarName),
                        customCalendarColor = settings.customCalendarColor,
                        reminderMinutes = settings.reminder.minutes,
                        formatting = formatting,
                    ),
                )
                syncedStatus.value = status
                deviceCalendars.value = calendar.listWritableCalendars()
                TimetableExportNotice.CalendarSynced(
                    calendarName = status.calendarName,
                    count = status.eventCount,
                    wasAlreadySynced = wasAlreadySynced,
                )
            }
        }
    }

    fun removeSyncedCalendarEvents() {
        val termId = state.value.term?.id ?: return
        val previousCount = syncedStatus.value?.eventCount ?: 0

        runExportAction {
            val deleted = calendar.removeTermEvents(termId)
            syncedStatus.value = null
            TimetableExportNotice.CalendarRemoved(if (deleted > 0) deleted else previousCount)
        }
    }

    fun exportIcs(suggestedFileName: String, calendarName: String) {
        val currentState = state.value
        val term = currentState.term?.takeIf { currentState.status == TimetableStatus.Ready } ?: return
        val settings = exportSettings.settings.value
        val lessonCount = term.lessonsForExport(currentState.conflictChoices, settings.onlyPinned).size
        if (lessonCount == 0) return

        runExportAction(wrapError = ::IcsExportException) {
            val ics = timetable.exportICalendar(
                termId = term.id,
                onlyPinned = settings.onlyPinned,
                reminderMinutes = settings.reminder.minutes,
                calendarName = calendarName,
            )
            val saved = documentExporter.saveTextDocument(
                suggestedName = suggestedFileName,
                extension = ICalendarExtension,
                content = ics,
            )
            if (!saved) return@runExportAction null
            isExportSheetOpen.value = false
            TimetableExportNotice.IcsExported(lessonCount)
        }
    }

    private suspend fun applyCalendarAccess(access: CalendarAccessState, fromPrompt: Boolean) {
        calendarAccess.value = access
        if (access == CalendarAccessState.Granted) {
            permissionDeniedExplicitly.value = false
            deviceCalendars.value = calendar.listWritableCalendars()
            val termId = state.value.term?.id
            syncedStatus.value = termId?.let { calendar.queryTermSyncStatus(it) }
        } else {
            if (fromPrompt) permissionDeniedExplicitly.value = true
            deviceCalendars.value = emptyList()
            syncedStatus.value = null
        }
    }

    private fun runExportAction(
        wrapError: (Exception) -> Exception = { it },
        action: suspend () -> TimetableExportNotice?,
    ) {
        if (isExportBusy.value) return
        isExportBusy.value = true
        viewModelScope.launch {
            try {
                val notice = action()
                if (notice != null) {
                    outcomeChannel.trySend(ActionOutcome.Succeeded)
                    noticeChannel.trySend(notice)
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                failure.capture { throw wrapError(cause) }
                outcomeChannel.trySend(ActionOutcome.Failed)
            } finally {
                isExportBusy.value = false
            }
        }
    }

    private suspend fun refreshPage() {
        timetable.refresh()
        val term = state.value.term ?: return
        if (selectedTermId.value != null || !term.isLoaded) load(term.id)
    }

    private suspend fun load(termId: String) {
        termLoads.update { it + (termId to TermLoad.Loading) }
        try {
            timetable.loadTerm(termId)
            termLoads.update { it - termId }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            termLoads.update { it + (termId to TermLoad.Failed) }
            throw cause
        }
    }

    /**
     * 一次登录期间的加载与刷新。登录结束时随之取消，迟到的结果不会落到下一个账号上。
     *
     * 无论学期是选中的、恢复的还是默认的，只要正在展示却还没有课程就加载。换过学期再换回来会重试失败的学期。
     */
    private suspend fun runSignedIn() = coroutineScope {
        launch { refreshQueue.run() }
        state.map { it.term?.takeUnless(TimetableTerm::isLoaded)?.id }
            .distinctUntilChanged()
            .filterNotNull()
            .collect { termId -> launch { failure.capture { load(termId) } } }
    }

    private fun forgetSignIn() {
        selectedTermId.value = null
        termLoads.value = emptyMap()
        isExportSheetOpen.value = false
        syncedStatus.value = null
        failure.clear()
    }

    private fun statusOf(term: TimetableTerm?, load: TermLoad?, isRefreshing: Boolean): TimetableStatus = when {
        term?.isLoaded == true -> {
            if (term.weeks.all { it.entries.isEmpty() }) TimetableStatus.NoLessons else TimetableStatus.Ready
        }

        isRefreshing || load == TermLoad.Loading -> TimetableStatus.Loading
        load == TermLoad.Failed -> TimetableStatus.Failed
        else -> TimetableStatus.NotFetched
    }
}

@Composable
fun TimetableRoute(
    bottomPadding: Dp,
    timetableDisguise: TimetableDisguise? = null,
) {
    val viewModel = assistedMetroViewModel<TimetableViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isChinese = LocalLocale.current.language == ChineseLanguageCode
    val displayState = remember(state, timetableDisguise, isChinese) {
        if (timetableDisguise == null) state else state.maskedWith(timetableDisguise, isChinese)
    }
    val toast = rememberPlatformToastPresenter()
    val resourceEnvironment = rememberResourceEnvironment()
    val defaultCalendarName = stringResource(Res.string.destination_timetable)
    val appName = stringResource(Res.string.app_name)
    val termDisplayName = displayState.term?.let { term ->
        stringResource(Res.string.timetable_term_name, term.schoolYear, term.number)
    }
    val periodFieldPattern = stringResource(Res.string.timetable_calendar_field_period, "%1\$s")
    val teacherFieldPattern = stringResource(Res.string.timetable_calendar_field_teacher, "%1\$s")
    val weekFieldPattern = stringResource(Res.string.timetable_calendar_field_week, "%1\$s")
    val termFieldLine = termDisplayName?.let { stringResource(Res.string.timetable_calendar_field_term, it) }
    val sourceFieldLine = stringResource(Res.string.timetable_calendar_field_source, appName)
    val suggestedIcsFileName = displayState.term?.let { term ->
        stringResource(Res.string.timetable_export_ics_file_name, term.schoolYear, term.number)
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshCalendarAccess()
        onPauseOrDispose {}
    }

    FailureToasts(viewModel.failure)
    OutcomeHaptics(outcomes = viewModel.exportOutcomes)

    LaunchedEffect(viewModel.exportNotices, toast, resourceEnvironment) {
        viewModel.exportNotices.collect { notice ->
            val message = when (notice) {
                is TimetableExportNotice.CalendarSynced -> getString(
                    resourceEnvironment,
                    if (notice.wasAlreadySynced) {
                        Res.string.timetable_export_calendar_updated
                    } else {
                        Res.string.timetable_export_calendar_imported
                    },
                    notice.calendarName,
                    notice.count,
                )

                is TimetableExportNotice.CalendarRemoved -> getString(
                    resourceEnvironment,
                    Res.string.timetable_export_calendar_removed,
                    notice.count,
                )

                is TimetableExportNotice.IcsExported -> getString(
                    resourceEnvironment,
                    Res.string.timetable_export_ics_succeeded,
                    notice.count,
                )
            }
            toast.show(message)
        }
    }

    val callbacks = remember(
        viewModel,
        resourceEnvironment,
        defaultCalendarName,
        periodFieldPattern,
        teacherFieldPattern,
        weekFieldPattern,
        termFieldLine,
        sourceFieldLine,
        suggestedIcsFileName,
        state.export.settings,
    ) {
        TimetableExportSheetCallbacks(
            onOpenSheet = { viewModel.setExportSheetOpen(true) },
            onTargetCalendarSelect = { calendarId ->
                viewModel.updateExportSettings { it.copy(targetCalendarId = calendarId) }
            },
            onSaveCustomCalendar = { name, color ->
                viewModel.updateExportSettings {
                    it.copy(
                        targetCalendarId = null,
                        customCalendarName = name.trim(),
                        customCalendarColor = color,
                    )
                }
            },
            onReminderSelect = { reminder ->
                viewModel.updateExportSettings { it.copy(reminder = reminder) }
            },
            onOnlyPinnedChange = { onlyPinned ->
                viewModel.updateExportSettings { it.copy(onlyPinned = onlyPinned) }
            },
            onRequestCalendarPermission = viewModel::requestCalendarPermission,
            onFixCalendarPermission = viewModel::fixCalendarPermission,
            onExportIcs = {
                val fileName = suggestedIcsFileName ?: return@TimetableExportSheetCallbacks
                viewModel.exportIcs(
                    suggestedFileName = fileName,
                    calendarName = state.export.settings.resolvedCustomCalendarName(defaultCalendarName),
                )
            },
            onSyncCalendar = {
                viewModel.syncCalendar(
                    defaultCalendarName = defaultCalendarName,
                    formatting = CalendarEventFormatting(
                        formatPeriod = { startLabel, lastLabel ->
                            if (startLabel == lastLabel) {
                                getString(resourceEnvironment, Res.string.timetable_period, startLabel)
                            } else {
                                getString(
                                    resourceEnvironment,
                                    Res.string.timetable_periods_range,
                                    startLabel,
                                    lastLabel,
                                )
                            }
                        },
                        formatPeriodLine = { periodFieldPattern.replace("%1\$s", it) },
                        formatTeacherLine = { teacherFieldPattern.replace("%1\$s", it) },
                        formatWeekLine = { weekNumber ->
                            val weekLabel = getString(resourceEnvironment, Res.string.timetable_week_number, weekNumber)
                            weekFieldPattern.replace("%1\$s", weekLabel)
                        },
                        termLine = termFieldLine,
                        sourceLine = sourceFieldLine,
                    ),
                )
            },
            onRemoveSyncedEvents = viewModel::removeSyncedCalendarEvents,
            onDismissRequest = { viewModel.setExportSheetOpen(false) },
        )
    }

    TimetablePage(
        state = displayState,
        onRefresh = viewModel::refresh,
        onTermSelect = viewModel::selectTerm,
        onPutInFront = if (timetableDisguise == null) viewModel::putInFront else NoOpPutInFront,
        bottomPadding = bottomPadding,
        exportCallbacks = callbacks,
    )
}

private fun TimetableState.maskedWith(
    disguise: TimetableDisguise,
    isChinese: Boolean,
): TimetableState {
    val currentTerm = term ?: return this
    if (status != TimetableStatus.Ready && status != TimetableStatus.NoLessons) return this
    val disguisedTerm = currentTerm.randomized(disguise, isChinese)
    val disguisedStatus = if (disguisedTerm.weeks.all { it.entries.isEmpty() }) {
        TimetableStatus.NoLessons
    } else {
        TimetableStatus.Ready
    }
    return copy(
        term = disguisedTerm,
        status = disguisedStatus,
        conflictChoices = emptyList(),
    )
}
