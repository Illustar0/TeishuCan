package com.illustar0.teishucan.platform

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import com.illustar0.teishucan.concurrency.PlatformLock
import com.illustar0.teishucan.concurrency.withLock
import kotlin.coroutines.resume
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 保存前台唯一 [ComponentActivity] 的弱生命周期绑定，供 Android 平台适配器在不污染共享 UI 层的前提下发起运行时权限请求。
 *
 * Activity 销毁而结果尚未返回时立即以 `null` 唤醒等待协程，防止横竖屏重建期间挂起不退。
 */
object AndroidActivityHolder {
    private val lock = PlatformLock()
    private var current: ComponentActivity? = null
    private val pendingCancelCallbacks = LinkedHashSet<() -> Unit>()

    fun attach(activity: ComponentActivity) {
        lock.withLock { current = activity }
    }

    fun detach(activity: ComponentActivity) {
        val toCancel = lock.withLock {
            if (current === activity) current = null
            pendingCancelCallbacks.toList().also { pendingCancelCallbacks.clear() }
        }
        toCancel.forEach { it() }
    }

    val activity: ComponentActivity?
        get() = lock.withLock { current }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun <I, O> request(contract: ActivityResultContract<I, O>, input: I): O? {
        val host = activity ?: return null
        return suspendCancellableCoroutine { continuation ->
            val key = "teishucan_result_${Uuid.random()}"
            var launcher: ActivityResultLauncher<I>? = null
            var detachCallback: (() -> Unit)? = null

            fun cleanup() {
                launcher?.unregister()
                launcher = null
                detachCallback?.let { cb -> lock.withLock { pendingCancelCallbacks.remove(cb) } }
                detachCallback = null
            }

            val onDetached = {
                cleanup()
                if (continuation.isActive) continuation.resume(null)
            }
            detachCallback = onDetached
            lock.withLock {
                if (current !== host) {
                    if (continuation.isActive) continuation.resume(null)
                    return@suspendCancellableCoroutine
                }
                pendingCancelCallbacks.add(onDetached)
            }

            val registered = host.activityResultRegistry.register(key, contract) { output ->
                cleanup()
                if (continuation.isActive) continuation.resume(output)
            }
            launcher = registered
            continuation.invokeOnCancellation { cleanup() }
            try {
                registered.launch(input)
            } catch (cause: Exception) {
                cleanup()
                if (continuation.isActive) continuation.cancel(cause)
            }
        }
    }
}
