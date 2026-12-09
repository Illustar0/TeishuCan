using Fallout.Common;
using Fallout.Common.IO;
using Fallout.Common.Tooling;
using Serilog;

partial class Build
{
    Tool Hdiutil => ToolResolver.GetEnvironmentOrPathTool("hdiutil");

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
        .Description("Packages the GraalVM native macOS DMG and verifies the bundled app signature.")
        .Executes(() =>
        {
            Assert.True(OperatingSystem.IsMacOS(), "PackageMacOs requires macOS.");
            var version = GetVersion();

            RunGradle(
                ":desktopApp:packageGraalvmDmg",
                WithEnvironment(("TEISHUCAN_OFFICIAL_BUILD", IsOfficialBuild ? "true" : "false")));

            var dmgDirectory = RootDirectory / "desktopApp/build/compose/binaries/main/graalvm-dmg";
            var dmgs = dmgDirectory.GlobFiles("*.dmg");
            Assert.HasSingleItem(dmgs, $"Expected 1 DMG in '{dmgDirectory}' but found {dmgs.Count}.");

            DistDirectory.CreateDirectory();
            var destinationDmg = DistDirectory / $"TeishuCan-{version.VersionName}-macos-arm64.dmg";
            dmgs.Single().Copy(destinationDmg, ExistsPolicy.FileOverwrite);

            // Apple 芯片不运行签名损坏的程序，挂载 DMG 检查其中 .app 的签名是否完好。
            var mountPoint = ScratchDirectory / $"dmg-{Guid.NewGuid():N}";
            Hdiutil($"attach -nobrowse -readonly -mountpoint {mountPoint} {destinationDmg}", workingDirectory: RootDirectory);
            try
            {
                Codesign($"--verify --deep --strict --verbose=2 {mountPoint / "TeishuCan.app"}", workingDirectory: RootDirectory);
            }
            finally
            {
                Hdiutil($"detach {mountPoint}", workingDirectory: RootDirectory);
            }

            Log.Information("Packaged and verified DMG: {DmgFile}", destinationDmg);
        });
}
