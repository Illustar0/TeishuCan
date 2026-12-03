package com.illustar0.teishucan.concurrency

/** 保护非挂起临界区的轻量级互斥锁，用于日志环形缓冲与下载状态切换。 */
internal class PlatformLock {
    private val monitor = Any()

    inline fun <T> withLock(block: () -> T): T = synchronized(monitor, block)
}
