import java.io.File
import org.gradle.api.GradleException
import org.gradle.api.Project

data class ProjectVersion(
    val versionCode: Int,
    val versionName: String,
) {
    /** SemVer 的 version core，如 `1.1.0-dev.61+gd06cf44` 取 `1.1.0`；Apple 平台的版本号字段只允许数字和点。 */
    val versionCore: String
        get() = versionName.substringBefore('-').substringBefore('+')
}

private const val VersionNameProperty = "teishucanVersionName"
private const val VersionCodeProperty = "teishucanVersionCode"

private val GitDescriptionPattern = Regex("""(v\d+\.\d+\.\d+)-(\d+)-g([0-9a-f]+)(-dirty)?""")
private val VersionTagPattern = Regex("""v(\d+)\.(\d+)\.(\d+)""")
private val VersionOrder = compareBy<List<Int>>({ it[0] }, { it[1] }, { it[2] })

/**
 * 计算全平台共享的版本号：
 * - 传入了 Gradle 属性 `teishucanVersionName` 和 `teishucanVersionCode` 时直接采用；
 * - 未传入时按 Git 历史与 `cliff.toml` 推导，直接从 IDE 运行也能拿到完整的版本号：
 *   - [ProjectVersion.versionCode]：`1000 + HEAD 提交数`，单调递增且预留偏移余量。
 *   - [ProjectVersion.versionName]：遵循 SemVer 2.0.0，tag 上为正式版，tag 后按 `git-cliff --bumped-version` 生成预发布版本。
 */
fun Project.computeProjectVersion(): ProjectVersion {
    resolveOverriddenProjectVersion()?.let { return it }

    val commitCount = runGit("rev-list", "--count", "HEAD").toInt()
    // 尚无匹配的 v* tag 时，--always 仅输出提交哈希（及可选 -dirty），补齐为 v0.0.0-<提交数>-g<hash> 以统一解析。
    val description = runGit("describe", "--tags", "--long", "--dirty", "--always", "--match", "v[0-9]*")
        .let { if (it.startsWith("v")) it else "v0.0.0-$commitCount-g$it" }
    val bumpedTag = runGitCliff("--bumped-version")
    return ProjectVersion(
        versionCode = 1000 + commitCount,
        versionName = semVerFromGitDescription(description, bumpedTag),
    )
}

private fun Project.resolveOverriddenProjectVersion(): ProjectVersion? {
    val versionName = providers.gradleProperty(VersionNameProperty).orNull?.trim()?.takeIf(String::isNotEmpty)
    val versionCodeText = providers.gradleProperty(VersionCodeProperty).orNull?.trim()?.takeIf(String::isNotEmpty)
    if (versionName == null && versionCodeText == null) {
        return null
    }
    if (versionName == null || versionCodeText == null) {
        throw GradleException(
            "Both '$VersionNameProperty' and '$VersionCodeProperty' Gradle properties must be set together.",
        )
    }
    val versionCode = versionCodeText.toIntOrNull()?.takeIf { it > 0 }
        ?: throw GradleException("Invalid '$VersionCodeProperty' value '$versionCodeText': expected a positive integer.")
    return ProjectVersion(versionCode = versionCode, versionName = versionName)
}

private fun Project.runGit(vararg args: String): String =
    providers.exec {
        commandLine("git", *args)
        workingDir = rootDir
    }.standardOutput.asText.get().trim()

private fun Project.runGitCliff(vararg args: String): String {
    val isWindows = providers.systemProperty("os.name").get().startsWith("Windows")
    val executableName = if (isWindows) "git-cliff.exe" else "git-cliff"
    val pathEntries = providers.environmentVariable("PATH")
        .map { it.split(File.pathSeparatorChar) }
        .getOrElse(emptyList())

    // JVM 守护进程可能沿用旧命令搜索路径，按本次构建的 PATH 解析绝对路径。
    val executable = pathEntries.asSequence()
        .map { rootDir.resolve(it).resolve(executableName) }
        .firstOrNull { it.isFile && it.canExecute() }
        ?: throw GradleException("git-cliff was not found on Gradle's PATH. Install git-cliff and add it to PATH.")

    return providers.exec {
        commandLine(executable.absolutePath, *args)
        // 在子模块目录运行时 git-cliff 只统计改动过该子目录的提交，固定在根仓库运行以对齐全工程提交。
        workingDir = rootDir
    }.standardOutput.asText.get().trim()
}

private fun versionOf(tag: String): List<Int> =
    requireNotNull(VersionTagPattern.matchEntire(tag)) { "Cannot parse version tag: $tag" }
        .destructured.toList().map(String::toInt)

private fun semVerFromGitDescription(description: String, bumpedTag: String): String {
    val match = requireNotNull(GitDescriptionPattern.matchEntire(description)) {
        "Cannot parse `git describe` output: $description"
    }
    val (tag, distance, hash, dirtyMarker) = match.destructured
    val isDirty = dirtyMarker.isNotEmpty()
    val buildMetadata = if (isDirty) "g$hash.dirty" else "g$hash"
    val (major, minor, patch) = versionOf(tag)
    if (distance == "0") {
        return if (isDirty) "$major.$minor.$patch+$buildMetadata" else "$major.$minor.$patch"
    }
    // 若 tag 后无触发递增的提交（如仅含被跳过的 chore 或非约定式提交），git-cliff 会原样返回当前 tag，此处保底递增补丁号。
    val next = maxOf(versionOf(bumpedTag), listOf(major, minor, patch + 1), VersionOrder)
    return "${next.joinToString(".")}-dev.$distance+$buildMetadata"
}
