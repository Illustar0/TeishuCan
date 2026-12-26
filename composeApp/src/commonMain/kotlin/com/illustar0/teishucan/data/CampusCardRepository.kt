package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.concurrency.RefreshTracker
import com.illustar0.teishucan.domain.CampusCardSnapshot
import com.illustar0.teishucan.domain.CampusFeature
import com.illustar0.teishucan.domain.PaymentChannel
import com.illustar0.teishucan.domain.RechargeOrder
import com.illustar0.zzu.Decimal
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.nullable

internal const val CampusCardSnapshotFileName = "campus_card_snapshot.json"

private val log = Logger.withTag("TeishuCan.CampusCard")

/** 校园卡余额与充值，独立维护自身的刷新状态和快照核对时间。 */
@SingleIn(AppScope::class)
@Inject
class CampusCardRepository(
    private val session: ZzuSession,
    stores: JsonDataStoreFactory,
) {
    private val balance = stores.createSnapshotStore(
        name = CampusCardSnapshotFileName,
        initial = null,
        serializer = Decimal.serializer().nullable,
        session = session.state,
    )
    private val refreshTracker = RefreshTracker()

    val balanceYuan: StateFlow<Decimal?> = balance.value
    val isRefreshing: StateFlow<Boolean> = refreshTracker.isRefreshing

    /** 会话恢复后的校园卡余额与最近一次向服务端核对的时间。 */
    val restoredCampusCard: Flow<CampusCardSnapshot> = balance.restoredSnapshot
        .map { snapshot -> CampusCardSnapshot(balanceYuan = snapshot.value, fetchedAt = snapshot.fetchedAt) }
        .distinctUntilChanged()

    suspend fun isStaleAt(now: Instant, maxAge: Duration): Boolean = balance.isStaleAt(now, maxAge)

    suspend fun refresh() = refreshTracker.track {
        val refreshVersion = balance.nextRefreshVersion()
        session.request(CampusFeature.CampusCard) {
            val amount = ecard().balance()
            balance.update(this, refreshVersion) { amount }
        }
    }

    /** 余额可能已在应用外变化，例如在收银台付了款。下次自动刷新时必定更新。 */
    fun expire() {
        balance.expire()
        log.i { "Expired campus card balance" }
    }

    suspend fun clearCache() {
        balance.clear()
    }

    suspend fun createRechargeOrder(amountYuan: Decimal): RechargeOrder {
        require(amountYuan > Decimal.ZERO)
        val order = session.request(CampusFeature.CampusCard) {
            val card = ecard()
            val order = card.createRechargeOrder(amountYuan)
            RechargeOrder(
                amountYuan = order.amount,
                channels = card.paymentChannels(order).map { PaymentChannel(it.name, order.checkoutUrlFor(it)) },
            )
        }
        log.i { "Created campus card recharge order" }
        return order
    }
}
