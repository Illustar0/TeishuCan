import SwiftUI
import WidgetKit

/// 按当前深浅色和系统渲染模式解析小组件配色。
/// 全彩模式沿用应用主题；着色与清透模式下改用系统前景色，靠不透明度与 `.widgetAccentable()` 保持层次。
struct ResolvedWidgetColors {
    let surface: Color
    let content: Color
    let primary: Color
    let separator: Color
    let isFullColor: Bool

    static let defaultPalette = WidgetPalette(
        surface: DynamicArgb(light: 0xFFFFFFFF, dark: 0xFF242424),
        content: DynamicArgb(light: 0xFF000000, dark: 0xFFF2F2F2),
        primary: DynamicArgb(light: 0xFF3482FF, dark: 0xFF277AF7),
        separator: DynamicArgb(light: 0x66000000, dark: 0x6BFFFFFF)
    )

    init(palette: WidgetPalette?, colorScheme: ColorScheme, renderingMode: WidgetRenderingMode) {
        let resolved = palette ?? Self.defaultPalette
        isFullColor = renderingMode == .fullColor
        if isFullColor {
            surface = resolved.surface.color(for: colorScheme)
            content = resolved.content.color(for: colorScheme)
            primary = resolved.primary.color(for: colorScheme)
            separator = resolved.separator.color(for: colorScheme)
        } else {
            surface = .clear
            content = .primary
            primary = .primary
            separator = .primary.opacity(0.45)
        }
    }

    var meta: Color { content.opacity(0.8) }
    var label: Color { content.opacity(0.6) }
    var caption: Color { content.opacity(0.45) }
    var divider: Color { content.opacity(0.12) }

    func periodColor(for mark: PeriodMark) -> Color {
        switch mark {
        case .free:
            content.opacity(0.08)
        case .finished:
            content.opacity(0.32)
        case .focus:
            primary
        case .later:
            primary.opacity(0.42)
        }
    }
}

private extension DynamicArgb {
    func color(for colorScheme: ColorScheme) -> Color {
        let argb = colorScheme == .dark ? dark : light
        let alpha = Double((argb >> 24) & 0xFF) / 255.0
        let red = Double((argb >> 16) & 0xFF) / 255.0
        let green = Double((argb >> 8) & 0xFF) / 255.0
        let blue = Double(argb & 0xFF) / 255.0
        return Color(.sRGB, red: red, green: green, blue: blue, opacity: alpha)
    }
}

/// 按应用内选定的语言读取小组件文案，并按校历时区格式化日期与时刻。
struct WidgetLocalization {
    let locale: Locale
    let is24Hour: Bool
    private let bundle: Bundle
    private let timeFormatter: DateFormatter
    private let weekdayFormatter: DateFormatter
    private let monthDayFormatter: DateFormatter

    init(languageTag: String?) {
        let resolvedLocale: Locale
        let resolvedBundle: Bundle
        if let languageTag, !languageTag.isEmpty {
            resolvedLocale = Locale(identifier: languageTag)
            if let path = Bundle.main.path(forResource: languageTag, ofType: "lproj"),
               let languageBundle = Bundle(path: path)
            {
                resolvedBundle = languageBundle
            } else {
                resolvedBundle = .main
            }
        } else {
            resolvedLocale = Locale.autoupdatingCurrent
            resolvedBundle = .main
        }
        locale = resolvedLocale
        bundle = resolvedBundle

        // 系统“24 小时制”开关只体现在 `autoupdatingCurrent` 的 `j` 模板中；应用内指定了语言时也要保留这一偏好。
        let hourFormat = DateFormatter.dateFormat(
            fromTemplate: "j",
            options: 0,
            locale: Locale.autoupdatingCurrent
        ) ?? ""
        let uses24Hour = !hourFormat.contains("a")
        is24Hour = uses24Hour

        let time = DateFormatter()
        time.locale = resolvedLocale
        time.timeZone = CampusClock.timeZone
        time.setLocalizedDateFormatFromTemplate(uses24Hour ? "Hm" : "hm")
        timeFormatter = time

        let weekday = DateFormatter()
        weekday.locale = resolvedLocale
        weekday.timeZone = CampusClock.timeZone
        weekday.setLocalizedDateFormatFromTemplate("EEE")
        weekdayFormatter = weekday

        let monthDay = DateFormatter()
        monthDay.locale = resolvedLocale
        monthDay.timeZone = CampusClock.timeZone
        monthDay.setLocalizedDateFormatFromTemplate("Md")
        monthDayFormatter = monthDay
    }

