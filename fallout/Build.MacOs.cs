using Fallout.Common;
using Fallout.Common.IO;
using Fallout.Common.Tooling;
using Serilog;

partial class Build
{
    [Parameter("Sentry auth token used to upload desktop JVM source context"), Secret]
    readonly string? SentryAuthToken;

    Tool Hdiutil => ToolResolver.GetEnvironmentOrPathTool("hdiutil");
    Tool Ditto => ToolResolver.GetEnvironmentOrPathTool("ditto");

    Target BuildMacOs => target => target
        .Description("Builds the GraalVM native macOS app bundle with embedded widgets.")
        .OnlyWhenStatic(() => OperatingSystem.IsMacOS())
        .Executes(() =>
        {
            RunGradle(
                ":desktopApp:createGraalvmNativeDistributable",
                WithEnvironment(("TEISHUCAN_OFFICIAL_BUILD", IsOfficialBuild ? "true" : "false")));
        });

    Target PackageMacOs => target => target
        .Description("Packages the GraalVM native macOS DMG, ZIP, blockmaps, and merged latest-mac.yml.")
        .Executes(() =>
        {
            Assert.True(OperatingSystem.IsMacOS(), "PackageMacOs requires macOS.");
            var version = GetVersion();

            var tasks = ":desktopApp:packageGraalvmDmg :desktopApp:packageGraalvmZip :desktopApp:mergeGraalvmUpdateYml";
            var environment = new List<(string Key, string Value)>
            {
                ("TEISHUCAN_OFFICIAL_BUILD", IsOfficialBuild ? "true" : "false")
            };
            if (!string.IsNullOrWhiteSpace(SentryAuthToken))
            {
                tasks += " :desktopApp:sentryUploadSourceBundleJava";
                environment.Add(("SENTRY_AUTH_TOKEN", SentryAuthToken.Trim()));
            }

            RunGradle(tasks, WithEnvironment([.. environment]));

            var binariesRoot = RootDirectory / "desktopApp/build/compose/binaries/main";
            var artifactPrefix = $"TeishuCan-{version.VersionName}-macos-arm64";
            var sourceDmg = binariesRoot / "graalvm-dmg" / $"{artifactPrefix}.dmg";
            var sourceDmgBlockmap = binariesRoot / "graalvm-dmg" / $"{artifactPrefix}.dmg.blockmap";
            var sourceZip = binariesRoot / "graalvm-zip" / $"{artifactPrefix}.zip";
            var sourceZipBlockmap = binariesRoot / "graalvm-zip" / $"{artifactPrefix}.zip.blockmap";
            var sourceManifest = binariesRoot / "graalvm-update-yml" / "latest-mac.yml";

            Assert.FileExists(sourceDmg);
            Assert.FileExists(sourceZip);
            Assert.FileExists(sourceZipBlockmap);
            Assert.FileExists(sourceManifest);

            // Apple 芯片不运行签名损坏的程序，分别核验 DMG 与自更新 ZIP 里的 .app 签名是否完好。
            VerifyMacOsDmgSignature(sourceDmg);
            VerifyMacOsZipSignature(sourceZip);

            DistDirectory.CreateDirectory();
            var destinationDmg = DistDirectory / sourceDmg.Name;
            var destinationZip = DistDirectory / sourceZip.Name;
            var destinationZipBlockmap = DistDirectory / sourceZipBlockmap.Name;
            var destinationManifest = DistDirectory / sourceManifest.Name;

            sourceDmg.Copy(destinationDmg, ExistsPolicy.FileOverwrite);
            if (sourceDmgBlockmap.FileExists())
            {
                sourceDmgBlockmap.Copy(DistDirectory / sourceDmgBlockmap.Name, ExistsPolicy.FileOverwrite);
            }
            sourceZip.Copy(destinationZip, ExistsPolicy.FileOverwrite);
            sourceZipBlockmap.Copy(destinationZipBlockmap, ExistsPolicy.FileOverwrite);
            sourceManifest.Copy(destinationManifest, ExistsPolicy.FileOverwrite);

            Log.Information(
                "Packaged and verified macOS release artifacts: {DmgFile}, {ZipFile}, {ManifestFile}",
                destinationDmg,
                destinationZip,
                destinationManifest);
        });

    void VerifyMacOsDmgSignature(AbsolutePath dmgFile)
    {
        var mountPoint = ScratchDirectory / $"dmg-{Guid.NewGuid():N}";
        Hdiutil($"attach -nobrowse -readonly -mountpoint {mountPoint} {dmgFile}", workingDirectory: RootDirectory);
        try
        {
            Codesign($"--verify --deep --strict --verbose=2 {mountPoint / "TeishuCan.app"}", workingDirectory: RootDirectory);
        }
        finally
        {
            Hdiutil($"detach {mountPoint}", workingDirectory: RootDirectory);
        }
    }

    void VerifyMacOsZipSignature(AbsolutePath zipFile)
    {
        var extractDir = (ScratchDirectory / $"zip-{Guid.NewGuid():N}").CreateOrCleanDirectory();
        try
        {
            Ditto($"-x -k {zipFile} {extractDir}", workingDirectory: RootDirectory);
            Codesign($"--verify --deep --strict --verbose=2 {extractDir / "TeishuCan.app"}", workingDirectory: RootDirectory);
        }
        finally
        {
            extractDir.DeleteDirectory();
        }
    }
}
