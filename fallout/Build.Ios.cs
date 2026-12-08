using System.Globalization;
using System.Text.Json.Serialization;
using Fallout.Common;
using Fallout.Common.IO;
using Fallout.Common.Tooling;
using Serilog;

partial class Build
{
    [Parameter("Directory for intermediate Xcode DerivedData")]
    readonly string? DerivedDataPath;

    Tool Xcodebuild => ToolResolver.GetEnvironmentOrPathTool("xcodebuild");
    Tool Xcrun => ToolResolver.GetEnvironmentOrPathTool("xcrun");
    Tool Codesign => ToolResolver.GetEnvironmentOrPathTool("codesign");
    Tool Zip => ToolResolver.GetEnvironmentOrPathTool("zip");
    Tool Cp => ToolResolver.GetTool("/bin/cp");

    AbsolutePath IosDerivedDataDirectory =>
        !string.IsNullOrWhiteSpace(DerivedDataPath)
            ? ResolveRootPath(DerivedDataPath)
            : ScratchDirectory / "DerivedData";

    Target TestIos => target => target
        .Description("Runs Kotlin/Native iOS simulator tests and iOS widget tests.")
        .Executes(() =>
        {
            Assert.True(OperatingSystem.IsMacOS(), "TestIos requires macOS and Xcode.");
            var version = GetVersion();

            RunGradle(":composeApp:iosSimulatorArm64Test");

            var catalog = Xcrun(
                    "simctl list devices available -j",
                    workingDirectory: RootDirectory,
                    logOutput: false,
                    logInvocation: false)
                .StdToJson<SimctlDeviceCatalog>();

            var simulatorUdid = SelectAvailableIosSimulatorUdid(catalog);
            Log.Information("Selected iOS simulator: {SimulatorUdid}", simulatorUdid);

            var testDerivedData = ScratchDirectory / "TestDerivedData";
            var destination = $"platform=iOS Simulator,id={simulatorUdid}";
            Xcodebuild(
                arguments: $"-project iosApp/iosApp.xcodeproj -scheme ClassWidgetsTests -destination {destination} -derivedDataPath {testDerivedData} test",
                workingDirectory: RootDirectory,
                environmentVariables: BuildIosEnvironment(version));
        });

    Target BuildIos => target => target
        .Description("Builds an unsigned Release iosApp bundle to verify native linkage.")
        .Executes(() =>
        {
            Assert.True(OperatingSystem.IsMacOS(), "BuildIos requires macOS and Xcode.");
            var version = GetVersion();

            Xcodebuild(
                arguments: $"-project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release -destination generic/platform=iOS -derivedDataPath {IosDerivedDataDirectory} CODE_SIGNING_ALLOWED=NO build",
                workingDirectory: RootDirectory,
                environmentVariables: BuildIosEnvironment(version));
        });

    Target PackageIos => target => target
        .Description("Ad-hoc signs the Release iosApp bundle with entitlements and packages an IPA.")
        .DependsOn(BuildIos)
        .Executes(() =>
        {
            Assert.True(OperatingSystem.IsMacOS(), "PackageIos requires macOS and Xcode.");
            var version = GetVersion();
            var builtApp = IosDerivedDataDirectory / "Build/Products/Release-iphoneos/TeishuCan.app";
            Assert.DirectoryExists(builtApp);

            var ipaRoot = (ScratchDirectory / "ipa").CreateOrCleanDirectory();
            var payloadDirectory = (ipaRoot / "Payload").CreateDirectory();
            var stagedApp = payloadDirectory / "TeishuCan.app";

            // 用系统 cp -R 复制 .app 包，保留内部二进制的可执行权限位与符号链接。
            Cp($"-R {builtApp} {stagedApp}", workingDirectory: RootDirectory);

            var frameworksDirectory = stagedApp / "Frameworks";
            if (frameworksDirectory.DirectoryExists())
            {
                // 先签嵌套在内部的动态库和子框架，再签外层框架，顺序等同于 `find -depth`。
                var nestedBinaries = frameworksDirectory.GlobFiles("**/*.dylib")
                    .Concat(frameworksDirectory.GlobDirectories("**/*.framework"))
                    .OrderByDescending(path => path.ToString().Count(character => character == Path.DirectorySeparatorChar))
                    .ThenBy(path => path.ToString(), StringComparer.Ordinal);

                foreach (var binary in nestedBinaries)
                {
                    Codesign($"--force --sign - --timestamp=none {binary}", workingDirectory: RootDirectory);
                }
            }

            // 仓库未配置 Apple 签名证书；补做免证书签名把 App Group 等权限写进二进制，供巨魔与重签工具读取。
            var widgetEntitlements = RootDirectory / "iosApp/ClassWidgetsExtension/ClassWidgetsExtension.entitlements";
            var widgetAppex = stagedApp / "PlugIns/ClassWidgetsExtension.appex";
            Codesign(
                $"--force --sign - --timestamp=none --generate-entitlement-der --entitlements {widgetEntitlements} {widgetAppex}",
                workingDirectory: RootDirectory);

            var appEntitlements = RootDirectory / "iosApp/iosApp/iosApp.entitlements";
            Codesign(
                $"--force --sign - --timestamp=none --generate-entitlement-der --entitlements {appEntitlements} {stagedApp}",
                workingDirectory: RootDirectory);

            DistDirectory.CreateDirectory();
            var ipaFile = DistDirectory / $"TeishuCan-{version.VersionName}-unsigned.ipa";
            ipaFile.DeleteFile();

            Zip($"-qry {ipaFile} Payload", workingDirectory: ipaRoot);
            Log.Information("Packaged IPA: {IpaFile}", ipaFile);
        });

    IReadOnlyDictionary<string, string> BuildIosEnvironment(ProjectVersion version)
    {
        var codeText = version.VersionCode.ToString(CultureInfo.InvariantCulture);
        return WithEnvironment(
            ("TEISHUCAN_OFFICIAL_BUILD", IsOfficialBuild ? "true" : "false"),
            ("TEISHUCAN_VERSION_CORE", version.VersionCore),
            ("TEISHUCAN_VERSION_CODE", codeText),
            ("ORG_GRADLE_PROJECT_teishucanVersionName", version.VersionName),
            ("ORG_GRADLE_PROJECT_teishucanVersionCode", codeText));
    }

    static string SelectAvailableIosSimulatorUdid(SimctlDeviceCatalog? catalog)
    {
        var udid = catalog?.Devices?
            .Where(runtime => runtime.Key.Contains("iOS", StringComparison.Ordinal))
            .OrderBy(runtime => runtime.Key, StringComparer.Ordinal)
            .Select(runtime => runtime.Value
                .FirstOrDefault(device => device.IsAvailable && !string.IsNullOrWhiteSpace(device.Udid))
                ?.Udid)
            .LastOrDefault(candidate => candidate is not null);

        Assert.True(!string.IsNullOrWhiteSpace(udid), "No available iOS simulator found.");
        return udid!;
    }

    sealed record SimctlDeviceCatalog(
        [property: JsonPropertyName("devices")] IReadOnlyDictionary<string, IReadOnlyList<SimctlDevice>>? Devices);

    sealed record SimctlDevice(
        [property: JsonPropertyName("udid")] string? Udid,
        [property: JsonPropertyName("isAvailable")] bool IsAvailable);
}
