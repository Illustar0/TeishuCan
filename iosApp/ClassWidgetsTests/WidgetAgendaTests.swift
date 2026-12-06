import Foundation
import Testing

@Suite("iOS 课表小组件时间线与课程状态")
struct WidgetAgendaTests {
    private let standardParts = [
        WidgetPeriodRange(start: 1, end: 4),
        WidgetPeriodRange(start: 5, end: 8),
        WidgetPeriodRange(start: 9, end: 10),
    ]

    private func campusDate(_ year: Int, _ month: Int, _ day: Int, _ hour: Int, _ minute: Int) -> Date {
        var components = DateComponents()
        components.timeZone = CampusClock.timeZone
        components.year = year
        components.month = month
        components.day = day
        components.hour = hour
        components.minute = minute
        return CampusClock.calendar.date(from: components)!
    }

    private func makeLesson(
        title: String,
        location: String? = "北3_412",
        year: Int = 2026,
        month: Int = 12,
        day: Int = 3,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        startPeriod: Int,
        endPeriod: Int
    ) -> WidgetLesson {
        let start = campusDate(year, month, day, startHour, startMinute)
        let end = campusDate(year, month, day, endHour, endMinute)
        return WidgetLesson(
            title: title,
            location: location,
            startsAtEpochSeconds: Int64(start.timeIntervalSince1970),
            endsAtEpochSeconds: Int64(end.timeIntervalSince1970),
            startPeriod: startPeriod,
            endPeriod: endPeriod,
            startPeriodLabel: "\(startPeriod)",
            endPeriodLabel: "\(endPeriod)"
        )
    }

    private func makeSampleSnapshot() -> WidgetSnapshot {
        let thuLessons = [
            makeLesson(title: "线性代数", location: "北3_205", startHour: 8, startMinute: 0, endHour: 9, endMinute: 40, startPeriod: 1, endPeriod: 2),
            makeLesson(title: "数据结构", location: "北1_302", startHour: 10, startMinute: 10, endHour: 11, endMinute: 50, startPeriod: 3, endPeriod: 4),
            makeLesson(title: "大学物理B", location: "北3_412", startHour: 14, startMinute: 0, endHour: 15, endMinute: 40, startPeriod: 5, endPeriod: 6),
            makeLesson(title: "大学英语（三）", location: "南2_108", startHour: 19, startMinute: 0, endHour: 20, endMinute: 40, startPeriod: 9, endPeriod: 10),
        ]
        let friLessons = [
            makeLesson(title: "概率论与数理统计", location: "北3_101", day: 4, startHour: 8, startMinute: 0, endHour: 9, endMinute: 40, startPeriod: 1, endPeriod: 2),
        ]
        return WidgetSnapshot(
            version: WidgetSnapshotStore.supportedVersion,
            isSignedOut: false,
            languageTag: "zh-Hans",
            colors: WidgetPalette(
                surface: DynamicArgb(light: 0xFFFFFFFF, dark: 0xFF242424),
                content: DynamicArgb(light: 0xFF000000, dark: 0xFFF2F2F2),
                primary: DynamicArgb(light: 0xFF3482FF, dark: 0xFF277AF7),
                separator: DynamicArgb(light: 0x66000000, dark: 0x6BFFFFFF)
            ),
            days: [
                WidgetDay(date: "2026-12-03", weekNumber: 13, dayParts: standardParts, lessons: thuLessons),
                WidgetDay(date: "2026-12-04", weekNumber: 13, dayParts: standardParts, lessons: friLessons),
            ]
        )
    }

