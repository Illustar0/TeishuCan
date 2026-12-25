package com.illustar0.teishucan.platform

enum class HyperOsWidgetKind { NextClass, NextClassTime, TodayClasses }

enum class HyperOsWidgetInstallResult { Sent, PermissionRequired, Unsupported, Failed }

interface HyperOsWidgetInstaller {
    fun isLauncherSupported(): Boolean

    fun isShortcutPermissionGranted(): Boolean

    fun requestInstall(kind: HyperOsWidgetKind): HyperOsWidgetInstallResult

    suspend fun openPermissionSettingsAndRetry(kind: HyperOsWidgetKind): HyperOsWidgetInstallResult?
}
