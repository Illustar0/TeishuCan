package com.illustar0.teishucan.domain

import kotlinx.serialization.Serializable

private const val AppUrlScheme = "teishucan://"

/** 冷启动进入应用时默认打开的主分页。 */
enum class StartDestination {
    Home,
    Timetable,
    Services;

    companion object {
        /** 解析 `teishucan://<page>` 跳转链接，无法识别的地址返回 `null`。 */
        fun fromUrl(urlString: String): StartDestination? {
            if (!urlString.startsWith(AppUrlScheme, ignoreCase = true)) return null
            val host = urlString
                .substring(AppUrlScheme.length)
                .substringBefore('/')
                .substringBefore('?')
                .lowercase()
            return when (host) {
                "home" -> Home
                "timetable" -> Timetable
                "services" -> Services
                else -> null
            }
        }
    }
}

enum class ExternalLinkMode {
    InAppCustomTabs,
    SystemBrowser,
}

/** 下载安装包时访问 GitHub 的网络通道；检查更新始终直连 GitHub API，以保证 SHA-256 校验值来自 GitHub 本身。 */
enum class GithubUpdateChannel {
    Official,
    Proxy7ed,
    Custom,
}

@Serializable
data class AppPreferences(
    val startDestination: StartDestination = StartDestination.Home,
    val externalLinkMode: ExternalLinkMode = ExternalLinkMode.InAppCustomTabs,
    val isDiagnosticsEnabled: Boolean = true,
    val isFileLoggingEnabled: Boolean = false,
    val lastClassroomCampusId: Long? = null,
    val classroomBuildingOrder: List<Long> = emptyList(),
    val hiddenClassroomBuildingIds: Set<Long> = emptySet(),
    val isAutoUpdateCheckEnabled: Boolean = true,
    val isUpdateBadgeEnabled: Boolean = true,
    val githubUpdateChannel: GithubUpdateChannel = GithubUpdateChannel.Official,
    val customGithubProxyUrl: String = "",
)

val AppPreferences.classroomBuildingLayout: ClassroomBuildingLayout
    get() = ClassroomBuildingLayout(
        orderedIds = classroomBuildingOrder,
        hiddenIds = hiddenClassroomBuildingIds,
    )

fun AppPreferences.withClassroomBuildingLayout(layout: ClassroomBuildingLayout): AppPreferences = copy(
    classroomBuildingOrder = layout.orderedIds,
    hiddenClassroomBuildingIds = layout.hiddenIds,
)
