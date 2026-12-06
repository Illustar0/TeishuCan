import SwiftUI
import WidgetKit

/// “今日课程”（中号）：左栏展示星期、日期、周次与剩余节数，右栏按时间列出今天还没上完的课；
/// 今天的课全部结束后自动切换到明天的课表。
struct TodayClassesWidget: Widget {
    static let kind = "TodayClassesWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: Self.kind, provider: ClassWidgetTimelineProvider()) { entry in
            TodayClassesWidgetView(entry: entry)
        }
        .configurationDisplayName(Text("widget_today_classes"))
        .description(Text("widget_today_classes_description"))
        .supportedFamilies([.systemMedium])
    }
}

private struct TodayClassesWidgetView: View {
    let entry: ClassWidgetEntry

    var body: some View {
        HomeWidgetFrame(entry: entry) { colors, l10n in
            switch entry.state {
            case .signedOut:
                SignedOutWidgetView(colors: colors, l10n: l10n)
            case .notFetched(let date):
                TodayCardLayout(date: date, weekNumber: nil, colors: colors, l10n: l10n, summary: { EmptyView() }) {
                    CenteredNoticeView(
                        message: l10n.string("widget_not_fetched"),
                        detail: nil,
                        colors: colors
                    )
                }
            case .known(let agenda):
                TodayKnownContent(schedule: agenda.todaySchedule, colors: colors, l10n: l10n)
            }
        }
    }
}

private struct TodayKnownContent: View {
    let schedule: TodaySchedule
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        switch schedule {
        case .remainingToday(let today, _):
            let caption = today.finishedCount > 0 ? l10n.classesDone(today.finishedCount) : nil
            TodayCardLayout(
                date: today.date,
                weekNumber: today.weekNumber,
                colors: colors,
                l10n: l10n,
                summary: {
                    Text(l10n.classesLeft(today.unfinished.count))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.primary)
                        .widgetAccentable()
                        .lineLimit(2)
                },
                list: {
                    TodayLessonList(day: today, caption: caption, colors: colors, l10n: l10n)
                }
            )
        case .switchedToTomorrow(let today, let tomorrow):
            let todaySummaryKey = today.hasFinishedAllLessons ? "widget_today_done" : "widget_no_classes_today"
            let caption = l10n.formatted("widget_tomorrow_weekday", l10n.shortWeekday(tomorrow.date))
            TodayCardLayout(
                date: today.date,
                weekNumber: today.weekNumber,
                colors: colors,
                l10n: l10n,
                summary: {
                    Text(l10n.string(todaySummaryKey))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(2)
                },
                list: {
                    TodayLessonList(day: tomorrow, caption: caption, colors: colors, l10n: l10n)
                }
            )
        case .allClear(let today):
            let summaryKey = today.hasFinishedAllLessons ? "widget_today_done" : "widget_no_classes"
            let notice = emptyDayNotice(for: today, l10n: l10n)
            TodayCardLayout(
                date: today.date,
                weekNumber: today.weekNumber,
                colors: colors,
                l10n: l10n,
                summary: {
                    Text(l10n.string(summaryKey))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(2)
                },
                list: {
                    CenteredNoticeView(
                        message: notice.message,
                        detail: notice.detail,
                        colors: colors
                    )
                }
            )
        }
    }
}

private func emptyDayNotice(for today: EvaluatedDay, l10n: WidgetLocalization) -> (message: String, detail: String) {
    let messageKey = today.hasFinishedAllLessons ? "widget_no_classes_tomorrow" : "widget_no_classes_two_days"
    return (l10n.string(messageKey), l10n.string("widget_enjoy_life"))
}

private struct TodayCardLayout<Summary: View, ListContent: View>: View {
    let date: Date
    let weekNumber: Int?
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization
    @ViewBuilder let summary: () -> Summary
    @ViewBuilder let list: () -> ListContent

