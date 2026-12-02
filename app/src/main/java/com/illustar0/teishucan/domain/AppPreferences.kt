package com.illustar0.teishucan.domain

import kotlinx.serialization.Serializable

/** 冷启动进入应用时默认打开的主分页。 */
enum class StartDestination {
    Home,
    Timetable,
    Services,
}

/** 打开外部网页链接的方式。 */
enum class ExternalLinkMode {
    InAppCustomTabs,
    SystemBrowser,
}

/** 访问 GitHub 更新清单与 APK 资产时的下载通道。 */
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
    val isAutoUpdateCheckEnabled: Boolean = true,
    val isUpdateBadgeEnabled: Boolean = true,
    val githubUpdateChannel: GithubUpdateChannel = GithubUpdateChannel.Official,
    val customGithubProxyUrl: String = "",
)
