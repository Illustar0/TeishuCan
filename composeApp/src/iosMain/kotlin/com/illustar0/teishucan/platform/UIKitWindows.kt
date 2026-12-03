package com.illustar0.teishucan.platform

import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/** 当前前台场景的主窗口。 */
internal fun keyWindow(): UIWindow? = UIApplication.sharedApplication.connectedScenes
    .filterIsInstance<UIWindowScene>()
    .flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
    .firstOrNull { it.isKeyWindow() }

/** 主窗口最上层的页面：有弹出页时要从它上面再弹出，否则 UIKit 会拒绝展示。 */
internal fun topViewController(): UIViewController? {
    var controller = keyWindow()?.rootViewController
    while (controller?.presentedViewController != null) controller = controller.presentedViewController
    return controller
}
