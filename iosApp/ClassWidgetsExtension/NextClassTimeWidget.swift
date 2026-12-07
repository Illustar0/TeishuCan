import SwiftUI
import WidgetKit

/// “下一节课 · 时间”（小号）：放大显示上下课时刻，顶上一行由系统自动走时的相对时间，上课时展示进度条。
struct NextClassTimeWidget: Widget {
    static let kind = "NextClassTimeWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: Self.kind, provider: ClassWidgetTimelineProvider()) { entry in
            NextClassWidgetContent(entry: entry, pick: \.focus) { focus, colors, l10n in
                NextClassTimeBody(
                    focus: focus,
                    previewDate: entry.isPreview ? entry.date : nil,
                    colors: colors,
                    l10n: l10n
                )
            }
        }
        .configurationDisplayName(Text("widget_next_class_time"))
        .description(Text("widget_next_class_time_description"))
        .supportedFamilies([.systemSmall])
    }
}

private struct NextClassTimeBody: View {
    let focus: FocusedLesson
    let previewDate: Date?
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    private var rawLesson: WidgetLesson {
        focus.lesson.lesson
    }

    private var isOngoing: Bool {
        focus.lesson.progress == .ongoing
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            statusHeader

            timeRow
                .padding(.top, 4)

            if isOngoing {
                ProgressView(
                    timerInterval: rawLesson.startsAt...rawLesson.endsAt,
                    countsDown: false
                ) {
                    EmptyView()
                } currentValueLabel: {
                    EmptyView()
                }
                .progressViewStyle(.linear)
                .tint(colors.primary)
                .widgetAccentable()
                .frame(height: 4)
                .padding(.top, 8)
            }

            Spacer(minLength: 4)

            Text(rawLesson.title)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(colors.content)
                .lineLimit(1)

            locationRow
                .padding(.top, 2)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    @ViewBuilder
    private var statusHeader: some View {
        if focus.isTomorrow {
            Text(l10n.string("widget_tomorrow"))
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(colors.primary)
                .widgetAccentable()
                .lineLimit(1)
        } else if isOngoing {
            countdownLine(
                modernPrefixKey: "widget_in_class_countdown_prefix",
                modernSuffixKey: "widget_in_class_countdown_suffix",
                legacyPrefixKey: "widget_in_class_countdown_legacy_prefix",
                legacySuffixKey: "widget_in_class_countdown_legacy_suffix",
                targetDate: rawLesson.endsAt
            )
            .font(.system(size: 12, weight: .medium))
            .foregroundStyle(colors.primary)
            .widgetAccentable()
            .lineLimit(1)
            .minimumScaleFactor(0.8)
        } else {
            countdownLine(
                modernPrefixKey: "widget_next_countdown_prefix",
                modernSuffixKey: nil,
                legacyPrefixKey: "widget_next_countdown_legacy_prefix",
                legacySuffixKey: nil,
                targetDate: rawLesson.startsAt
            )
            .font(.system(size: 12, weight: .medium))
            .foregroundStyle(colors.label)
            .lineLimit(1)
            .minimumScaleFactor(0.8)
        }
    }

    /// 添加面板的静态预览按示例时刻写出固定相对时间；桌面实景下在 iOS 18、macOS 15 起用 `.reference(to:)` 按分钟自然表达，更早系统用 `.relative` 读秒。
    @ViewBuilder
    private func countdownLine(
        modernPrefixKey: String,
        modernSuffixKey: String?,
        legacyPrefixKey: String,
        legacySuffixKey: String?,
        targetDate: Date
    ) -> some View {
        let modernPrefix = l10n.string(modernPrefixKey)
        let modernSuffix = modernSuffixKey.map(l10n.string) ?? ""
        if let previewDate {
            Text(modernPrefix + l10n.relativeTime(to: targetDate, from: previewDate) + modernSuffix)
        } else if #available(iOS 18.0, macOS 15.0, *) {
            Text(modernPrefix)
                + Text(
                    .currentDate,
                    format: .reference(
                        to: targetDate,
                        allowedFields: [.hour, .minute],
                        thresholdField: .hour
                    )
                )
                + Text(modernSuffix)
        } else {
            let legacyPrefix = l10n.string(legacyPrefixKey)
            let legacySuffix = legacySuffixKey.map(l10n.string) ?? ""
            Text(legacyPrefix) + Text(targetDate, style: .relative) + Text(legacySuffix)
        }
    }

    private var timeRow: some View {
        let timeString = l10n.clockTime(isOngoing ? rawLesson.endsAt : rawLesson.startsAt)
        return HStack(alignment: .firstTextBaseline, spacing: 4) {
            Text(timeString)
                .font(.system(size: 36, weight: .semibold, design: .rounded))
                .monospacedDigit()
                .foregroundStyle(colors.content)
                .lineLimit(1)
                .minimumScaleFactor(0.55)

            if isOngoing {
                Text(l10n.string("widget_class_ends"))
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundStyle(colors.content.opacity(0.7))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
        }
    }

    private var locationRow: some View {
        let hasLocation = !(rawLesson.location ?? "").isEmpty
        return HStack(spacing: 5) {
            if hasLocation {
                MapPinIcon()
                    .foregroundStyle(colors.label)
                    .frame(width: 11.5, height: 11.5)
            }
            Text(l10n.locationAndPeriods(rawLesson))
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(colors.label)
                .lineLimit(1)
        }
    }
}
