import SwiftUI
import WidgetKit

@main
struct ClassWidgetsBundle: WidgetBundle {
    var body: some Widget {
        NextClassWidget()
        NextClassTimeWidget()
        TodayClassesWidget()
        LockScreenClassWidget()
    }
}
