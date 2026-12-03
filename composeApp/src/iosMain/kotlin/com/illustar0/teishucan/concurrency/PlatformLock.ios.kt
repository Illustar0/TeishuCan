package com.illustar0.teishucan.concurrency

import platform.Foundation.NSRecursiveLock

/** 与 Android 的 `ReentrantLock` 一样可重入，同一线程嵌套加锁不会自锁。 */
internal actual class PlatformLock {
    private val delegate = NSRecursiveLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
