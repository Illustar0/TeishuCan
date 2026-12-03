package com.illustar0.teishucan.ui.timetable

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.illustar0.teishucan.R
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.concurrency.RefreshQueue
import com.illustar0.teishucan.data.CalendarPermissions
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.TimetableCalendarRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.data.campusDateTicks
import com.illustar0.teishucan.data.hasCalendarPermissions
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.CalendarSyncRequest
import com.illustar0.teishucan.domain.DeviceCalendar
import com.illustar0.teishucan.domain.SyncedCalendarStatus
import com.illustar0.teishucan.domain.TimetableEntry
import com.illustar0.teishucan.domain.TimetableExportSettings
import com.illustar0.teishucan.domain.TimetableTerm
import com.illustar0.teishucan.domain.defaultTerm
import com.illustar0.teishucan.domain.fromEnrollmentOf
import com.illustar0.teishucan.domain.lessonsForExport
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
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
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
import kotlinx.coroutines.withContext
import kotlinx.datetime.todayIn

private const val SelectedTermIdKey = "selectedTermId"
private const val ICalendarMimeType = "text/calendar"

private val StateStopTimeout = 5.seconds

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
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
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
    private val hasCalendarPermission = MutableStateFlow(false)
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
        calendar.settings,
        deviceCalendars,
        syncedStatus,
        combine(hasCalendarPermission, permissionDeniedExplicitly, isExportBusy, ::Triple),
    ) { sheetOpen, settings, calendars, synced, flags ->
        val (granted, deniedExplicitly, busy) = flags
        TimetableExportUiState(
            isSheetOpen = sheetOpen,
            settings = settings,
            deviceCalendars = calendars,
            syncedStatus = synced,
            hasCalendarPermission = granted,
            isPermissionDenied = deniedExplicitly && !granted,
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
        state.copy(export = export)
    }.stateIn(
        viewModelScope,
        // 只在有人收集时计时：页面可见时，以及登录期间 runSignedIn 跟随展示的学期时。转屏等短暂中断不重启上游。
        SharingStarted.WhileSubscribed(stopTimeout = StateStopTimeout),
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
                hasCalendarPermission,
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
            if (hasCalendarPermission.value) refreshCalendarMetadata()
        } else if (!isExportBusy.value) {
            isExportSheetOpen.value = false
        }
    }

    fun updateExportSettings(transform: (TimetableExportSettings) -> TimetableExportSettings) {
        viewModelScope.launch { calendar.updateSettings(transform) }
    }

    fun onCalendarPermissionChanged(isGranted: Boolean, fromPrompt: Boolean = false) {
        hasCalendarPermission.value = isGranted
        if (isGranted) {
            permissionDeniedExplicitly.value = false
            refreshCalendarMetadata()
        } else {
            if (fromPrompt) permissionDeniedExplicitly.value = true
            deviceCalendars.value = emptyList()
            syncedStatus.value = null
        }
    }

    fun syncCalendar(
        defaultCalendarName: String,
        formatPeriod: (startLabel: String, lastLabel: String) -> String,
    ) {
        val currentState = state.value
        val term = currentState.term?.takeIf { currentState.status == TimetableStatus.Ready } ?: return
        val settings = calendar.settings.value
        val lessons = term.lessonsForExport(currentState.conflictChoices, settings.onlyPinned)
        if (lessons.isEmpty()) return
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
                    formatPeriod = formatPeriod,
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

    fun removeSyncedCalendarEvents() {
        val termId = state.value.term?.id ?: return
        val previousCount = syncedStatus.value?.eventCount ?: 0

        runExportAction {
            val deleted = calendar.removeTermEvents(termId)
            syncedStatus.value = null
            TimetableExportNotice.CalendarRemoved(if (deleted > 0) deleted else previousCount)
        }
    }

    fun exportIcsToUri(resolver: ContentResolver, uri: Uri, calendarName: String) {
        val currentState = state.value
        val term = currentState.term?.takeIf { currentState.status == TimetableStatus.Ready } ?: return
        val settings = calendar.settings.value
        val lessonCount = term.lessonsForExport(currentState.conflictChoices, settings.onlyPinned).size
        if (lessonCount == 0) return

        runExportAction(wrapError = ::IcsExportException) {
            val ics = timetable.exportICalendar(
                termId = term.id,
                onlyPinned = settings.onlyPinned,
                reminderMinutes = settings.reminder.minutes,
                calendarName = calendarName,
            )
            withContext(ioDispatcher) {
                val stream = resolver.openOutputStream(uri)
                    ?: throw IOException("Could not open output stream for $uri")
                stream.use { it.write(ics.encodeToByteArray()) }
            }
            isExportSheetOpen.value = false
            TimetableExportNotice.IcsExported(lessonCount)
        }
    }

    private fun runExportAction(
        wrapError: (Exception) -> Exception = { it },
        action: suspend () -> TimetableExportNotice,
    ) {
        if (isExportBusy.value) return
        isExportBusy.value = true
        viewModelScope.launch {
            try {
                val notice = action()
                outcomeChannel.trySend(ActionOutcome.Succeeded)
                noticeChannel.trySend(notice)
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

    private fun refreshCalendarMetadata() {
        viewModelScope.launch {
            deviceCalendars.value = calendar.listWritableCalendars()
            val termId = state.value.term?.id
            syncedStatus.value = termId?.let { calendar.queryTermSyncStatus(it) }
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

    /** 选中的学期、各学期的加载情况和待提示的失败都属于结束的那次登录，下一个账号从头开始。 */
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
fun TimetableRoute(bottomPadding: Dp) {
    val viewModel = assistedMetroViewModel<TimetableViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val resources = LocalResources.current
    val defaultCalendarName = stringResource(R.string.destination_timetable)

    val triggerSyncCalendar = rememberUpdatedState {
        viewModel.syncCalendar(
            defaultCalendarName = defaultCalendarName,
            formatPeriod = { startLabel, lastLabel ->
                if (startLabel == lastLabel) {
                    resources.getString(R.string.timetable_period, startLabel)
                } else {
                    resources.getString(R.string.timetable_periods_range, startLabel, lastLabel)
                }
            },
        )
    }

    var syncAfterPermissionGrant by remember { mutableStateOf(false) }

    LifecycleResumeEffect(viewModel, context) {
        viewModel.onCalendarPermissionChanged(hasCalendarPermissions(context))
        onPauseOrDispose {}
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { results ->
        val isGranted = CalendarPermissions.all { results[it] == true } || hasCalendarPermissions(context)
        viewModel.onCalendarPermissionChanged(isGranted = isGranted, fromPrompt = true)
        if (syncAfterPermissionGrant) {
            syncAfterPermissionGrant = false
            if (isGranted) triggerSyncCalendar.value()
        }
    }

    val currentCalendarName by rememberUpdatedState(
        state.export.settings.resolvedCustomCalendarName(defaultCalendarName),
    )
    val createIcsLauncher = rememberLauncherForActivityResult(CreateDocument(ICalendarMimeType)) { uri ->
        if (uri != null) {
            viewModel.exportIcsToUri(
                resolver = context.contentResolver,
                uri = uri,
                calendarName = currentCalendarName,
            )
        }
    }

    FailureToasts(viewModel.failure)
    OutcomeHaptics(outcomes = viewModel.exportOutcomes)

    LaunchedEffect(viewModel.exportNotices, context, resources) {
        viewModel.exportNotices.collect { notice ->
            val message = when (notice) {
                is TimetableExportNotice.CalendarSynced -> resources.getString(
                    if (notice.wasAlreadySynced) {
                        R.string.timetable_export_calendar_updated
                    } else {
                        R.string.timetable_export_calendar_imported
                    },
                    notice.calendarName,
                    notice.count,
                )

                is TimetableExportNotice.CalendarRemoved -> resources.getString(
                    R.string.timetable_export_calendar_removed,
                    notice.count,
                )

                is TimetableExportNotice.IcsExported -> resources.getString(
                    R.string.timetable_export_ics_succeeded,
                    notice.count,
                )
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val callbacks = remember(viewModel, context, activity, state.term) {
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
            onRequestCalendarPermission = {
                syncAfterPermissionGrant = false
                calendarPermissionLauncher.launch(CalendarPermissions)
            },
            onFixCalendarPermission = {
                syncAfterPermissionGrant = false
                val canPrompt = activity != null && CalendarPermissions.any { permission ->
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                }
                if (canPrompt) {
                    calendarPermissionLauncher.launch(CalendarPermissions)
                } else {
                    openAppPermissionSettings(context)
                }
            },
            onExportIcs = {
                val term = state.term ?: return@TimetableExportSheetCallbacks
                val fileName = resources.getString(
                    R.string.timetable_export_ics_file_name,
                    term.schoolYear,
                    term.number,
                )
                createIcsLauncher.launch(fileName)
            },
            onSyncCalendar = {
                if (hasCalendarPermissions(context)) {
                    triggerSyncCalendar.value()
                } else {
                    syncAfterPermissionGrant = true
                    calendarPermissionLauncher.launch(CalendarPermissions)
                }
            },
            onRemoveSyncedEvents = viewModel::removeSyncedCalendarEvents,
            onDismissRequest = { viewModel.setExportSheetOpen(false) },
        )
    }

    TimetablePage(
        state = state,
        onRefresh = viewModel::refresh,
        onTermSelect = viewModel::selectTerm,
        onPutInFront = viewModel::putInFront,
        bottomPadding = bottomPadding,
        exportCallbacks = callbacks,
    )
}

private fun openAppPermissionSettings(context: Context) {
    val detailsIntent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    try {
        context.startActivity(detailsIntent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
