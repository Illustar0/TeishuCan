package com.illustar0.teishucan.platform

import dev.nucleusframework.core.runtime.Platform
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

internal actual object PlatformCapabilities {
    actual val isShaderEffectSupported: Boolean
        get() = isRuntimeShaderSupported()

    actual val isWallpaperColorSupported: Boolean
        get() = false

    actual val isPredictiveBackSupported: Boolean
        get() = false

    actual val isNotificationPermissionRequired: Boolean
        get() = Platform.Current == Platform.MacOS

    actual val isLiveUpdateSupported: Boolean
        get() = false

    actual val isSystemCopyConfirmationShown: Boolean
        get() = false

    actual val isInAppBrowserSupported: Boolean
        get() = false

    actual val isPullToRefreshSupported: Boolean
        get() = false
}
