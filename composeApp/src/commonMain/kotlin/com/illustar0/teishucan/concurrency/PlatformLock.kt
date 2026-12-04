package com.illustar0.teishucan.concurrency

/** 保护非挂起短临界区的平台互斥锁。 */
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
