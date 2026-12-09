package com.illustar0.teishucan.platform

import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

internal actual object PlatformCapabilities {
    actual val isShaderEffectSupported: Boolean
        get() = isRuntimeShaderSupported()

    actual val isWallpaperColorSupported: Boolean
        get() = false

    actual val isPredictiveBackSupported: Boolean
        get() = false

    actual val isNotificationPermissionRequired: Boolean
        get() = true

    /** 实时活动需要单独的 Widget Extension，暂不提供。 */
    actual val isLiveUpdateSupported: Boolean
        get() = false

    actual val isSystemCopyConfirmationShown: Boolean
        get() = false

    /** 由 SFSafariViewController 提供。 */
    actual val isInAppBrowserSupported: Boolean
        get() = true

    actual val isPullToRefreshSupported: Boolean
        get() = true
}
