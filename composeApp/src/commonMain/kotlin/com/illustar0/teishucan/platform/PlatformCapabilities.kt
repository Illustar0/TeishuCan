package com.illustar0.teishucan.platform

/** 当前平台与系统版本支持的可选能力，供界面隐藏不适用选项或按能力降级，无需在共享 UI 层按平台分支。 */
internal expect object PlatformCapabilities {
    /** 模糊、液态玻璃与动态背景都靠运行时着色器绘制。 */
    val isShaderEffectSupported: Boolean

    val isWallpaperColorSupported: Boolean

    val isPredictiveBackSupported: Boolean

    /** 发通知需用户在运行时授予通知权限。 */
    val isNotificationPermissionRequired: Boolean

    /** 常驻通知能提升为实时动态（Live Update），用户也能按应用关闭它。 */
    val isLiveUpdateSupported: Boolean

    /** 内容复制到剪贴板后系统自带确认提示，应用不必重复提示。 */
    val isSystemCopyConfirmationShown: Boolean

    /** 外部链接能在应用内的浏览器页面打开，用户可以在它和系统浏览器之间选择。 */
    val isInAppBrowserSupported: Boolean

    /** 是否以触摸下拉作为主要刷新手势；不支持的平台在页面顶栏提供显式刷新按钮。 */
    val isPullToRefreshSupported: Boolean
}
