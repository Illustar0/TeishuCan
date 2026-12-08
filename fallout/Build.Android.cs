using System.Globalization;
using System.Text.Json.Serialization;
using Fallout.Common;
using Fallout.Common.IO;
using Fallout.Common.Utilities;
using Serilog;

partial class Build
{
    // 与 androidApp/build.gradle.kts 的 splits.abi 及产物上传步骤保持一致。
    static readonly string[] ExpectedAndroidAbis =
    [
        "arm64-v8a",
        "armeabi-v7a",
        "universal",
        "x86",
        "x86_64"
    ];

    [Parameter("Base64-encoded Android release keystore"), Secret]
    readonly string? ReleaseKeystoreBase64;

    [Parameter("Path to an existing Android release keystore file")]
    readonly string? ReleaseKeystoreFile;

    [Parameter("Password for the Android release keystore"), Secret]
    readonly string? ReleaseKeystorePassword;

    [Parameter("Key alias inside the Android release keystore"), Secret]
    readonly string? ReleaseKeyAlias;

    [Parameter("Password for the Android release signing key"), Secret]
    readonly string? ReleaseKeyPassword;

    bool HasAndroidReleaseSigning =>
        (!string.IsNullOrWhiteSpace(ReleaseKeystoreFile) || !string.IsNullOrWhiteSpace(ReleaseKeystoreBase64)) &&
        !string.IsNullOrWhiteSpace(ReleaseKeystorePassword) &&
        !string.IsNullOrWhiteSpace(ReleaseKeyAlias) &&
        !string.IsNullOrWhiteSpace(ReleaseKeyPassword);

    bool HasAnyAndroidReleaseSigningInput =>
        !string.IsNullOrWhiteSpace(ReleaseKeystoreFile) ||
        !string.IsNullOrWhiteSpace(ReleaseKeystoreBase64) ||
        !string.IsNullOrWhiteSpace(ReleaseKeystorePassword) ||
        !string.IsNullOrWhiteSpace(ReleaseKeyAlias) ||
        !string.IsNullOrWhiteSpace(ReleaseKeyPassword);

    Target BuildAndroid => target => target
        .Description("Builds Release APKs (signed when credentials are provided, unsigned otherwise).")
        .Executes(() =>
        {
            if (!HasAndroidReleaseSigning)
            {
                Assert.False(
                    HasAnyAndroidReleaseSigningInput,
                    "Incomplete Android release signing parameters; provide keystore, store password, key alias, and key password together.");

                RunGradle(
                    ":androidApp:assembleRelease",
                    WithEnvironment(("TEISHUCAN_OFFICIAL_BUILD", IsOfficialBuild ? "true" : "false")));
                return;
            }

            using var keystore = ResolveReleaseKeystore();
            RunGradle(
                ":androidApp:assembleRelease",
                WithEnvironment(
                    ("RELEASE_KEYSTORE_FILE", keystore.Path),
                    ("RELEASE_KEYSTORE_PASSWORD", ReleaseKeystorePassword!),
                    ("RELEASE_KEY_ALIAS", ReleaseKeyAlias!),
                    ("RELEASE_KEY_PASSWORD", ReleaseKeyPassword!),
                    ("TEISHUCAN_OFFICIAL_BUILD", IsOfficialBuild ? "true" : "false")));
        });

