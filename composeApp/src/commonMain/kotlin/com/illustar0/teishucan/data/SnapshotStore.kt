package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.concurrent.atomics.update
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import okio.IOException

private val log = Logger.withTag("TeishuCan.Snapshot")

/** [signInId] 对应的登录期间查询到的 [value]，[fetchedAt] 是最近一次与服务端核对的时间。 */
@Serializable
internal data class Snapshot<T>(
    val signInId: String,
    val fetchedAt: Instant?,
    val value: T,
)

/** 会话恢复后的快照值 [value] 与最近一次向服务端核对的时间 [fetchedAt]。 */
internal data class RestoredSnapshot<out T>(
    val value: T,
    val fetchedAt: Instant?,
)

/** [SnapshotStore] 所需的登录状态：会话是否已恢复，以及当前是哪一次登录。 */
internal interface SnapshotSession {
    /** 是否仍在恢复本机保存的会话，这时还不知道快照有没有主人。 */
    val isRestoring: Boolean

    /** 当前登录的身份，引用相等即同一次登录。没有已完成的登录时为 null。 */
    val snapshotOwner: Any?

    /** 当前登录写在快照里的标识，跨进程保持不变。没有已完成的登录时为 null。 */
    val snapshotSignInId: String?
}

/**
 * 一个数据域在当前这次登录期间查询到的数据，存在它独占的 DataStore 里。冷启动恢复登录后直接读回，刷新完成之前也有内容可显示。
 *
 * 每次写入都是对 DataStore 的一次原子更新：在同一次更新里核对写入方仍是当前登录，再改写属于它的快照，
 * 并发的写入不会互相覆盖，结束了的登录也写不进来。快照只属于写下它的那次登录，登录结束或换了登录就从磁盘删掉。
 */
