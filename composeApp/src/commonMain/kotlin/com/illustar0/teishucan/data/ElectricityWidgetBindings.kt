package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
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
internal data class UnboundElectricityWidgetRecord(
    val appWidgetId: Int,
    val meterId: String,
    val expiresAt: Instant,
)

@Serializable
internal data class StoredElectricityWidgetBindings(
    val meterByWidgetId: Map<Int, String> = emptyMap(),
    val pendingClaims: List<PendingElectricityWidgetClaim> = emptyList(),
    val recentlyUnbound: List<UnboundElectricityWidgetRecord> = emptyList(),
)

/**
 * 桌面各电表小组件实例（`appWidgetId`）与本地电表（`ElectricityMeter.id`）的绑定映射，
 * 以及实验室 HyperOS 直装认领队列与跨宿主（如桌面与负一屏互移）乱序删除短时恢复记录。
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
            current.copy(
                meterByWidgetId = current.meterByWidgetId + (appWidgetId to meterId),
                recentlyUnbound = current.recentlyUnbound.filterNot { it.appWidgetId == appWidgetId },
            )
        }
    }

    suspend fun unbind(appWidgetIds: IntArray, now: Instant = Clock.System.now()) {
        if (appWidgetIds.isEmpty()) return
        val removedIds = appWidgetIds.toSet()
        modify("unbind electricity widgets") { current ->
            val activeTombstones = current.recentlyUnbound
                .filter { now <= it.expiresAt && it.appWidgetId !in removedIds }
            val newlyRemoved = removedIds.mapNotNull { id ->
                current.meterByWidgetId[id]?.let { meterId ->
                    UnboundElectricityWidgetRecord(
                        appWidgetId = id,
                        meterId = meterId,
                        expiresAt = now + PendingWidgetClaimTtl,
                    )
                }
            }
            current.copy(
                meterByWidgetId = current.meterByWidgetId - removedIds,
                recentlyUnbound = activeTombstones + newlyRemoved,
            )
        }
    }

    suspend fun restore(
        oldWidgetIds: IntArray,
        newWidgetIds: IntArray,
        now: Instant = Clock.System.now(),
    ): Boolean {
        if (oldWidgetIds.isEmpty() || newWidgetIds.isEmpty()) return false
        var didRestore = false
        modify("restore electricity widget bindings") { current ->
            val updated = current.meterByWidgetId.toMutableMap()
            val activeTombstones = current.recentlyUnbound
                .filter { now <= it.expiresAt }
                .associateByTo(mutableMapOf()) { it.appWidgetId }
            for ((oldId, newId) in oldWidgetIds.zip(newWidgetIds)) {
                val meterId = updated.remove(oldId)
                    ?: activeTombstones.remove(oldId)?.meterId
                    ?: continue
                updated[newId] = meterId
                didRestore = true
            }
            if (!didRestore && activeTombstones.size == current.recentlyUnbound.size) {
                current
            } else {
                current.copy(
                    meterByWidgetId = updated,
                    recentlyUnbound = activeTombstones.values.toList(),
                )
            }
        }
        return didRestore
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
