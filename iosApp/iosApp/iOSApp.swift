import ComposeApp
import SwiftUI
import WidgetKit

@main
struct iOSApp: App {
    init() {
        // 在首个场景创建前完成共享层的单次启动初始化，并注入 WidgetKit 刷新回调。
        MainViewControllerKt.startApplication {
            WidgetCenter.shared.reloadAllTimelines()
        }
    }

    var body: some Scene {
        WindowGroup {
            // 安全区与键盘避让都由 Compose 的 WindowInsets 处理。
            ComposeView()
                .ignoresSafeArea()
                .onOpenURL { url in
                    MainViewControllerKt.handleOpenUrl(urlString: url.absoluteString)
                }
        }
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
