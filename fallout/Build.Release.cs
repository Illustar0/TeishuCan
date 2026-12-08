using System.Security.Cryptography;
using System.Text.Encodings.Web;
using System.Text.Json;
using System.Text.Json.Serialization;
using Fallout.Common;
using Fallout.Common.IO;
using Fallout.Common.Tooling;
using Fallout.Common.Utilities;
using Serilog;

partial class Build
{
    static readonly JsonSerializerOptions ManifestJsonOptions = new()
    {
        WriteIndented = true,
        // 保留发版说明里的中文与 Emoji 原样输出，不转义成 \uXXXX。
        Encoder = JavaScriptEncoder.UnsafeRelaxedJsonEscaping
    };

    [Parameter("GitHub owner/name slug used to build release URLs")]
    readonly string Repository = EnvironmentInfo.GetVariable("GITHUB_REPOSITORY") ?? "Illustar0/TeishuCan";

    [Parameter("Expected packaged versionName checked before writing latest.json")]
    readonly string? ExpectedVersion;

    [Parameter("Explicit versionCode used when writing latest.json from downloaded artifacts")]
    readonly int? ManifestVersionCode;

    [Parameter("Path to the release notes Markdown file")]
    readonly string ReleaseNotesPath = "release-notes.md";

    Target PrepareRelease => target => target
        .Description("Calculates the next release tag with git-cliff and writes release notes.")
        .Executes(() =>
        {
            if (GitHubActions is not null)
            {
                Assert.True(
                    GitHubActions.Ref == "refs/heads/main",
                    "Releases must be dispatched from main.");
            }

            var nextTag = GitCliff("--bumped-version", workingDirectory: RootDirectory, logOutput: false, logInvocation: false)
                .StdToText()
                .Trim();
            Assert.True(nextTag.StartsWith('v'), $"Expected bumped tag to start with 'v', got '{nextTag}'.");

            var existingTag = Git($"tag --list {nextTag}", workingDirectory: RootDirectory, logOutput: false, logInvocation: false)
                .StdToText()
                .Trim();
            Assert.False(
                existingTag == nextTag,
                $"Tag {nextTag} already exists; there are no releasable commits since it.");

            var notesFile = ResolveRootPath(ReleaseNotesPath);
            GitCliff($"--unreleased --tag {nextTag} --output {notesFile}", workingDirectory: RootDirectory);

            var releaseVersion = nextTag[1..];
            WriteGitHubOutputs(
                ("tag", nextTag),
                ("version", releaseVersion));

            Log.Information("Prepared release {Tag} ({NotesFile}).", nextTag, notesFile);
        });

    Target GenerateUpdateManifest => target => target
        .Description("Verifies the packaged release version and writes dist/latest.json.")
        .Requires(() => ReleaseTag)
        .Executes(() =>
        {
            var tag = ReleaseTag!.Trim();
            Assert.True(tag.StartsWith('v'), $"ReleaseTag must start with 'v', got '{tag}'.");

            var releaseVersion = tag[1..];
            // 工作区不干净时打包产出的 versionName 会带上 +dirty，这里核对一致后再生成更新清单。
            if (!string.IsNullOrWhiteSpace(ExpectedVersion))
            {
                Assert.True(
                    ExpectedVersion.Trim() == releaseVersion,
                    $"Packaged versionName '{ExpectedVersion}' does not match '{releaseVersion}'.");
            }

            var notesFile = ResolveRootPath(ReleaseNotesPath);
            Assert.FileExists(notesFile);

            var prefix = $"TeishuCan-{releaseVersion}-";
            const string suffix = ".apk";
            var apkFiles = DistDirectory.GlobFiles($"{prefix}*{suffix}");
            Assert.NotEmpty(apkFiles, $"No APKs matching '{prefix}*{suffix}' were found in '{DistDirectory}'.");

            var assets = apkFiles
                .Select(apkFile =>
                {
                    var name = apkFile.Name;
                    var abi = name[prefix.Length..^suffix.Length];
                    using var stream = File.OpenRead(apkFile);
                    var sha256 = Convert.ToHexStringLower(SHA256.HashData(stream));
                    var size = apkFile.ToFileInfo().Length;
                    var url = $"https://github.com/{Repository}/releases/download/{tag}/{name}";
                    return new UpdateManifestAsset(abi, name, url, sha256, size);
                })
                .OrderBy(asset => asset.Abi, StringComparer.Ordinal)
                .ToArray();

            var versionCode = ManifestVersionCode ?? GetVersion().VersionCode;
            var notes = notesFile.ReadAllText().TrimEnd('\r', '\n');
            var manifest = new UpdateManifest(
                Version: releaseVersion,
                VersionCode: versionCode,
                Tag: tag,
                ReleaseUrl: $"https://github.com/{Repository}/releases/tag/{tag}",
                Notes: notes,
                Assets: assets);

            var outputFile = DistDirectory / "latest.json";
            outputFile.WriteJson(manifest, ManifestJsonOptions);
            Log.Information("Wrote update manifest: {OutputFile}", outputFile);
        });

    sealed record UpdateManifest(
        [property: JsonPropertyName("version")] string Version,
        [property: JsonPropertyName("versionCode")] int VersionCode,
        [property: JsonPropertyName("tag")] string Tag,
        [property: JsonPropertyName("releaseUrl")] string ReleaseUrl,
        [property: JsonPropertyName("notes")] string Notes,
        [property: JsonPropertyName("assets")] IReadOnlyList<UpdateManifestAsset> Assets);

    sealed record UpdateManifestAsset(
        [property: JsonPropertyName("abi")] string Abi,
        [property: JsonPropertyName("name")] string Name,
        [property: JsonPropertyName("url")] string Url,
        [property: JsonPropertyName("sha256")] string Sha256,
        [property: JsonPropertyName("size")] long Size);
}
