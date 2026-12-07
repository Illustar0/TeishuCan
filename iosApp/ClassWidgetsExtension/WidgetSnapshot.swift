import Darwin
import Foundation

/// 宿主应用写给小组件的课表与配色快照。
struct WidgetSnapshot: Codable, Equatable, Sendable {
    let version: Int
    let isSignedOut: Bool
    let languageTag: String?
    let colors: WidgetPalette
    let days: [WidgetDay]
}

struct WidgetPalette: Codable, Equatable, Sendable {
    let surface: DynamicArgb
    let content: DynamicArgb
    let primary: DynamicArgb
    let separator: DynamicArgb
}

struct DynamicArgb: Codable, Equatable, Sendable {
    let light: UInt32
    let dark: UInt32
}

struct WidgetDay: Codable, Equatable, Sendable {
    let date: String
    let weekNumber: Int?
    let dayParts: [WidgetPeriodRange]
    let lessons: [WidgetLesson]
}

struct WidgetPeriodRange: Codable, Equatable, Sendable {
    let start: Int
    let end: Int

    var count: Int {
        max(0, end - start + 1)
    }
}

struct WidgetLesson: Codable, Equatable, Sendable {
    let title: String
    let location: String?
    let startsAtEpochSeconds: Int64
    let endsAtEpochSeconds: Int64
    let startPeriod: Int
    let endPeriod: Int
    let startPeriodLabel: String
    let endPeriodLabel: String

    var startsAt: Date {
        Date(timeIntervalSince1970: TimeInterval(startsAtEpochSeconds))
    }

    var endsAt: Date {
        Date(timeIntervalSince1970: TimeInterval(endsAtEpochSeconds))
    }

    var isMultiPeriod: Bool {
        endPeriod > startPeriod
    }

    func contains(period: Int) -> Bool {
        period >= startPeriod && period <= endPeriod
    }
}

/// 读取宿主应用最新写入的快照；目录不可用、文件不存在或版本不兼容时返回 nil。
enum WidgetSnapshotStore {
    static let fileName = "class-widgets-snapshot.json"
    static let supportedVersion = 1

    static func load() -> WidgetSnapshot? {
        guard let directoryURL = snapshotDirectoryURL,
              let data = try? Data(contentsOf: directoryURL.appendingPathComponent(fileName))
        else {
            return nil
        }
        return decode(data)
    }

    #if os(macOS)
    /// 桌面版把快照写在 `~/Library/Application Support/TeishuCan/Widgets/`，扩展凭 entitlements 里的只读例外访问。
    /// 沙盒里的 `NSHomeDirectory()` 指向扩展自己的容器，所以从用户记录里取真正的家目录。
    private static var snapshotDirectoryURL: URL? {
        guard let home = getpwuid(getuid())?.pointee.pw_dir else { return nil }
        return URL(fileURLWithPath: String(cString: home), isDirectory: true)
            .appendingPathComponent("Library/Application Support/TeishuCan/Widgets", isDirectory: true)
    }
    #else
    private static var snapshotDirectoryURL: URL? { AppGroupContainer.sharedURL }
    #endif

    static func decode(_ data: Data) -> WidgetSnapshot? {
        guard let snapshot = try? JSONDecoder().decode(WidgetSnapshot.self, from: data),
              snapshot.version == supportedVersion
        else {
            return nil
        }
        return snapshot
    }
}

/// 解析当前小组件进程可访问的 App Group 共享容器，兼容官方签名、巨魔、AltStore / SideStore 与证书重签。
enum AppGroupContainer {
    static let defaultGroupId = "group.com.illustar0.teishucan"

    private static let altStoreAppGroupsKey = "ALTAppGroups"
    private static let entitlementsAppGroupsKey = "com.apple.security.application-groups"
    private static let preferredGroupMarker = "com.illustar0.teishucan"

    private static let machHeader64Magic: UInt32 = 0xFEED_FACF
    private static let machHeader64Size = 32
    private static let machHeaderCmdCountOffset = 16
    private static let machHeaderCmdSizeOffset = 20

    private static let fatHeaderMagic: UInt32 = 0xCAFE_BABE
    private static let fatHeaderMagic64: UInt32 = 0xCAFE_BABF
    private static let fatHeaderSize = 8
    private static let fatArchEntrySize = 20
    private static let fatArch64EntrySize = 32
    private static let fatArchOffsetField = 8
    private static let maxFatArchCount: UInt32 = 16
    private static let cpuTypeArm64: UInt32 = 0x0100_000C

    private static let loadCommandHeaderSize = 8
    private static let loadCommandCodeSignature: UInt32 = 0x1D
    private static let codeSignatureCmdMinSize: UInt32 = 16
    private static let codeSignatureDataOffField = 8
    private static let codeSignatureDataSizeField = 12
    private static let maxLoadCommandsBytes: UInt32 = 262_144

