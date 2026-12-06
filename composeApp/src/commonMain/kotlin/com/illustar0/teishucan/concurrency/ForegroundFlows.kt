package com.illustar0.teishucan.concurrency

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.runningFold

/**
 * 在上游发出新值，或 [isForeground] 从后台变为前台时，再次发出上游的当前值。
 * 进入后台时不额外发出。
 */
internal fun <T> Flow<T>.repeatOnForeground(isForeground: Flow<Boolean>): Flow<T> {
    val foregroundTurns = isForeground.distinctUntilChanged()
        .runningFold(0) { turns, foreground -> if (foreground) turns + 1 else turns }
        .distinctUntilChanged()
    return combine(this, foregroundTurns) { current, _ -> current }
}
