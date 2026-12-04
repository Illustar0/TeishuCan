package com.illustar0.teishucan.concurrency

import platform.Foundation.NSRecursiveLock

/** 选用可重入的 `NSRecursiveLock`（而非不可重入的 `NSLock`），避免同一线程嵌套加锁时死锁。 */
internal actual class PlatformLock {
    private val delegate = NSRecursiveLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
