package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.concurrency.RefreshQueue
import com.illustar0.teishucan.concurrency.refreshAll
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.domain.AccountState
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val log = Logger.withTag("TeishuCan.Refresh")

/**
 * 全应用数据的刷新入口：首页下拉调用 [refresh]，自动刷新由 [refreshOnForeground] 安排。
 *
 * 各数据域独立维护刷新状态与核对时间，互不阻塞，也不归属任何页面，
 * 所以无论应用恢复到哪一页，过期数据都会各自更新。
 */
@SingleIn(AppScope::class)
@Inject
class CampusRefresher(
    private val session: ZzuSession,
    timetable: TimetableRepository,
    campusCard: CampusCardRepository,
    electricity: ElectricityRepository,
    portrait: PortraitRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** 全部数据域。余额常变，电量下降缓慢，课表、个人资料与头像很少变动。 */
    private val sources = listOf(
        RefreshSource(maxAge = 5.minutes, campusCard.isRefreshing, campusCard::isStaleAt, campusCard::refresh),
        RefreshSource(maxAge = 30.minutes, electricity.isRefreshing, electricity::isStaleAt, electricity::refresh),
        RefreshSource(maxAge = 12.hours, timetable.isRefreshing, timetable::isStaleAt, timetable::refresh),
        RefreshSource(
            maxAge = 12.hours,
            isRefreshing = session.isProfileRefreshing,
            isStale = session::isProfileStaleAt,
            refresh = session::refreshProfile,
        ),
        RefreshSource(maxAge = 12.hours, portrait.isRefreshing, portrait::isStaleAt, portrait::refresh),
    )

    /** 手动刷新的失败，与当前在哪一页无关。 */
    val refreshFailure = PendingFailure()
    private val manualRefresh = RefreshQueue {
        log.i { "Started manual refresh" }
        refreshFailure.capture { refreshAll(sources.map(RefreshSource::refresh)) }
    }

    val isRefreshing: StateFlow<Boolean> = combine(
        listOf(manualRefresh.isRefreshing) + sources.map(RefreshSource::isRefreshing),
    ) { states -> states.any { it } }
        .stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch { manualRefresh.run() }
    }

    fun refresh() = manualRefresh.request()

    /** 全应用唯一的自动刷新：应用进入前台时，或在前台完成登录时。 */
    fun refreshOnForeground(isForeground: Flow<Boolean>) {
        val isSignedIn = session.account.map { it is AccountState.SignedIn }
        scope.launch {
            combine(isForeground, isSignedIn) { foreground, signedIn -> foreground to signedIn }
                .distinctUntilChanged()
                .collect { (foreground, signedIn) ->
                    if (!signedIn) {
                        sources.forEach(RefreshSource::cancel)
                    } else if (foreground) {
                        log.i { "Refreshing stale data: app entered foreground" }
                        refreshStale()
                    }
                }
        }
    }

    /** 只更新已经过期的数据。各自独立并发执行，失败不提示：屏幕上仍有上次的数据，想要最新的用户会自己下拉。 */
    private fun refreshStale() {
        val now = Clock.System.now()
        sources.forEach { it.refreshIfStale(scope, now) }
    }
}

/**
 * 单个数据域的刷新任务。手动刷新直接调用 [refresh]；自动刷新通过 [refreshIfStale] 仅在数据过期时触发，
 * 并独立跟踪正在执行的刷新协程，避免某个后端变慢或失败时阻塞其他数据域在下次回到前台时刷新。
 */
internal class RefreshSource(
    private val maxAge: Duration,
    val isRefreshing: StateFlow<Boolean>,
    private val isStale: suspend (now: Instant, maxAge: Duration) -> Boolean,
    val refresh: suspend () -> Unit,
) {
    private var inFlight: Job? = null

    fun refreshIfStale(scope: CoroutineScope, now: Instant) {
        if (inFlight?.isActive == true || isRefreshing.value) return
        inFlight = scope.launch {
            if (!isStale(now, maxAge)) return@launch
            try {
                refresh()
            } catch (cause: CancellationException) {
                throw cause
            } catch (_: Exception) {
                // 抛出失败的地方已经记录了日志，例如 ZzuSession。
            }
        }
    }

    fun cancel() {
        inFlight?.cancel()
        inFlight = null
    }
}
