package com.illustar0.teishucan.platform

/**
 * 一项平台能力在当前平台是否可用，可用时附带实现。
 *
 * 各平台的依赖图在创建时决定提供哪一种。调用方要先确认可用，才能拿到 [Available.api]。
 */
sealed interface PlatformFeature<out T : Any> {
    class Available<out T : Any>(val api: T) : PlatformFeature<T>

    data object Unavailable : PlatformFeature<Nothing>
}
