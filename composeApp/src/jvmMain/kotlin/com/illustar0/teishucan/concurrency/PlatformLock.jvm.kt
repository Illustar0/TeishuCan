package com.illustar0.teishucan.concurrency

import java.util.concurrent.locks.ReentrantLock

internal actual class PlatformLock {
    private val delegate = ReentrantLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
