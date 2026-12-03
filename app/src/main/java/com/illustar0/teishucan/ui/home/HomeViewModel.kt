package com.illustar0.teishucan.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.data.CampusCardRepository
import com.illustar0.teishucan.data.CampusRefresher
import com.illustar0.teishucan.data.CampusZone
import com.illustar0.teishucan.data.ElectricityRepository
import com.illustar0.teishucan.data.TimetableRepository
import com.illustar0.teishucan.data.ZzuSession
import com.illustar0.teishucan.data.campusMinuteTicks
import com.illustar0.teishucan.domain.AccountState
import com.illustar0.teishucan.domain.MeterReading
import com.illustar0.teishucan.domain.UpcomingClass
import com.illustar0.teishucan.domain.totalKilowattHours
import com.illustar0.teishucan.domain.upcomingClassAfter
import com.illustar0.teishucan.ui.component.OutcomeHaptics
import com.illustar0.zzu.Decimal
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.toLocalDateTime

private val StateStopTimeout = 5.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class HomeViewModel(
    session: ZzuSession,
    timetable: TimetableRepository,
    campusCard: CampusCardRepository,
    electricity: ElectricityRepository,
    private val refresher: CampusRefresher,
) : ViewModel() {
    /** 每分钟重新挑选下一节课，已经开始的课程随之退场。 */
    private val upcomingClass = combine(
        timetable.terms,
        timetable.conflictChoices,
        campusMinuteTicks(),
    ) { terms, choices, now ->
        terms.upcomingClassAfter(now, choices)
    }

    val isRefreshing: StateFlow<Boolean> = refresher.isRefreshing

    val state: StateFlow<HomeState> = combine(
        upcomingClass,
        campusCard.balanceYuan,
        electricity.meters,
        session.account,
    ) { upcoming, balance, meters, account ->
        homeState(upcoming, balance, meters, account)
    }.stateIn(
        viewModelScope,
        // 只在首页可见时计时；转屏等短暂中断不重启上游。
        SharingStarted.WhileSubscribed(stopTimeout = StateStopTimeout),
        homeState(
            timetable.terms.value.upcomingClassAfter(
                Clock.System.now().toLocalDateTime(CampusZone),
                timetable.conflictChoices.value,
            ),
            campusCard.balanceYuan.value,
            electricity.meters.value,
            session.account.value,
        ),
    )

    fun refresh() = refresher.refresh()

    private fun homeState(
        upcomingClass: UpcomingClass,
        campusCardBalanceYuan: Decimal?,
        meters: List<MeterReading>?,
        account: AccountState,
    ) = HomeState(
        upcomingClass = upcomingClass,
        campusCardBalanceYuan = campusCardBalanceYuan,
        electricityKilowattHours = meters?.totalKilowattHours(),
        hasMeters = !meters.isNullOrEmpty(),
        profile = (account as? AccountState.SignedIn)?.profile,
    )
}

@Composable
fun HomeRoute(
    onOpenElectricitySettings: () -> Unit,
    bottomPadding: Dp,
) {
    val viewModel = metroViewModel<HomeViewModel>()
    val recharge = metroViewModel<CampusCardRechargeViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    OutcomeHaptics(recharge.outcomes)

    HomePage(
        state = state,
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
