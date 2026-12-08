using System.Globalization;
using System.Text.RegularExpressions;
using Fallout.Common;
using Fallout.Common.CI;
using Fallout.Common.CI.GitHubActions;
using Fallout.Common.IO;
using Fallout.Common.Tooling;
using Serilog;

/// <summary>
/// 统一编排全平台的代码检查、测试、安装包签名归档与发版清单生成。
/// </summary>
partial class Build : FalloutBuild
{
    const int VersionCodeOffset = 1000;

    public static int Main() => Execute<Build>(build => build.Check);

    [CI]
    readonly GitHubActions? GitHubActions;

    [LocalPath(windowsPath: "gradlew.bat", unixPath: "gradlew")]
    readonly Tool Gradle = null!;

    [PathVariable("git")]
    readonly Tool Git = null!;

    [PathVariable("git-cliff")]
    readonly Tool GitCliff = null!;

    [Parameter("Release tag (such as v1.1.0) to stamp onto packaged artifacts")]
    readonly string? ReleaseTag;

    [Parameter("Mark artifacts as official distributed builds so opt-in diagnostics take effect")]
    readonly bool OfficialBuild;

    ProjectVersion? cachedVersion;

    bool IsOfficialBuild =>
        OfficialBuild ||
        string.Equals(
            EnvironmentInfo.GetVariable("TEISHUCAN_OFFICIAL_BUILD"),
            "true",
            StringComparison.OrdinalIgnoreCase);

    AbsolutePath DistDirectory => RootDirectory / "dist";

    AbsolutePath ScratchDirectory =>
        EnvironmentInfo.GetVariable("RUNNER_TEMP") is { Length: > 0 } runnerTemp
            ? (AbsolutePath)runnerTemp
            : TemporaryDirectory;

    Target PrintVersion => target => target
        .Description("Prints the resolved versionName, versionCode, and versionCore.")
        .Executes(() =>
        {
            var version = GetVersion();
            Log.Information(
                "Version: {VersionName} (code {VersionCode}, core {VersionCore})",
                version.VersionName,
                version.VersionCode,
                version.VersionCore);
        });

    Target Check => target => target
        .Description("Runs Detekt across all modules, Android Lint, and unit tests.")
        .Executes(() =>
        {
            RunGradle(
                "--continue :composeApp:detekt :androidApp:detekt :desktopApp:detekt " +
                ":androidApp:lintDebug :composeApp:testAndroidHostTest :composeApp:jvmTest");
        });

    Target Compile => target => target
        .Description("Builds release bundles for all platforms supported on the current host.")
        .DependsOn(BuildAndroid, BuildIos, BuildMacOs);

    void RunGradle(
        string tasksAndFlags,
        IReadOnlyDictionary<string, string>? environmentVariables = null)
    {
        var version = GetVersion();
        Gradle(
            arguments: $"-PteishucanVersionName={version.VersionName} -PteishucanVersionCode={version.VersionCode} {tasksAndFlags:nq}",
            workingDirectory: RootDirectory,
            environmentVariables: environmentVariables);
    }

    ProjectVersion GetVersion()
    {
        if (cachedVersion is not null)
        {
            return cachedVersion;
        }

        var countText = Git("rev-list --count HEAD", workingDirectory: RootDirectory, logOutput: false, logInvocation: false)
            .StdToText()
            .Trim();
        var commitCount = int.Parse(countText, CultureInfo.InvariantCulture);

        if (!string.IsNullOrWhiteSpace(ReleaseTag))
        {
            // 发版打包直接按目标 tag 算出正式版本号，省去在本地仓库临时打 tag，同时保留对未提交改动的检查。
            var trimmedTag = ReleaseTag.Trim();
            _ = ParseVersionTag(trimmedTag);
            var headHash = Git("describe --always --dirty --exclude=*", workingDirectory: RootDirectory, logOutput: false, logInvocation: false)
                .StdToText()
                .Trim();
            cachedVersion = DeriveVersion(commitCount, $"{trimmedTag}-0-g{headHash}", trimmedTag);
            return cachedVersion;
        }

        var description = Git("describe --tags --long --dirty --always --match v[0-9]*", workingDirectory: RootDirectory, logOutput: false, logInvocation: false)
            .StdToText()
            .Trim();
        var bumpedTag = GitCliff("--bumped-version", workingDirectory: RootDirectory, logOutput: false, logInvocation: false)
            .StdToText()
            .Trim();

        cachedVersion = DeriveVersion(commitCount, description, bumpedTag);
        return cachedVersion;
    }

