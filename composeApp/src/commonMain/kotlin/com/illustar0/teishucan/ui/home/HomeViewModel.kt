package com.illustar0.teishucan.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.data.CampusCardRepository
import com.illustar0.teishucan.data.CampusRefresher
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.ElectricityRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.campusMinuteTicks
import com.illustar0.teishucan.domain.ClassAgenda
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.StudentProfile
import com.illustar0.teishucan.domain.TimetableDisguise
import com.illustar0.teishucan.domain.classAgendaAt
import com.illustar0.teishucan.domain.randomizedClassAgendaAt
import com.illustar0.teishucan.domain.totalKilowattHours
import com.illustar0.teishucan.ui.component.OutcomeHaptics
import com.illustar0.zzu.Decimal
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.toLocalDateTime

private val StateStopTimeout = 5.seconds
private const val ChineseLanguageCode = "zh"

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class HomeViewModel(
    private val timetable: TimetableRepository,
    campusCard: CampusCardRepository,
    electricity: ElectricityRepository,
    private val refresher: CampusRefresher,
) : ViewModel() {
    /** 每分钟重新推算今明两天的日程，已经开始的课程从下一节课卡片退场。 */
    private val agenda = combine(
        timetable.terms,
        timetable.conflictChoices,
        campusMinuteTicks(),
    ) { terms, choices, now ->
        terms.classAgendaAt(now, choices)
    }

    val isRefreshing: StateFlow<Boolean> = refresher.isRefreshing

    val state: StateFlow<HomeState> = combine(
        agenda,
        campusCard.balanceYuan,
        electricity.meters,
    ) { currentAgenda, balance, meters ->
        homeState(currentAgenda, balance, meters)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(stopTimeout = StateStopTimeout),
        homeState(
            timetable.terms.value.classAgendaAt(
                Clock.System.now().toLocalDateTime(CampusZone),
                timetable.conflictChoices.value,
            ),
            campusCard.balanceYuan.value,
            electricity.meters.value,
        ),
    )

    fun refresh() = refresher.refresh()

    fun randomizedAgenda(disguise: TimetableDisguise, isChinese: Boolean): Flow<ClassAgenda> =
        combine(timetable.terms, campusMinuteTicks()) { terms, now ->
            terms.randomizedClassAgendaAt(now, disguise, isChinese)
        }

    fun currentRandomizedAgenda(disguise: TimetableDisguise, isChinese: Boolean): ClassAgenda =
        timetable.terms.value.randomizedClassAgendaAt(
            now = Clock.System.now().toLocalDateTime(CampusZone),
            disguise = disguise,
            isChinese = isChinese,
        )

    private fun homeState(
        agenda: ClassAgenda,
        campusCardBalanceYuan: Decimal?,
        meters: List<MeterReading>?,
    ) = HomeState(
        agenda = agenda,
        campusCardBalanceYuan = campusCardBalanceYuan,
        electricityKilowattHours = meters?.totalKilowattHours(),
        hasMeters = !meters.isNullOrEmpty(),
    )
}

@Composable
fun HomeRoute(
    profile: StudentProfile,
    onOpenElectricitySettings: () -> Unit,
    bottomPadding: Dp,
    timetableDisguise: TimetableDisguise? = null,
    isRechargeRequested: Boolean = false,
    onRechargeRequestOpen: () -> Unit = {},
) {
    val viewModel = metroViewModel<HomeViewModel>()
    val recharge = metroViewModel<CampusCardRechargeViewModel>()
    val markRechargeRequestOpen by rememberUpdatedState(onRechargeRequestOpen)
    LaunchedEffect(isRechargeRequested, recharge) {
        if (isRechargeRequested) {
            recharge.open()
            markRechargeRequestOpen()
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isChinese = LocalLocale.current.language == ChineseLanguageCode
    val disguisedAgendaFlow = remember(viewModel, timetableDisguise, isChinese) {
        if (timetableDisguise == null) {
            flowOf(null)
        } else {
            viewModel.randomizedAgenda(timetableDisguise, isChinese)
        }
    }
    val initialDisguisedAgenda = remember(viewModel, timetableDisguise, isChinese) {
        timetableDisguise?.let { viewModel.currentRandomizedAgenda(it, isChinese) }
    }
    val disguisedAgenda by disguisedAgendaFlow.collectAsStateWithLifecycle(initialValue = initialDisguisedAgenda)
    val displayState = remember(state, profile, disguisedAgenda) {
        state.copy(
            agenda = disguisedAgenda ?: state.agenda,
            profile = profile,
        )
    }

    OutcomeHaptics(recharge.outcomes)

    HomePage(
        state = displayState,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        isRechargeVisible = recharge.draft != null,
        onOpenRecharge = recharge::open,
        onOpenElectricitySettings = onOpenElectricitySettings,
        bottomPadding = bottomPadding,
        rechargeSheet = {
            CampusCardRechargeSheet(
                draft = recharge.draft,
                campusCardBalanceYuan = state.campusCardBalanceYuan,
                onSubmitAmount = recharge::submitAmount,
                onCheckoutOpen = recharge::finishCheckout,
                onCheckoutFail = recharge::failCheckout,
                onDismissRequest = recharge::dismiss,
            )
        },
    )
}
