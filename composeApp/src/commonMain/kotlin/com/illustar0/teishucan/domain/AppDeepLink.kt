package com.illustar0.teishucan.domain

internal const val AppDeepLinkScheme = "teishucan"
private const val AppDeepLinkPrefix = "$AppDeepLinkScheme://"

/**
 * 供系统快捷方式、桌面小组件、日历日程与各类系统助手拉起应用页面的统一深链协议。
 *
 * 路径严格对应应用内的页面层级（例如空闲教室隶属于本科教务，电表管理隶属于设置），
 * 三端共用同一套 `teishucan://` 地址与返回栈语义。
 */
enum class AppDeepLink(
    val path: String,
    val requiresSignIn: Boolean,
) {
    Home(path = "home", requiresSignIn = false),
    CampusCardRecharge(path = "home/campus-card-recharge", requiresSignIn = true),
    Timetable(path = "timetable", requiresSignIn = true),
    Services(path = "services", requiresSignIn = true),
    UndergradEas(path = "services/undergrad-eas", requiresSignIn = true),
    AvailableClassrooms(path = "services/undergrad-eas/available-classrooms", requiresSignIn = true),
    Settings(path = "settings", requiresSignIn = false),
    Electricity(path = "settings/electricity", requiresSignIn = true);

    /** 标准跳转链接，例如 `teishucan://services/undergrad-eas/available-classrooms`。 */
    val url: String
        get() = "$AppDeepLinkPrefix$path"

    companion object {
        /** 解析 `teishucan://` 链接；忽略大小写与查询参数，未知地址返回 `null`。 */
        fun parse(urlString: String): AppDeepLink? {
            if (!urlString.startsWith(AppDeepLinkPrefix, ignoreCase = true)) return null
            val rawPath = urlString
                .substring(AppDeepLinkPrefix.length)
                .substringBefore('?')
                .substringBefore('#')
            val segments = rawPath.split('/').filter(String::isNotEmpty).map(String::lowercase)
            if (segments.isEmpty()) return null
            return when (segments[0]) {
                "home" -> parseHomePath(segments)
                "timetable" -> Timetable
                "services" -> parseServicesPath(segments)
                "settings" -> parseSettingsPath(segments)
                else -> null
            }
        }

        private fun parseHomePath(segments: List<String>): AppDeepLink? = when (segments.getOrNull(1)) {
            "campus-card-recharge" -> if (segments.size == 2) CampusCardRecharge else null
            else -> Home
        }

        private fun parseServicesPath(segments: List<String>): AppDeepLink? = when (segments.getOrNull(1)) {
            null -> Services
            "undergrad-eas" -> when (segments.getOrNull(2)) {
                null -> UndergradEas
                "available-classrooms" -> AvailableClassrooms
                else -> null
            }

            else -> null
        }

        private fun parseSettingsPath(segments: List<String>): AppDeepLink? = when (segments.getOrNull(1)) {
            null -> Settings
            "electricity" -> Electricity
            else -> null
        }
    }
}

fun StartDestination.toDeepLink(): AppDeepLink = when (this) {
    StartDestination.Home -> AppDeepLink.Home
    StartDestination.Timetable -> AppDeepLink.Timetable
    StartDestination.Services -> AppDeepLink.Services
}