    static ProjectVersion DeriveVersion(int commitCount, string gitDescription, string bumpedTag)
    {
        // 仓库还没有匹配的 v* tag 时，--always 只输出提交哈希（及可选的 -dirty），补齐前缀后再统一解析。
        var normalized = gitDescription.StartsWith('v')
            ? gitDescription
            : $"v0.0.0-{commitCount}-g{gitDescription}";

        var match = GitDescriptionRegex().Match(normalized);
        Assert.True(match.Success, $"Cannot parse `git describe` output: {gitDescription}");

        var tag = match.Groups[1].Value;
        var distance = match.Groups[2].Value;
        var hash = match.Groups[3].Value;
        var isDirty = match.Groups[4].Success;
        var buildMetadata = isDirty ? $"g{hash}.dirty" : $"g{hash}";

        var current = ParseVersionTag(tag);
        if (distance == "0")
        {
            var releaseName = isDirty
                ? $"{current.Major}.{current.Minor}.{current.Patch}+{buildMetadata}"
                : $"{current.Major}.{current.Minor}.{current.Patch}";
            return new ProjectVersion(VersionCodeOffset + commitCount, releaseName);
        }

        // 若 tag 之后只有被跳过的提交，git-cliff 会原样返回当前 tag，这里至少把补丁号加一。
        var bumped = ParseVersionTag(bumpedTag);
        var floor = new SemanticCore(current.Major, current.Minor, current.Patch + 1);
        var next = bumped.CompareTo(floor) >= 0 ? bumped : floor;
        return new ProjectVersion(
            VersionCodeOffset + commitCount,
            $"{next.Major}.{next.Minor}.{next.Patch}-dev.{distance}+{buildMetadata}");
    }

    static SemanticCore ParseVersionTag(string tag)
    {
        var match = VersionTagRegex().Match(tag);
        Assert.True(match.Success, $"Cannot parse version tag: {tag}");
        return new SemanticCore(
            int.Parse(match.Groups[1].Value, CultureInfo.InvariantCulture),
            int.Parse(match.Groups[2].Value, CultureInfo.InvariantCulture),
            int.Parse(match.Groups[3].Value, CultureInfo.InvariantCulture));
    }

    static IReadOnlyDictionary<string, string> WithEnvironment(params (string Key, string Value)[] overrides)
    {
        var comparer = OperatingSystem.IsWindows()
            ? StringComparer.OrdinalIgnoreCase
            : StringComparer.Ordinal;
        var environment = new Dictionary<string, string>(EnvironmentInfo.Variables, comparer);
        foreach (var (key, value) in overrides)
        {
            environment[key] = value;
        }

        return environment;
    }

    static void WriteGitHubOutputs(params (string Key, string Value)[] entries)
    {
        var outputFile = EnvironmentInfo.GetVariable("GITHUB_OUTPUT");
        if (string.IsNullOrWhiteSpace(outputFile))
        {
            return;
        }

        ((AbsolutePath)outputFile).AppendAllLines(entries.Select(entry => $"{entry.Key}={entry.Value}"));
    }

    AbsolutePath ResolveRootPath(string path) =>
        Path.IsPathRooted(path) ? (AbsolutePath)path : RootDirectory / path;

    [GeneratedRegex(@"^(v\d+\.\d+\.\d+)-(\d+)-g([0-9a-f]+)(-dirty)?$", RegexOptions.CultureInvariant)]
    private static partial Regex GitDescriptionRegex();

    [GeneratedRegex(@"^v(\d+)\.(\d+)\.(\d+)$", RegexOptions.CultureInvariant)]
    private static partial Regex VersionTagRegex();

    sealed record ProjectVersion(int VersionCode, string VersionName)
    {
        /// <summary>
        /// 取 SemVer 的主版本号（如 <c>1.1.0-dev.61+gd06cf44</c> 取 <c>1.1.0</c>），供只接受数字和点的 Apple 版本字段使用。
        /// </summary>
        public string VersionCore
        {
            get
            {
                var hyphenIndex = VersionName.IndexOf('-');
                var withoutPreRelease = hyphenIndex >= 0 ? VersionName[..hyphenIndex] : VersionName;
                var plusIndex = withoutPreRelease.IndexOf('+');
                return plusIndex >= 0 ? withoutPreRelease[..plusIndex] : withoutPreRelease;
            }
        }
    }

    readonly record struct SemanticCore(int Major, int Minor, int Patch) : IComparable<SemanticCore>
    {
        public int CompareTo(SemanticCore other)
        {
            var major = Major.CompareTo(other.Major);
            if (major != 0)
            {
                return major;
            }

            var minor = Minor.CompareTo(other.Minor);
            return minor != 0 ? minor : Patch.CompareTo(other.Patch);
        }
    }
}
