package com.illustar0.teishucan.concurrency

/** 保护非挂起临界区的轻量级互斥锁，用于日志环形缓冲与下载状态切换。 */
internal expect class PlatformLock() {
    fun lock()

    fun unlock()
}

internal inline fun <T> PlatformLock.withLock(block: () -> T): T {
    lock()
    try {
        return block()
    } finally {
        unlock()
    }
}