    private let dateColumnWidth: CGFloat = 72

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Text(l10n.shortWeekday(date))
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(colors.label)
                    .lineLimit(1)

                Text(l10n.monthDay(date))
                    .font(.system(size: 25, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(colors.content)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                    .padding(.top, 2)

                if let weekNumber {
                    Text(l10n.formatted("widget_week_number", Int64(weekNumber)))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(1)
                        .padding(.top, 2)
                }

                Spacer(minLength: 4)
                summary()
            }
            .frame(width: dateColumnWidth, alignment: .leading)
            .frame(maxHeight: .infinity, alignment: .topLeading)

            Rectangle()
                .fill(colors.divider)
                .frame(width: 0.5)
                .frame(maxHeight: .infinity)

            list()
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

/// 按小组件实际可用高度自动挑选能完整放下的最多行数，避免末行被裁成半截。
private struct TodayLessonList: View {
    let day: EvaluatedDay
    let caption: String?
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    private let rowSpacing: CGFloat = 7

    var body: some View {
        let total = day.unfinished.count
        ViewThatFits(in: .vertical) {
            if total >= 4 {
                listContent(limit: 4)
            }
            if total >= 3 {
                listContent(limit: 3)
            }
            if total >= 2 {
                listContent(limit: 2)
            }
            listContent(limit: 1)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func listContent(limit: Int) -> some View {
        let visibleLessons = Array(day.unfinished.prefix(limit))
        return VStack(alignment: .leading, spacing: 0) {
            if let caption {
                Text(caption)
                    .font(.system(size: 10.5, weight: .medium))
                    .foregroundStyle(colors.caption)
                    .lineLimit(1)
                    .padding(.bottom, 5)
            }

            VStack(alignment: .leading, spacing: rowSpacing) {
                ForEach(Array(visibleLessons.enumerated()), id: \.offset) { index, item in
                    TodayLessonRow(
                        item: item,
                        isFocus: index == 0,
                        colors: colors,
                        l10n: l10n
                    )
                }
            }
        }
    }
}

private struct TodayLessonRow: View {
    let item: EvaluatedLesson
    let isFocus: Bool
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    var body: some View {
        HStack(spacing: 8) {
            RoundedRectangle(cornerRadius: 1.5, style: .continuous)
                .fill(colors.periodColor(for: isFocus ? .focus : .later))
                .widgetAccentable()
                .frame(width: 3, height: 32)

            VStack(alignment: .leading, spacing: 1) {
                Text(l10n.clockTime(item.lesson.startsAt))
                    .font(.system(size: 12.5, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(colors.content)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Text(l10n.clockTime(item.lesson.endsAt))
                    .font(.system(size: 10.5, weight: .medium))
                    .monospacedDigit()
                    .foregroundStyle(colors.content.opacity(0.5))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            .frame(width: l10n.is24Hour ? 40 : 58, alignment: .leading)

            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 5) {
                    Text(item.lesson.title)
                        .font(.system(size: 13.5, weight: .semibold))
                        .foregroundStyle(colors.content)
                        .lineLimit(1)

                    if isFocus && item.progress == .ongoing {
                        Text(l10n.string("widget_in_class"))
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(colors.primary)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1)
                            .background(
                                RoundedRectangle(cornerRadius: 5, style: .continuous)
                                    .fill(colors.primary.opacity(0.14))
                            )
                            .widgetAccentable()
                            .fixedSize()
                    }
                }

                if let location = item.lesson.location, !location.isEmpty {
                    Text(location)
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundStyle(colors.label)
                        .lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

private struct CenteredNoticeView: View {
    let message: String
    let detail: String?
    let colors: ResolvedWidgetColors

    var body: some View {
        VStack(spacing: 4) {
            Text(message)
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(colors.meta)
                .lineLimit(1)
                .minimumScaleFactor(0.85)
            if let detail {
                Text(detail)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(colors.label)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
    }
}