    Target PackageAndroid => target => target
        .Description("Verifies signed Release APK splits and copies them into dist/.")
        .DependsOn(BuildAndroid)
        .Requires(() => ReleaseKeystorePassword)
        .Requires(() => ReleaseKeyAlias)
        .Requires(() => ReleaseKeyPassword)
        .Executes(() =>
        {
            var apkReleaseDirectory = RootDirectory / "androidApp/build/outputs/apk/release";
            var metadataFile = apkReleaseDirectory / "output-metadata.json";
            Assert.FileExists(metadataFile);

            var metadata = metadataFile.ReadJson<AgpOutputMetadata>();
            var elements = metadata.Elements ?? [];
            Assert.NotEmpty(elements);

            var versionName = elements[0].VersionName;
            var versionCode = elements[0].VersionCode;
            Assert.True(!string.IsNullOrWhiteSpace(versionName), "output-metadata.json is missing versionName.");
            Assert.True(versionCode > 0, $"output-metadata.json has invalid versionCode: {versionCode}.");

            DistDirectory.CreateDirectory();
            var collectedAbis = new List<string>(elements.Count);

            foreach (var element in elements)
            {
                Assert.True(!string.IsNullOrWhiteSpace(element.OutputFile), "APK entry is missing outputFile.");
                Assert.False(
                    element.OutputFile!.EndsWith("-unsigned.apk", StringComparison.Ordinal),
                    $"{element.OutputFile} is unsigned; check the release signing variables.");

                var abi = element.Filters?
                    .FirstOrDefault(filter => filter.FilterType == "ABI")
                    ?.Value ?? "universal";

                var sourceApk = apkReleaseDirectory / element.OutputFile;
                Assert.FileExists(sourceApk);
                sourceApk.Copy(DistDirectory / $"TeishuCan-{versionName}-{abi}.apk", ExistsPolicy.FileOverwrite);
                collectedAbis.Add(abi);
            }

            collectedAbis.Sort(StringComparer.Ordinal);
            Assert.True(
                collectedAbis.SequenceEqual(ExpectedAndroidAbis, StringComparer.Ordinal),
                $"Expected APKs for ABIs [{string.Join(", ", ExpectedAndroidAbis)}] but found [{string.Join(", ", collectedAbis)}]. Keep splits.abi and packaging in sync.");

            WriteGitHubOutputs(
                ("version", versionName!),
                ("version-code", versionCode.ToString(CultureInfo.InvariantCulture)));

            Log.Information(
                "Collected {Count} signed APKs for {VersionName} ({VersionCode}).",
                collectedAbis.Count,
                versionName,
                versionCode);
        });

    KeystoreFileScope ResolveReleaseKeystore()
    {
        if (!string.IsNullOrWhiteSpace(ReleaseKeystoreFile))
        {
            var existing = ResolveRootPath(ReleaseKeystoreFile);
            Assert.FileExists(existing);
            return new KeystoreFileScope(existing, deleteOnDispose: false);
        }

        Assert.True(
            !string.IsNullOrWhiteSpace(ReleaseKeystoreBase64),
            "Either ReleaseKeystoreFile or ReleaseKeystoreBase64 must be provided.");

        var keystoreBytes = Convert.FromBase64String(ReleaseKeystoreBase64!.Trim());
        var temporaryKeystore = ScratchDirectory / $"release-{Guid.NewGuid():N}.jks";
        temporaryKeystore.WriteAllBytes(keystoreBytes);
        return new KeystoreFileScope(temporaryKeystore, deleteOnDispose: true);
    }

    sealed class KeystoreFileScope(AbsolutePath path, bool deleteOnDispose) : IDisposable
    {
        public AbsolutePath Path { get; } = path;

        public void Dispose()
        {
            if (deleteOnDispose)
            {
                Path.DeleteFile();
            }
        }
    }

    sealed record AgpOutputMetadata(
        [property: JsonPropertyName("elements")] IReadOnlyList<AgpApkElement>? Elements);

    sealed record AgpApkElement(
        [property: JsonPropertyName("outputFile")] string? OutputFile,
        [property: JsonPropertyName("versionCode")] int VersionCode,
        [property: JsonPropertyName("versionName")] string? VersionName,
        [property: JsonPropertyName("filters")] IReadOnlyList<AgpVariantFilter>? Filters);

    sealed record AgpVariantFilter(
        [property: JsonPropertyName("filterType")] string? FilterType,
        [property: JsonPropertyName("value")] string? Value);
}
