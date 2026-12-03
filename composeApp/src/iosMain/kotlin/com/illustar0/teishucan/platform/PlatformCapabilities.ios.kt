package com.illustar0.teishucan.platform

import swiftPMImport.TeishuCan.composeApp.FIRApp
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

    /** iOS 不允许应用主动拉起密码面板，由键盘上方的自动填充建议接管。 */
    actual val isSystemPasswordManagerSupported: Boolean
        get() = false

    actual val isInAppBrowserSupported: Boolean
        get() = true

    /** App Store 之外不能自行安装应用，只做版本提示。 */
    actual val isSelfInstallUpdateSupported: Boolean
        get() = false

    actual val isSystemCalendarSupported: Boolean
        get() = true

    /** 只有打包了 Firebase 配置文件的构建才会初始化 Firebase。 */
    actual val isDiagnosticsSupported: Boolean
        get() = FIRApp.defaultApp() != null
}