    @Test("上课时下一节课卡片切到后续课程并将当前课标为已结束，其他小组件保留正在上的课")
    func duringClass_splitsNextFromFocus() throws {
        let snapshot = makeSampleSnapshot()
        let moment = campusDate(2026, 12, 3, 10, 32)

        guard case .known(let agenda) = ClassWidgetTimeline.state(from: snapshot, at: moment) else {
            Issue.record("Expected known agenda")
            return
        }

        let focus = try #require(agenda.focus)
        #expect(focus.isTomorrow == false)
        #expect(focus.lesson.lesson.title == "数据结构")
        #expect(focus.lesson.progress == .ongoing)

        let next = try #require(agenda.next)
        #expect(next.isTomorrow == false)
        #expect(next.lesson.lesson.title == "大学物理B")
        #expect(next.lesson.progress == .upcoming)

        let marks = (1...10).map { next.day.mark(of: $0, target: next.lesson) }
        #expect(marks == [
            .finished, .finished,
            .finished, .finished,
            .focus, .focus,
            .free, .free,
            .later, .later,
        ])
    }

    @Test("当天最后一节课开始后，下一节课卡片立刻切到明天，其余小组件仍留在今天")
    func duringLastClassOfDay_nextAdvancesToTomorrow() throws {
        let snapshot = makeSampleSnapshot()
        let moment = campusDate(2026, 12, 3, 19, 15)

        guard case .known(let agenda) = ClassWidgetTimeline.state(from: snapshot, at: moment) else {
            Issue.record("Expected known agenda")
            return
        }

        let focus = try #require(agenda.focus)
        #expect(focus.isTomorrow == false)
        #expect(focus.lesson.lesson.title == "大学英语（三）")

        let next = try #require(agenda.next)
        #expect(next.isTomorrow == true)
        #expect(next.lesson.lesson.title == "概率论与数理统计")
    }

    @Test("今明两天都没有课时返回空目标")
    func noClassesTodayOrTomorrow_returnsNilFocusAndNext() {
        let emptySnapshot = WidgetSnapshot(
            version: WidgetSnapshotStore.supportedVersion,
            isSignedOut: false,
            languageTag: nil,
            colors: makeSampleSnapshot().colors,
            days: [
                WidgetDay(date: "2026-12-05", weekNumber: 13, dayParts: standardParts, lessons: []),
                WidgetDay(date: "2026-12-06", weekNumber: 13, dayParts: standardParts, lessons: []),
            ]
        )
        let moment = campusDate(2026, 12, 5, 10, 32)

        guard case .known(let agenda) = ClassWidgetTimeline.state(from: emptySnapshot, at: moment) else {
            Issue.record("Expected known agenda")
            return
        }

        #expect(agenda.focus == nil)
        #expect(agenda.next == nil)
    }

    @Test("未登录与未获取状态优先于课表判断，且重复日期不会崩溃")
    func signedOutNotFetchedAndDuplicateDates() throws {
        let moment = campusDate(2026, 12, 3, 10, 32)
        let base = makeSampleSnapshot()
        let signedOut = WidgetSnapshot(
            version: WidgetSnapshotStore.supportedVersion,
            isSignedOut: true,
            languageTag: nil,
            colors: base.colors,
            days: []
        )
        #expect(ClassWidgetTimeline.state(from: signedOut, at: moment) == .signedOut)
        #expect(ClassWidgetTimeline.state(from: nil, at: moment) == .notFetched(date: CampusClock.startOfDay(for: moment)))

        let missingTomorrow = WidgetSnapshot(
            version: base.version,
            isSignedOut: false,
            languageTag: nil,
            colors: base.colors,
            days: [base.days[0]]
        )
        #expect(ClassWidgetTimeline.state(from: missingTomorrow, at: moment) == .notFetched(date: CampusClock.startOfDay(for: moment)))

        let duplicatedToday = WidgetSnapshot(
            version: base.version,
            isSignedOut: false,
            languageTag: nil,
            colors: base.colors,
            days: [
                WidgetDay(date: "2026-12-03", weekNumber: 12, dayParts: standardParts, lessons: []),
                base.days[0],
                base.days[1],
            ]
        )
        guard case .known(let agenda) = ClassWidgetTimeline.state(from: duplicatedToday, at: moment) else {
            Issue.record("Expected known agenda with latest duplicate entry")
            return
        }
        #expect(agenda.weekNumber == 13)
        #expect(try #require(agenda.focus).lesson.lesson.title == "数据结构")
    }

    @Test("时间线覆盖今明两天的全部上下课时刻与跨日零点")
    func transitionSchedule_includesEveryBoundaryAndReloadsAtDayAfterTomorrow() {
        let snapshot = makeSampleSnapshot()
        let now = campusDate(2026, 12, 3, 13, 20)

        let schedule = ClassWidgetTimeline.transitionSchedule(from: snapshot, startingAt: now)

        #expect(schedule.dates == [
            now,
            campusDate(2026, 12, 3, 14, 0),
            campusDate(2026, 12, 3, 15, 40),
            campusDate(2026, 12, 3, 19, 0),
            campusDate(2026, 12, 3, 20, 40),
            campusDate(2026, 12, 4, 0, 0),
            campusDate(2026, 12, 4, 8, 0),
            campusDate(2026, 12, 4, 9, 40),
        ])
        #expect(schedule.nextReload == campusDate(2026, 12, 5, 0, 0))
    }

    @Test("能正确解码共享层写入的快照 JSON，并拒绝不兼容版本号")
    func snapshotStore_decodesJsonContract() throws {
        let json = """
        {
          "version": 1,
          "isSignedOut": false,
          "languageTag": "zh-Hans",
          "colors": {
            "surface": { "light": 4294967295, "dark": 4280558628 },
            "content": { "light": 4278190080, "dark": 4294111986 },
            "primary": { "light": 4281631487, "dark": 4280777463 },
            "separator": { "light": 1711276032, "dark": 1811939327 }
          },
          "days": [
            {
              "date": "2026-12-03",
              "weekNumber": 13,
              "dayParts": [{"start": 1, "end": 4}, {"start": 5, "end": 8}, {"start": 9, "end": 10}],
              "lessons": [
                {
                  "title": "大学物理B",
                  "location": "北3_412",
                  "startsAtEpochSeconds": 1796277600,
                  "endsAtEpochSeconds": 1796283600,
                  "startPeriod": 5,
                  "endPeriod": 6,
                  "startPeriodLabel": "5",
                  "endPeriodLabel": "6"
                }
              ]
            }
          ]
        }
        """

        let decoded = try #require(WidgetSnapshotStore.decode(Data(json.utf8)))
        #expect(decoded.languageTag == "zh-Hans")
        #expect(decoded.colors.primary.light == 0xFF3482FF)
        #expect(decoded.days.first?.lessons.first?.title == "大学物理B")

        let wrongVersion = json.replacingOccurrences(of: "\"version\": 1", with: "\"version\": 99")
        #expect(WidgetSnapshotStore.decode(Data(wrongVersion.utf8)) == nil)
    }

    @Test("今日课程在今天还有课、切到明天、今明都没课之间切换，并区分今天已上完和今天本来没课")
    func todaySchedule_switchesBetweenTodayTomorrowAndAllClear() throws {
        let snapshot = makeSampleSnapshot()

        // 10:32 第一节已下课、第二节正在上：继续显示今天，并附上明天的课。
        guard case .known(let duringClassAgenda) = ClassWidgetTimeline.state(
            from: snapshot,
            at: campusDate(2026, 12, 3, 10, 32)
        ) else {
            Issue.record("Expected known agenda during class")
            return
        }
        guard case .remainingToday(let activeToday, let upcomingTomorrow) = duringClassAgenda.todaySchedule else {
            Issue.record("Expected remainingToday schedule")
            return
        }
        #expect(activeToday.finishedCount == 1)
        #expect(activeToday.unfinished.count == 3)
        #expect(activeToday.hasFinishedAllLessons == false)
        #expect(upcomingTomorrow.unfinished.first?.lesson.title == "概率论与数理统计")

        // 21:10 今天 4 节课全部上完、明天上午有课：切到明天，并标明今天上过课。
        guard case .known(let nightAgenda) = ClassWidgetTimeline.state(
            from: snapshot,
            at: campusDate(2026, 12, 3, 21, 10)
        ) else {
            Issue.record("Expected known agenda at night")
            return
        }
        guard case .switchedToTomorrow(let finishedToday, let targetTomorrow) = nightAgenda.todaySchedule else {
            Issue.record("Expected switchedToTomorrow schedule")
            return
        }
        #expect(finishedToday.hasFinishedAllLessons == true)
        #expect(targetTomorrow.unfinished.count == 1)

        // 周五 10:00 今天唯一一节课已下课，周六也没课：不再有课可列，但仍标明今天上过课。
        let friSatSnapshot = WidgetSnapshot(
            version: snapshot.version,
            isSignedOut: false,
            languageTag: "zh-Hans",
            colors: snapshot.colors,
            days: [
                snapshot.days[1],
                WidgetDay(date: "2026-12-05", weekNumber: 13, dayParts: standardParts, lessons: []),
            ]
        )
        guard case .known(let friDoneAgenda) = ClassWidgetTimeline.state(
            from: friSatSnapshot,
            at: campusDate(2026, 12, 4, 10, 0)
        ) else {
            Issue.record("Expected known agenda on Friday morning")
            return
        }
        guard case .allClear(let friday) = friDoneAgenda.todaySchedule else {
            Issue.record("Expected allClear schedule when Friday is done and Saturday is empty")
            return
        }
        #expect(friday.hasFinishedAllLessons == true)
    }

    @Test("全天课程放不下时，先留住还没上完的课，有空余再补上刚下课的课")
    func lessonsFittingAllDay_keepsUnfinishedLessonsFirst() throws {
        let crowdedLessons = [
            makeLesson(title: "早读", startHour: 7, startMinute: 20, endHour: 7, endMinute: 50, startPeriod: 1, endPeriod: 1),
            makeLesson(title: "高等数学", startHour: 8, startMinute: 0, endHour: 9, endMinute: 40, startPeriod: 1, endPeriod: 2),
            makeLesson(title: "数据结构", startHour: 10, startMinute: 10, endHour: 11, endMinute: 50, startPeriod: 3, endPeriod: 4),
            makeLesson(title: "大学物理B", startHour: 14, startMinute: 0, endHour: 15, endMinute: 40, startPeriod: 5, endPeriod: 6),
            makeLesson(title: "编译原理", startHour: 16, startMinute: 0, endHour: 17, endMinute: 40, startPeriod: 7, endPeriod: 8),
            makeLesson(title: "大学英语（三）", startHour: 19, startMinute: 0, endHour: 20, endMinute: 40, startPeriod: 9, endPeriod: 10),
        ]
        let snapshot = WidgetSnapshot(
            version: WidgetSnapshotStore.supportedVersion,
            isSignedOut: false,
            languageTag: "zh-Hans",
            colors: makeSampleSnapshot().colors,
            days: [
                WidgetDay(date: "2026-12-03", weekNumber: 13, dayParts: standardParts, lessons: crowdedLessons),
                WidgetDay(date: "2026-12-04", weekNumber: 13, dayParts: standardParts, lessons: []),
            ]
        )

        // 10:32 前两节已下课、后四节还没上完：最多放 5 行时，省掉最早的“早读”，留住“高等数学”和后面 4 节课。
        guard case .known(let agenda) = ClassWidgetTimeline.state(
            from: snapshot,
            at: campusDate(2026, 12, 3, 10, 32)
        ) else {
            Issue.record("Expected known agenda")
            return
        }
        let fittedFive = agenda.today.lessonsFittingAllDay(limit: 5).map(\.lesson.title)
        #expect(fittedFive == ["高等数学", "数据结构", "大学物理B", "编译原理", "大学英语（三）"])

        // 最多放 3 行时（少于还没上完的 4 节），从当前正在上的课起按时间取前 3 节。
        let fittedThree = agenda.today.lessonsFittingAllDay(limit: 3).map(\.lesson.title)
        #expect(fittedThree == ["数据结构", "大学物理B", "编译原理"])
    }

    @Test("App Group 解析按默认组、ALTAppGroups、Mach-O 内嵌签名的顺序回退并优先匹配应用组名")
    func appGroupResolution_followsFallbackOrderAndPrefersAppMarker() {
        let direct = AppGroupContainer.resolve(
            openContainer: { $0 == AppGroupContainer.defaultGroupId ? "/default" : nil },
            altAppGroups: {
                Issue.record("ALTAppGroups should not run when default container opens")
                return []
            },
            machOAppGroups: {
                Issue.record("Mach-O fallback should not run when default container opens")
                return []
            }
        )
        #expect(direct?.groupId == AppGroupContainer.defaultGroupId)
        #expect(direct?.container == "/default")

        let teamGroup = "group.com.illustar0.teishucan.TEAM999"
        let fromAlt = AppGroupContainer.resolve(
            openContainer: { $0 == teamGroup ? "/alt" : nil },
            altAppGroups: { ["group.com.other.shared", teamGroup] },
            machOAppGroups: {
                Issue.record("Mach-O fallback should not run when ALTAppGroups succeeds")
                return []
            }
        )
        #expect(fromAlt?.groupId == teamGroup)
        #expect(fromAlt?.container == "/alt")

        var tried: [String] = []
        let certGroup = "group.com.certvendor.shared"
        let fromMachO = AppGroupContainer.resolve(
            openContainer: { id -> String? in
                tried.append(id)
                return id == certGroup ? "/cert" : nil
            },
            altAppGroups: { ["  ", "group.dead.one"] },
            machOAppGroups: { ["group.dead.one", AppGroupContainer.defaultGroupId, certGroup] }
        )
        #expect(fromMachO?.groupId == certGroup)
        #expect(tried == [AppGroupContainer.defaultGroupId, "group.dead.one", certGroup])
    }

    @Test("Mach-O 签名解析能提取单架构与胖二进制的 App Group，并忽略未被引用的魔数字节")
    func machOAppGroupExtraction_parsesThinAndFatBinariesSafely() {
        let thin = Self.makeThinMachO64(
            cpuType: 0x0100_000C,
            groups: ["group.com.illustar0.teishucan.XYZ", "group.extra"]
        )
        #expect(
            AppGroupContainer.extractMachOAppGroups(readSlice: Self.sliceReader(for: thin))
                == ["group.com.illustar0.teishucan.XYZ", "group.extra"]
        )

        let x86Slice = Self.makeThinMachO64(cpuType: 0x0100_0007, groups: ["group.wrong.x86"])
        let arm64Slice = Self.makeThinMachO64(cpuType: 0x0100_000C, groups: ["group.arm64.right"])
        let fat = Self.makeFatBinary(slices: [(0x0100_0007, x86Slice), (0x0100_000C, arm64Slice)])
        #expect(
            AppGroupContainer.extractMachOAppGroups(readSlice: Self.sliceReader(for: fat))
                == ["group.arm64.right"]
        )

        let decoy = Self.makeUnsignedMachO64(trailing: Self.makeEntitlementsBlob(groups: ["group.decoy"]))
        #expect(AppGroupContainer.extractMachOAppGroups(readSlice: Self.sliceReader(for: decoy)).isEmpty)
        #expect(AppGroupContainer.extractMachOAppGroups(readSlice: Self.sliceReader(for: Data([1, 2, 3]))).isEmpty)
    }

    private static func sliceReader(for data: Data) -> (_ offset: UInt64, _ size: Int) -> Data? {
        { offset, size in
            guard size >= 0,
                  let start = Int(exactly: offset),
                  let end = start.addingReportingOverflow(size).partialValue as Int?,
                  end >= start,
                  end <= data.count
            else {
                return nil
            }
            return data.subdata(in: start..<end)
        }
    }

    private static func makeEntitlementsBlob(groups: [String]) -> Data {
        let items = groups.map { "<string>\($0)</string>" }.joined()
        let xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        <plist version="1.0"><dict><key>com.apple.security.application-groups</key><array>\(items)</array></dict></plist>
        """
        let payload = Data(xml.utf8)
        var out = Data()
        out.appendUInt32BE(0xFADE_7171)
        out.appendUInt32BE(UInt32(8 + payload.count))
        out.append(payload)
        return out
    }

    private static func makeThinMachO64(cpuType: UInt32, groups: [String]) -> Data {
        let dummyCmdSize: UInt32 = 24
        let sigCmdSize: UInt32 = 16
        let cmdsSize = dummyCmdSize + sigCmdSize
        let sigOffset = 32 + cmdsSize + 16

        let entBlob = makeEntitlementsBlob(groups: groups)
        let superSize = UInt32(12 + 16 + 8 + entBlob.count)
        var superBlob = Data()
        superBlob.appendUInt32BE(0xFADE_0CC0)
        superBlob.appendUInt32BE(superSize)
        superBlob.appendUInt32BE(2)
        superBlob.appendUInt32BE(0)
        superBlob.appendUInt32BE(28)
        superBlob.appendUInt32BE(5)
        superBlob.appendUInt32BE(36)
        superBlob.appendUInt32BE(0xFADE_0C02)
        superBlob.appendUInt32BE(8)
        superBlob.append(entBlob)

        var binary = Data()
        binary.appendUInt32LE(0xFEED_FACF)
        binary.appendUInt32LE(cpuType)
        binary.appendUInt32LE(0)
        binary.appendUInt32LE(2)
        binary.appendUInt32LE(2)
        binary.appendUInt32LE(cmdsSize)
        binary.appendUInt32LE(0)
        binary.appendUInt32LE(0)
        binary.appendUInt32LE(0x1B)
        binary.appendUInt32LE(dummyCmdSize)
        binary.append(Data(count: Int(dummyCmdSize) - 8))
        binary.appendUInt32LE(0x1D)
        binary.appendUInt32LE(sigCmdSize)
        binary.appendUInt32LE(sigOffset)
        binary.appendUInt32LE(UInt32(superBlob.count))
        binary.append(Data(count: 16))
        binary.append(superBlob)
        return binary
    }

    private static func makeUnsignedMachO64(trailing: Data) -> Data {
        var binary = Data()
        binary.appendUInt32LE(0xFEED_FACF)
        binary.appendUInt32LE(0x0100_000C)
        binary.appendUInt32LE(0)
        binary.appendUInt32LE(2)
        binary.appendUInt32LE(1)
        binary.appendUInt32LE(24)
        binary.appendUInt32LE(0)
        binary.appendUInt32LE(0)
        binary.appendUInt32LE(0x1B)
        binary.appendUInt32LE(24)
        binary.append(Data(count: 16))
        binary.append(trailing)
        return binary
    }

    private static func makeFatBinary(slices: [(UInt32, Data)]) -> Data {
        let headerSize = 8 + slices.count * 20
        var nextOffset = ((headerSize + 63) / 64) * 64
        var offsets: [Int] = []
        for (_, bytes) in slices {
            offsets.append(nextOffset)
            nextOffset = ((nextOffset + bytes.count + 63) / 64) * 64
        }
        var fat = Data()
        fat.appendUInt32BE(0xCAFE_BABE)
        fat.appendUInt32BE(UInt32(slices.count))
        for (index, (cpuType, bytes)) in slices.enumerated() {
            fat.appendUInt32BE(cpuType)
            fat.appendUInt32BE(0)
            fat.appendUInt32BE(UInt32(offsets[index]))
            fat.appendUInt32BE(UInt32(bytes.count))
            fat.appendUInt32BE(6)
        }
        for (index, (_, bytes)) in slices.enumerated() {
            if offsets[index] > fat.count {
                fat.append(Data(count: offsets[index] - fat.count))
            }
            fat.append(bytes)
        }
        return fat
    }
}

private extension Data {
    mutating func appendUInt32LE(_ value: UInt32) {
        var le = value.littleEndian
        Swift.withUnsafeBytes(of: &le) { append(contentsOf: $0) }
    }

    mutating func appendUInt32BE(_ value: UInt32) {
        var be = value.bigEndian
        Swift.withUnsafeBytes(of: &be) { append(contentsOf: $0) }
    }
}
