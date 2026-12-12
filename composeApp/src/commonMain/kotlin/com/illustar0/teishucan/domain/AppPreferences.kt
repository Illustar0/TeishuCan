package com.illustar0.teishucan.domain

import kotlinx.serialization.Serializable

/** 冷启动进入应用时默认打开的主分页。 */
enum class StartDestination {
    Home,
    Timetable,
    Services;

    companion object {
        /** 解析指向主分页的 `teishucan://<page>` 链接，二级页面或无法识别的地址返回 `null`。 */
        fun fromUrl(urlString: String): StartDestination? = when (AppDeepLink.parse(urlString)) {
            AppDeepLink.Home -> Home
            AppDeepLink.Timetable -> Timetable
            AppDeepLink.Services -> Services
            else -> null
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
    val privacyMask: PrivacyMask = PrivacyMask.None,
    val isAvatarMasked: Boolean = true,
    val isTimetableRandomized: Boolean = false,
    val timetableRandomSeed: Long = 0L,
)

/** 当前生效的课表随机化配置；未开启隐私保护或未勾选随机化课表时为 `null`。 */
val AppPreferences.effectiveTimetableDisguise: TimetableDisguise?
    get() = if (privacyMask.isEnabled && isTimetableRandomized) {
        TimetableDisguise(mask = privacyMask, seed = timetableRandomSeed)
    } else {
        null
    }

val AppPreferences.classroomBuildingLayout: ClassroomBuildingLayout
    get() = ClassroomBuildingLayout(
        orderedIds = classroomBuildingOrder,
        hiddenIds = hiddenClassroomBuildingIds,
    )

fun AppPreferences.withClassroomBuildingLayout(layout: ClassroomBuildingLayout): AppPreferences = copy(
    classroomBuildingOrder = layout.orderedIds,
    hiddenClassroomBuildingIds = layout.hiddenIds,
)
