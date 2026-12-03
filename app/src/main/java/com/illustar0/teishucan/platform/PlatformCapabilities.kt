package com.illustar0.teishucan.platform

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

/**
 * 系统版本决定的可选能力。应用自己的代码只在这里判断系统版本：设置页据此隐藏用不了的选项，功能据此降级。
 *
 * 从上游移植的特效组件保持原样，直接调用 Miuix 的 [isRuntimeShaderSupported]，与 [isShaderEffectSupported] 同义。
 */
internal object PlatformCapabilities {
    /** 模糊、液态玻璃与动态背景都靠运行时着色器绘制。 */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    val isShaderEffectSupported: Boolean
        get() = isRuntimeShaderSupported()

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    val isWallpaperColorSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    val isPredictiveBackSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /** 发通知要用户在运行时授予 POST_NOTIFICATIONS。 */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    val isNotificationPermissionRequired: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** 常驻通知能提升为实时动态（Live Update），用户也能按应用关闭它。 */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.BAKLAVA)
    val isLiveUpdateSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    /** 内容复制到剪贴板后，系统会自己显示带预览的确认，应用不必再提示。 */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    val isSystemCopyConfirmationShown: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** 系统密码管理器能通过 Credential Manager 保存和填入密码。 */
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    val isSystemPasswordManagerSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /** 支持在应用内下载安装包并拉起系统安装器完成自更新。 */
    val isSelfInstallUpdateSupported: Boolean
        get() = true
}
