package com.illustar0.teishucan.platform

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

internal actual object PlatformCapabilities {
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    actual val isShaderEffectSupported: Boolean
        get() = isRuntimeShaderSupported()

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    actual val isWallpaperColorSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    actual val isPredictiveBackSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    actual val isNotificationPermissionRequired: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.BAKLAVA)
    actual val isLiveUpdateSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    actual val isSystemCopyConfirmationShown: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    actual val isSystemPasswordManagerSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    actual val isInAppBrowserSupported: Boolean
        get() = true

    actual val isSelfInstallUpdateSupported: Boolean
        get() = true

    actual val isSystemCalendarSupported: Boolean
        get() = true

    actual val isDiagnosticsSupported: Boolean
        get() = true
}
