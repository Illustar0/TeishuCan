package com.illustar0.teishucan.ui.component

import androidx.compose.ui.platform.UriHandler
import com.illustar0.teishucan.platform.topViewController
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController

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
