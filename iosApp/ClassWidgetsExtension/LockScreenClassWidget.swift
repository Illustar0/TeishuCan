import SwiftUI
import WidgetKit

/// 锁屏课程小组件：同时支持矩形、行内与圆形三种规格，均从同一份课表快照渲染。
/// 锁屏上没有单独的“时间为主”小组件，因此上课时继续展示当前课的下课时间与进度环。
struct LockScreenClassWidget: Widget {
    static let kind = "LockScreenClassWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: Self.kind, provider: ClassWidgetTimelineProvider()) { entry in
            LockScreenClassWidgetView(entry: entry)
        }
        .configurationDisplayName(Text("widget_lock_display_name"))
        .description(Text("widget_lock_description"))
        .supportedFamilies([.accessoryRectangular, .accessoryInline, .accessoryCircular])
    }
}

private struct LockScreenClassWidgetView: View {
    let entry: ClassWidgetEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let l10n = WidgetLocalization(languageTag: entry.languageTag)
        Group {
            switch family {
            case .accessoryRectangular:
                LockRectangularView(state: entry.state, l10n: l10n)
            case .accessoryInline:
                LockInlineView(state: entry.state, l10n: l10n)
            case .accessoryCircular:
                LockCircularView(state: entry.state, l10n: l10n)
            default:
                LockRectangularView(state: entry.state, l10n: l10n)
            }
        }
        .environment(\.locale, l10n.locale)
        .widgetCardBackground(.clear, legacyPadding: 0)
        .widgetURL(WidgetLinks.timetable)
    }
}

private struct LockRectangularView: View {
    let state: ClassWidgetState
    let l10n: WidgetLocalization

    var body: some View {
        switch state {
        case .signedOut:
            notice(
                header: l10n.string("widget_next_class"),
                title: l10n.string("widget_lock_inline_signed_out"),
                detail: l10n.string("widget_signed_out_summary")
            )
        case .notFetched:
            notice(
                header: l10n.string("widget_next_class"),
                title: l10n.string("widget_not_fetched"),
                detail: nil
            )
        case .known(let agenda):
            if let focus = agenda.focus {
                let item = focus.lesson
                let header = headerText(for: item, isTomorrow: focus.isTomorrow)
                VStack(alignment: .leading, spacing: 1) {
                    HStack(spacing: 4) {
                        Image(systemName: "book.closed.fill")
                            .font(.system(size: 11, weight: .semibold))
                        Text(header)
                            .font(.system(size: 12, weight: .semibold))
                            .lineLimit(1)
                    }
                    .foregroundStyle(.secondary)

                    Text(item.lesson.title)
                        .font(.system(size: 15, weight: .bold))
                        .lineLimit(1)
                        .widgetAccentable()

                    Text(l10n.locationAndPeriods(item.lesson))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                notice(
                    header: l10n.string("widget_next_class"),
                    title: l10n.string("widget_no_classes_two_days"),
                    detail: l10n.string("widget_enjoy_life")
                )
            }
        }
    }

    private func headerText(for item: EvaluatedLesson, isTomorrow: Bool) -> String {
        if isTomorrow {
            return l10n.formatted("widget_lock_tomorrow_at", l10n.clockTime(item.lesson.startsAt))
        }
        if item.progress == .ongoing {
            return l10n.formatted("widget_in_class_until", l10n.clockTime(item.lesson.endsAt))
        }
        return l10n.formatted("widget_lock_next_at", l10n.clockTime(item.lesson.startsAt))
    }

    private func notice(header: String, title: String, detail: String?) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            HStack(spacing: 4) {
                Image(systemName: "book.closed.fill")
                    .font(.system(size: 11, weight: .semibold))
                Text(header)
                    .font(.system(size: 12, weight: .semibold))
                    .lineLimit(1)
            }
            .foregroundStyle(.secondary)

            Text(title)
                .font(.system(size: 15, weight: .bold))
                .lineLimit(1)

            if let detail {
                Text(detail)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct LockInlineView: View {
    let state: ClassWidgetState
    let l10n: WidgetLocalization

    var body: some View {
        Label {
            Text(inlineText)
        } icon: {
            Image(systemName: "book.closed.fill")
        }
    }

    private var inlineText: String {
        switch state {
        case .signedOut:
            return l10n.string("widget_lock_inline_signed_out")
        case .notFetched:
            return l10n.string("widget_lock_inline_not_fetched")
        case .known(let agenda):
            guard let focus = agenda.focus else {
                return l10n.string("widget_no_classes_two_days")
            }
            let item = focus.lesson
            if focus.isTomorrow {
                return l10n.formatted(
                    "widget_lock_inline_tomorrow",
                    l10n.clockTime(item.lesson.startsAt),
                    item.lesson.title
                )
            }
            if item.progress == .ongoing {
                return l10n.formatted(
                    "widget_lock_inline_in_class",
                    l10n.clockTime(item.lesson.endsAt),
                    item.lesson.title
                )
            }
            return l10n.formatted(
                "widget_lock_inline_next",
                l10n.clockTime(item.lesson.startsAt),
                item.lesson.title
            )
        }
    }
}

private struct LockCircularView: View {
    let state: ClassWidgetState
    let l10n: WidgetLocalization

    var body: some View {
        switch state {
        case .signedOut:
            circleBadge(
                icon: "person.crop.circle.badge.exclamationmark",
                main: l10n.string("widget_lock_inline_signed_out"),
                sub: nil
            )
        case .notFetched:
            circleBadge(
                icon: "book.closed.fill",
                main: l10n.string("widget_not_fetched"),
                sub: nil
            )
        case .known(let agenda):
            if let focus = agenda.focus {
                let item = focus.lesson
                if item.progress == .ongoing {
                    ProgressView(
                        timerInterval: item.lesson.startsAt...item.lesson.endsAt,
                        countsDown: false
                    ) {
                        EmptyView()
                    } currentValueLabel: {
                        VStack(spacing: 0) {
                            Text(l10n.string("widget_class_ends"))
                                .font(.system(size: 9, weight: .semibold))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                            Text(l10n.clockTime(item.lesson.endsAt))
                                .font(.system(size: 13.5, weight: .bold, design: .rounded))
                                .monospacedDigit()
                                .lineLimit(1)
                                .minimumScaleFactor(0.7)
                        }
                    }
                    .progressViewStyle(.circular)
                    .widgetAccentable()
                } else {
                    let subText = focus.isTomorrow
                        ? l10n.string("widget_tomorrow")
                        : l10n.formatted("widget_period", item.lesson.startPeriodLabel)
                    circleBadge(
                        icon: "book.closed.fill",
                        main: l10n.clockTime(item.lesson.startsAt),
                        sub: subText
                    )
                }
            } else {
                circleBadge(
                    icon: "book.closed.fill",
                    main: l10n.string("widget_lock_circle_empty_title"),
                    sub: l10n.string("widget_lock_circle_empty_detail")
                )
            }
        }
    }

    private func circleBadge(icon: String, main: String, sub: String?) -> some View {
        ZStack {
            AccessoryWidgetBackground()
            VStack(spacing: 1) {
                Image(systemName: icon)
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundStyle(.secondary)
                Text(main)
                    .font(.system(size: 15, weight: .bold, design: .rounded))
                    .monospacedDigit()
                    .lineLimit(1)
                    .minimumScaleFactor(0.65)
                if let sub {
                    Text(sub)
                        .font(.system(size: 9.5, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
            }
            .padding(.horizontal, 4)
        }
    }
}
