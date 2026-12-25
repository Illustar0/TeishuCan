package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import okio.IOException

internal const val ElectricityWidgetBindingsFileName = "electricity_widget_bindings.json"
internal val PendingWidgetClaimTtl = 30.seconds

private val log = Logger.withTag("TeishuCan.ElectricityWidget")

@Serializable
internal data class PendingElectricityWidgetClaim(
    val meterId: String,
    val expiresAt: Instant,
)

@Serializable
internal data class StoredElectricityWidgetBindings(
    val meterByWidgetId: Map<Int, String> = emptyMap(),
    val pendingClaims: List<PendingElectricityWidgetClaim> = emptyList(),
)

/**
 * 桌面各电表小组件实例（`appWidgetId`）与本地电表（`ElectricityMeter.id`）的绑定映射，
 * 以及实验室 HyperOS 直装广播发出后等待新分配 `appWidgetId` 认领的短时队列。
 */
@SingleIn(AppScope::class)
@Inject
class ElectricityWidgetBindings(stores: JsonDataStoreFactory) {
    private val store = stores.create(
        name = ElectricityWidgetBindingsFileName,
        defaultValue = StoredElectricityWidgetBindings(),
        serializer = StoredElectricityWidgetBindings.serializer(),
    )

    val bindings: Flow<Map<Int, String>> = store.data
        .map { it.meterByWidgetId }
        .distinctUntilChanged()

    suspend fun bind(appWidgetId: Int, meterId: String) {
        modify("bind electricity widget $appWidgetId") { current ->
            current.copy(meterByWidgetId = current.meterByWidgetId + (appWidgetId to meterId))
        }
    }

    suspend fun unbind(appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val removed = appWidgetIds.toSet()
        modify("unbind electricity widgets") { current ->
            current.copy(meterByWidgetId = current.meterByWidgetId - removed)
        }
    }

    suspend fun restore(oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        if (oldWidgetIds.isEmpty() || newWidgetIds.isEmpty()) return
        modify("restore electricity widget bindings") { current ->
            val updated = current.meterByWidgetId.toMutableMap()
            for ((oldId, newId) in oldWidgetIds.zip(newWidgetIds)) {
                val meterId = updated.remove(oldId) ?: continue
                updated[newId] = meterId
            }
            current.copy(meterByWidgetId = updated)
        }
    }

    suspend fun enqueuePendingInstall(meterId: String, now: Instant) {
        modify("enqueue pending HyperOS electricity widget install") { current ->
            val active = current.pendingClaims.filter { now <= it.expiresAt }
            val claim = PendingElectricityWidgetClaim(
                meterId = meterId,
                expiresAt = now + PendingWidgetClaimTtl,
            )
            current.copy(pendingClaims = active + claim)
        }
    }

    /** 按先进先出顺序为尚未绑定的 [appWidgetIds] 认领未过期的直装电表，返回是否有新绑定生效。 */
    suspend fun claimPendingInstalls(appWidgetIds: IntArray, now: Instant): Boolean {
        if (appWidgetIds.isEmpty()) return false
        var didClaim = false
        modify("claim pending HyperOS electricity widget install") { current ->
            val activeClaims = current.pendingClaims.filter { now <= it.expiresAt }
            val unboundIds = appWidgetIds.distinct().filter { it !in current.meterByWidgetId }
            val claimCount = minOf(unboundIds.size, activeClaims.size)
            if (claimCount == 0) {
                didClaim = false
                if (activeClaims.size == current.pendingClaims.size) {
                    current
                } else {
                    current.copy(pendingClaims = activeClaims)
                }
            } else {
                didClaim = true
                val claimedPairs = (0 until claimCount).associate { index ->
                    unboundIds[index] to activeClaims[index].meterId
                }
                current.copy(
                    meterByWidgetId = current.meterByWidgetId + claimedPairs,
                    pendingClaims = activeClaims.drop(claimCount),
                )
            }
        }
        return didClaim
    }

    private suspend fun modify(
        action: String,
        transform: (StoredElectricityWidgetBindings) -> StoredElectricityWidgetBindings,
    ) {
        try {
            store.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not $action: $cause" }
        }
    }
}
