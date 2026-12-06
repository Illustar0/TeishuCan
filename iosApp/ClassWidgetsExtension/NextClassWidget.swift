import SwiftUI
import WidgetKit

/// “下一节课”卡片（小号）：展示接下来要上的课、上课时间、地点与当天节次条；已经开始的课随之退场，和应用首页卡片一脉相承。
struct NextClassWidget: Widget {
    static let kind = "NextClassWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: Self.kind, provider: ClassWidgetTimelineProvider()) { entry in
            NextClassWidgetContent(entry: entry, pick: \.next) { next, colors, l10n in
                NextClassCardBody(next: next, colors: colors, l10n: l10n)
            }
        }
        .configurationDisplayName(Text("widget_next_class"))
        .description(Text("widget_next_class_description"))
        .supportedFamilies([.systemSmall])
    }
}

private struct NextClassCardBody: View {
    let next: FocusedLesson
    let colors: ResolvedWidgetColors
    let l10n: WidgetLocalization

    /// 右下角大图标最高 56 pt，能留出的高度不足 34 pt 时不画，始终落在时间行下方、节次条上方。
    private let maxIconHeight: CGFloat = 56
    private let minIconHeight: CGFloat = 34
    private let iconVisibleRatio: CGFloat = 0.75
    private let iconTopClearance: CGFloat = 4
    private let iconLocationGap: CGFloat = 6
    private let minLocationZoneHeight: CGFloat = 20

    private var rawLesson: WidgetLesson {
        next.lesson.lesson
    }

    var body: some View {
        let location = rawLesson.location?.isEmpty == false ? rawLesson.location : nil
        TrailingWidgetMarginReader { trailingMargin in
            VStack(alignment: .leading, spacing: 0) {
                VStack(alignment: .leading, spacing: 2) {
                    courseTitle
                        .font(.system(size: 20, weight: .semibold))
                        .lineLimit(2)
                        .minimumScaleFactor(0.85)
                        .truncationMode(.tail)

                    Text(l10n.formatted("widget_next_class_at", l10n.clockTime(rawLesson.startsAt)))
                        .font(.system(size: 13.5, weight: .medium))
                        .foregroundStyle(colors.meta)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                .layoutPriority(1)

                // 中间区域夹在时间行与节次条之间：保留系统默认留白，仅把大图标向右推出边距，贴着卡片外框右边缘裁切。
                GeometryReader { proxy in
                    let iconHeight = min(maxIconHeight, proxy.size.height - iconTopClearance)
                    let hasIcon = iconHeight >= minIconHeight
                    let iconWidth = hasIcon ? iconHeight * iconVisibleRatio : 0
                    let intrudingWidth = max(0, iconWidth - trailingMargin)

                    ZStack(alignment: .bottomLeading) {
                        if hasIcon {
                            CalendarDaysIcon()
                                .foregroundStyle(colors.primary.opacity(0.8))
                                .widgetAccentable()
                                .frame(width: iconWidth, height: iconHeight)
                                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                                .offset(x: trailingMargin)
                                .allowsHitTesting(false)
                        }

                        if let location {
                            Text(location)
                                .font(.system(size: 13, weight: .medium))
                                .foregroundStyle(colors.meta)
                                .lineLimit(1)
                                .minimumScaleFactor(0.85)
                                .padding(.trailing, hasIcon ? intrudingWidth + iconLocationGap : 0)
                                .padding(.bottom, 1)
                        }
                    }
                }
                .frame(minHeight: location == nil ? 0 : minLocationZoneHeight)

                PeriodStripView(day: next.day, target: next.lesson, colors: colors)
                    .padding(.top, 9)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }

    /// 明天的课在课名前标上“明天”，全彩模式下用主色，非全彩模式下降低不透明度以和课程名区分。
    private var courseTitle: Text {
        let name = Text(rawLesson.title).foregroundColor(colors.content)
        guard next.isTomorrow else { return name }
        let prefixColor = colors.isFullColor ? colors.primary : colors.label
        let tomorrowPrefix = Text(l10n.string("widget_tomorrow") + " ")
            .foregroundColor(prefixColor)
        return tomorrowPrefix + name
    }
}
