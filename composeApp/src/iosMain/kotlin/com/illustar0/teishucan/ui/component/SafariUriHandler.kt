package com.illustar0.teishucan.ui.component

import androidx.compose.ui.platform.UriHandler
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/**
 * 网页链接在应用内的 `SFSafariViewController` 中打开，与 Android 的 Custom Tabs 对应；其他协议与关闭应用内浏览时
 * 交给 [defaultUriHandler] 由系统处理。
 */
class SafariUriHandler(
    private val defaultUriHandler: UriHandler,
    private val useInAppBrowser: Boolean = true,
) : UriHandler {
    override fun openUri(uri: String) {
        val url = requireNotNull(NSURL.URLWithString(uri)) { "Malformed link" }
        val scheme = url.scheme?.lowercase()
        if (!useInAppBrowser || (scheme != "https" && scheme != "http")) {
            defaultUriHandler.openUri(uri)
            return
        }
        val presenter = requireNotNull(topViewController()) { "No view controller can present this web link" }
        presenter.presentViewController(SFSafariViewController(uRL = url), animated = true, completion = null)
    }
}

/** 当前前台窗口最上层的页面：有弹出页时要从它上面再弹出，否则 UIKit 会拒绝展示。 */
private fun topViewController(): UIViewController? {
    val window = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
        .firstOrNull { it.isKeyWindow() }
    var controller = window?.rootViewController
    while (controller?.presentedViewController != null) controller = controller.presentedViewController
    return controller
}