@OptIn(ExperimentalAtomicApi::class)
internal class SnapshotStore<T>(
    private val store: JsonDataStore<Snapshot<T>?>,
    private val initial: T,
    private val session: StateFlow<SnapshotSession>,
    private val scope: CoroutineScope,
) {
    private val refreshVersions = AtomicLong(0L)

    /**
     * 允许刷新写入的最低序号：随成功写入、[expire] 或 [clear] 单调递增。
     *
     * 只能留在内存里：DataStore 每次更新都从文件重新解码当前值，未序列化的字段在那里读不到。
     */
    private val acceptedVersion = AtomicLong(0L)

    val value: StateFlow<T> = combine(session, store.data) { state, snapshot -> snapshot.valueFor(state) }
        .stateIn(scope, SharingStarted.Eagerly, initial)

    /** 会话恢复之后的快照值与最近核对时间；恢复完成之前不发出，免得把尚未读出的会话当成空快照。 */
    val restoredSnapshot: Flow<RestoredSnapshot<T>> =
        combine(session.filter { !it.isRestoring }, store.data) { state, snapshot ->
            val matched = snapshot?.takeIf { it.signInId == state.snapshotSignInId }
            RestoredSnapshot(value = matched.valueOrInitial(), fetchedAt = matched?.fetchedAt)
        }.distinctUntilChanged()

    /** 会话恢复之后的 [value]。恢复完成之前不发出，免得把还不知道的数据当成空的。 */
    val restoredValue: Flow<T> = restoredSnapshot.map { it.value }.distinctUntilChanged()

    init {
        scope.launch {
            // 会话恢复完成后才知道快照还有没有主人。存档更新会替换 SignIn 实例，只有换了登录才需要检查。
            session.filter { !it.isRestoring }
                .map { it.snapshotSignInId }
                .distinctUntilChanged()
                .collect { discardOrphan() }
        }
    }

    fun nextRefreshVersion(): Long = refreshVersions.incrementAndFetch()

    /**
     * 写入 [owner] 刷新得到的数据。请求可以并行，写入以请求开始的顺序 [refreshVersion] 为准，
     * 它要在发出请求之前由 [nextRefreshVersion] 取得。
     */
    suspend fun update(owner: Any, refreshVersion: Long, transform: (T) -> T) {
        val fetchedAt = Clock.System.now()
        modify(owner) { signInId, current ->
            if (refreshVersion < acceptedVersion.load()) {
                current
            } else {
                acceptVersion(refreshVersion)
                Snapshot(signInId, fetchedAt, transform(current.valueOrInitial()))
            }
        }
    }

    /** 补充一部分数据而不算作整体核对过，例如加载另一个学期。其余同 [update]。 */
    suspend fun amend(owner: Any, transform: (T) -> T) {
        modify(owner) { signInId, current ->
            current?.copy(value = transform(current.value)) ?: Snapshot(signInId, null, transform(initial))
        }
    }

    /** 让当前数据下次自动刷新时必定更新，数据本身照常显示。在调用之前开始的刷新不会再把它标回新鲜。 */
    fun expire() {
        val owner = session.value.snapshotOwner ?: return
        val expireVersion = nextRefreshVersion()
        scope.launch {
            try {
                modify(owner) { _, current ->
                    if (current == null || acceptedVersion.load() > expireVersion) {
                        current
                    } else {
                        acceptVersion(expireVersion)
                        current.copy(fetchedAt = null)
                    }
                }
            } catch (cause: IOException) {
                log.e(cause) { "Could not expire snapshot: $cause" }
            }
        }
    }

    /** 清空已保存的快照，并使此前发起的刷新无法再写入结果。 */
    suspend fun clear() {
        acceptVersion(nextRefreshVersion())
        store.update { null }
    }

    /** [clear] 不经过 DataStore 的写锁，所以只升不降，不会被并发的写入拉回去。 */
    private fun acceptVersion(version: Long) {
        acceptedVersion.update { maxOf(it, version) }
    }

    /**
     * 当前登录的数据在 [now] 是否需要重新核对：从未核对、被 [expire] 过、超过 [maxAge] 未核对，
     * 或不满足 [isComplete]（例如缺少新添加的项目）。系统时钟被往回调过也算过期，否则会一直显得新鲜。
     *
     * 没有登录时没有可刷新的内容，不算过期。
     */
    suspend fun isStaleAt(now: Instant, maxAge: Duration, isComplete: (T) -> Boolean = { true }): Boolean {
        val signInId = session.value.snapshotSignInId ?: return false
        val snapshot = store.data.first()?.takeIf { it.signInId == signInId }
        return snapshot == null || isStaleTimestamp(snapshot.fetchedAt, now, maxAge) || !isComplete(snapshot.value)
    }

    /**
     * 在一次原子更新里核对 [owner] 仍是当前登录，再以 [transform] 改写属于它的快照，不是就什么也不写。
     * 写入失败时抛出 [IOException]，保存的快照保持原样。
     */
    private suspend fun modify(
        owner: Any,
        transform: (signInId: String, current: Snapshot<T>?) -> Snapshot<T>?,
    ) {
        store.update { stored ->
            val current = session.value
            val signInId = current.snapshotSignInId
            if (signInId == null || current.snapshotOwner !== owner) return@update stored
            transform(signInId, stored?.takeIf { it.signInId == signInId })
        }
    }

    /** 删掉不属于当前登录的快照。按更新时的会话判断，晚到的通知不会删掉新登录刚写下的快照；快照仍有主人时不写盘。 */
    private suspend fun discardOrphan() {
        try {
            store.update { stored -> stored?.takeIf { it.signInId == session.value.snapshotSignInId } }
        } catch (cause: IOException) {
            log.e(cause) { "Could not discard orphaned snapshot: $cause" }
        }
    }

    private fun Snapshot<T>?.valueOrInitial(): T = if (this != null) value else initial

    private fun Snapshot<T>?.valueFor(state: SnapshotSession): T =
        this?.takeIf { it.signInId == state.snapshotSignInId }.valueOrInitial()
}

/** [fetchedAt] 在 [now] 是否已经过期：从未核对、超过 [maxAge]，或系统时钟被往回调过。 */
internal fun isStaleTimestamp(fetchedAt: Instant?, now: Instant, maxAge: Duration): Boolean =
    fetchedAt == null || now - fetchedAt !in Duration.ZERO..maxAge
