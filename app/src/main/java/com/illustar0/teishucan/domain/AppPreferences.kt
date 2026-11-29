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

@Serializable
data class AppPreferences(
    val startDestination: StartDestination = StartDestination.Home,
    val externalLinkMode: ExternalLinkMode = ExternalLinkMode.InAppCustomTabs,
    val isDiagnosticsEnabled: Boolean = true,
    val lastClassroomCampusId: Long? = null,
)