    private static let superBlobMagic: UInt32 = 0xFADE_0CC0
    private static let superBlobHeaderSize = 12
    private static let blobIndexEntrySize = 8
    private static let maxSuperBlobEntries: UInt32 = 64
    private static let entitlementsSlotType: UInt32 = 5
    private static let entitlementsBlobMagic: UInt32 = 0xFADE_7171
    private static let genericBlobHeaderSize = 8
    private static let maxEntitlementsBytes: UInt64 = 262_144

    static let sharedURL: URL? = resolve(
        openContainer: { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) },
        altAppGroups: { Bundle.main.object(forInfoDictionaryKey: altStoreAppGroupsKey) as? [String] ?? [] },
        machOAppGroups: {
            guard let path = Bundle.main.executablePath else { return [] }
            return readExecutableAppGroups(atPath: path)
        }
    )?.container

    static func resolve<T>(
        openContainer: (String) -> T?,
        altAppGroups: () -> [String],
        machOAppGroups: () -> [String]
    ) -> (groupId: String, container: T)? {
        if let container = openContainer(defaultGroupId) {
            return (defaultGroupId, container)
        }
        var tried: Set<String> = [defaultGroupId]
        func firstMatch(in rawIds: [String]) -> (groupId: String, container: T)? {
            for groupId in prioritize(rawIds) where tried.insert(groupId).inserted {
                if let container = openContainer(groupId) {
                    return (groupId, container)
                }
            }
            return nil
        }
        return firstMatch(in: altAppGroups()) ?? firstMatch(in: machOAppGroups())
    }

    static func prioritize(_ rawIds: [String]) -> [String] {
        var seen = Set<String>()
        var preferred: [String] = []
        var others: [String] = []
        for raw in rawIds {
            let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, seen.insert(trimmed).inserted else { continue }
            if trimmed.contains(preferredGroupMarker) {
                preferred.append(trimmed)
            } else {
                others.append(trimmed)
            }
        }
        return preferred + others
    }

    static func extractMachOAppGroups(readSlice: (_ offset: UInt64, _ size: Int) -> Data?) -> [String] {
        guard let sliceOffset = resolveMachOSliceOffset(readSlice: readSlice),
              let signatureRange = findCodeSignatureRange(sliceOffset: sliceOffset, readSlice: readSlice),
              let plistData = extractEntitlementsPayload(signature: signatureRange, readSlice: readSlice)
        else {
            return []
        }
        return decodeEntitlementAppGroups(plistData)
    }

    static func decodeEntitlementAppGroups(_ plistData: Data) -> [String] {
        guard !plistData.isEmpty,
              let plist = try? PropertyListSerialization.propertyList(from: plistData, options: [], format: nil),
              let dict = plist as? [String: Any],
              let groups = dict[entitlementsAppGroupsKey] as? [Any]
        else {
            return []
        }
        return groups.compactMap { $0 as? String }
    }

    private static func readExecutableAppGroups(atPath path: String) -> [String] {
        let fd = Darwin.open(path, O_RDONLY)
        guard fd >= 0 else { return [] }
        defer { Darwin.close(fd) }
        return extractMachOAppGroups { offset, size in
            guard size >= 0, let fileOffset = off_t(exactly: offset) else { return nil }
            if size == 0 { return Data() }
            var buffer = Data(count: size)
            let bytesRead = buffer.withUnsafeMutableBytes { rawBuffer -> ssize_t in
                guard let baseAddress = rawBuffer.baseAddress else { return -1 }
                return Darwin.pread(fd, baseAddress, size, fileOffset)
            }
            return bytesRead == size ? buffer : nil
        }
    }

    private static func resolveMachOSliceOffset(
        readSlice: (_ offset: UInt64, _ size: Int) -> Data?
    ) -> UInt64? {
        guard let prefix = readSlice(0, fatHeaderSize) else { return nil }
        if prefix.uInt32LE(at: 0) == machHeader64Magic {
            return 0
        }
        let fatMagic = prefix.uInt32BE(at: 0)
        guard fatMagic == fatHeaderMagic || fatMagic == fatHeaderMagic64 else { return nil }

        let archCount = prefix.uInt32BE(at: 4)
        guard (1...maxFatArchCount).contains(archCount) else { return nil }

        let is64 = fatMagic == fatHeaderMagic64
        let entrySize = is64 ? fatArch64EntrySize : fatArchEntrySize
        guard let table = readSlice(UInt64(fatHeaderSize), Int(archCount) * entrySize) else { return nil }

        var fallbackOffset: UInt64?
        for index in 0..<Int(archCount) {
            let base = index * entrySize
            let cpuType = table.uInt32BE(at: base)
            let sliceOffset = is64
                ? table.uInt64BE(at: base + fatArchOffsetField)
                : UInt64(table.uInt32BE(at: base + fatArchOffsetField))
            if cpuType == cpuTypeArm64 {
                return sliceOffset
            }
            if fallbackOffset == nil {
                fallbackOffset = sliceOffset
            }
        }
        return fallbackOffset
    }

    private static func findCodeSignatureRange(
        sliceOffset: UInt64,
        readSlice: (_ offset: UInt64, _ size: Int) -> Data?
    ) -> (offset: UInt64, size: UInt32)? {
        guard let header = readSlice(sliceOffset, machHeader64Size),
              header.uInt32LE(at: 0) == machHeader64Magic
        else {
            return nil
        }
        let cmdCount = header.uInt32LE(at: machHeaderCmdCountOffset)
        let cmdsByteSize = header.uInt32LE(at: machHeaderCmdSizeOffset)
        guard cmdCount > 0,
              cmdsByteSize >= UInt32(loadCommandHeaderSize),
              cmdsByteSize <= maxLoadCommandsBytes,
              let cmds = readSlice(sliceOffset + UInt64(machHeader64Size), Int(cmdsByteSize))
        else {
            return nil
        }

        var cursor = 0
        for _ in 0..<cmdCount {
            guard cursor <= cmds.count - loadCommandHeaderSize else { return nil }
            let cmd = cmds.uInt32LE(at: cursor)
            let cmdSize = cmds.uInt32LE(at: cursor + 4)
            guard cmdSize >= UInt32(loadCommandHeaderSize),
                  cmdSize <= UInt32(cmds.count - cursor)
            else {
                return nil
            }
            if cmd == loadCommandCodeSignature {
                guard cmdSize >= codeSignatureCmdMinSize else { return nil }
                let dataOff = cmds.uInt32LE(at: cursor + codeSignatureDataOffField)
                let dataSize = cmds.uInt32LE(at: cursor + codeSignatureDataSizeField)
                return (sliceOffset + UInt64(dataOff), dataSize)
            }
            cursor += Int(cmdSize)
        }
        return nil
    }

    private static func extractEntitlementsPayload(
        signature: (offset: UInt64, size: UInt32),
        readSlice: (_ offset: UInt64, _ size: Int) -> Data?
    ) -> Data? {
        guard signature.size >= UInt32(superBlobHeaderSize),
              let superHeader = readSlice(signature.offset, superBlobHeaderSize),
              superHeader.uInt32BE(at: 0) == superBlobMagic
        else {
            return nil
        }
        let totalLength = UInt64(superHeader.uInt32BE(at: 4))
        let blobCount = superHeader.uInt32BE(at: 8)
        guard totalLength >= UInt64(superBlobHeaderSize),
              totalLength <= UInt64(signature.size),
              (1...maxSuperBlobEntries).contains(blobCount)
        else {
            return nil
        }

        let indexTableSize = Int(blobCount) * blobIndexEntrySize
        let minBlobOffset = UInt64(superBlobHeaderSize + indexTableSize)
        guard minBlobOffset <= totalLength,
              let indexTable = readSlice(signature.offset + UInt64(superBlobHeaderSize), indexTableSize)
        else {
            return nil
        }

        for index in 0..<Int(blobCount) {
            let pos = index * blobIndexEntrySize
            guard indexTable.uInt32BE(at: pos) == entitlementsSlotType else { continue }
            let relOffset = UInt64(indexTable.uInt32BE(at: pos + 4))
            guard relOffset >= minBlobOffset,
                  relOffset + UInt64(genericBlobHeaderSize) <= totalLength
            else {
                return nil
            }
            let blobHeaderOffset = signature.offset + relOffset
            guard let blobHeader = readSlice(blobHeaderOffset, genericBlobHeaderSize),
                  blobHeader.uInt32BE(at: 0) == entitlementsBlobMagic
            else {
                return nil
            }
            let blobLength = UInt64(blobHeader.uInt32BE(at: 4))
            guard blobLength > UInt64(genericBlobHeaderSize),
                  blobLength <= maxEntitlementsBytes,
                  relOffset + blobLength <= totalLength
            else {
                return nil
            }
            let payloadSize = Int(blobLength - UInt64(genericBlobHeaderSize))
            return readSlice(blobHeaderOffset + UInt64(genericBlobHeaderSize), payloadSize)
        }
        return nil
    }
}

private extension Data {
    func uInt32LE(at offset: Int) -> UInt32 {
        let b0 = UInt32(self[startIndex + offset])
        let b1 = UInt32(self[startIndex + offset + 1]) << 8
        let b2 = UInt32(self[startIndex + offset + 2]) << 16
        let b3 = UInt32(self[startIndex + offset + 3]) << 24
        return b0 | b1 | b2 | b3
    }

    func uInt32BE(at offset: Int) -> UInt32 {
        let b0 = UInt32(self[startIndex + offset]) << 24
        let b1 = UInt32(self[startIndex + offset + 1]) << 16
        let b2 = UInt32(self[startIndex + offset + 2]) << 8
        let b3 = UInt32(self[startIndex + offset + 3])
        return b0 | b1 | b2 | b3
    }

    func uInt64BE(at offset: Int) -> UInt64 {
        (UInt64(uInt32BE(at: offset)) << 32) | UInt64(uInt32BE(at: offset + 4))
    }
}

/// 点击课表小组件时打开宿主应用的跳转链接。
enum WidgetLinks {
    static let timetable = URL(string: "teishucan://timetable")!
}