    func string(_ key: String) -> String {
        bundle.localizedString(forKey: key, value: nil, table: nil)
    }

    func formatted(_ key: String, _ arguments: CVarArg...) -> String {
        let format = string(key)
        return String(format: format, locale: locale, arguments: arguments)
    }

    func classesLeft(_ count: Int) -> String {
        formatted("widget_classes_left", Int64(count))
    }

    func classesDone(_ count: Int) -> String {
        formatted("widget_classes_done", Int64(count))
    }

    func classesCount(_ count: Int) -> String {
        formatted("widget_classes_count", Int64(count))
    }

    func weekdayAndWeek(date: Date, weekNumber: Int?) -> String {
        let weekday = shortWeekday(date)
        guard let weekNumber else { return weekday }
        return "\(weekday) · \(formatted("widget_week_number", Int64(weekNumber)))"
    }

    func tomorrowFirstLessonSummary(count: Int, lesson: WidgetLesson) -> String {
        formatted(
            "widget_tomorrow_first_class",
            classesCount(count),
            clockTime(lesson.startsAt),
            lesson.title
        )
    }

    func clockTime(_ date: Date) -> String {
        timeFormatter.string(from: date)
    }

    func shortWeekday(_ date: Date) -> String {
        weekdayFormatter.string(from: date)
    }

    func monthDay(_ date: Date) -> String {
        monthDayFormatter.string(from: date)
    }

    /// 写出从 `reference` 到 `target` 的静态相对时长（如“18分钟后”），供小组件添加面板的静态预览使用。
    func relativeTime(to target: Date, from reference: Date) -> String {
        let formatter = RelativeDateTimeFormatter()
        formatter.locale = locale
        formatter.unitsStyle = .full
        formatter.dateTimeStyle = .numeric
        return formatter.localizedString(for: target, relativeTo: reference)
    }

    func periods(_ lesson: WidgetLesson) -> String {
        if lesson.isMultiPeriod {
            return formatted("widget_period_range", lesson.startPeriodLabel, lesson.endPeriodLabel)
        }
        return formatted("widget_period", lesson.startPeriodLabel)
    }

    func locationAndPeriods(_ lesson: WidgetLesson) -> String {
        let periodText = periods(lesson)
        guard let location = lesson.location, !location.isEmpty else {
            return periodText
        }
        return formatted("widget_location_periods", location, periodText)
    }
}

extension View {
    /// iOS 17 起用 `containerBackground` 保留系统默认边距，并在清透、着色和待机模式下交由系统处理背景；
    /// iOS 16 回退到手动留白与纯色背景。
    @ViewBuilder
    func widgetCardBackground(_ color: Color, legacyPadding: CGFloat = 16) -> some View {
        if #available(iOS 17.0, *) {
            containerBackground(for: .widget) {
                color
            }
        } else {
            padding(legacyPadding)
                .background(color)
        }
    }
}

/// 读取当前小组件的右侧留白宽度，供需要贴着卡片外框右边缘裁切的图标向右偏移。
struct TrailingWidgetMarginReader<Content: View>: View {
    @ViewBuilder let content: (CGFloat) -> Content

    var body: some View {
        if #available(iOS 17.0, *) {
            NativeTrailingMarginReader(content: content)
        } else {
            content(16)
        }
    }
}

@available(iOS 17.0, *)
private struct NativeTrailingMarginReader<Content: View>: View {
    @Environment(\.widgetContentMargins) private var margins
    @ViewBuilder let content: (CGFloat) -> Content

    var body: some View {
        content(margins.trailing)
    }
}
