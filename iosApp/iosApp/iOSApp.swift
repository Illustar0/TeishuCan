import ComposeApp
import SwiftUI

@main
struct iOSApp: App {
    init() {
        // 对应 Android 的 Application.onCreate：在第一个界面出现前构建依赖图并启动常驻协调器。
        MainViewControllerKt.startApplication()
    }

    var body: some Scene {
        WindowGroup {
            // 安全区与键盘避让都由 Compose 的 WindowInsets 处理。
            ComposeView().ignoresSafeArea()
        }
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
