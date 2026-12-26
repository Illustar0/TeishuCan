package com.illustar0.teishucan.platform

import androidx.compose.runtime.Immutable

enum class HyperOsWidgetKind { NextClass, NextClassTime, TodayClasses, Electricity, CampusCard }

@Immutable
sealed interface HyperOsWidgetRequest {
    data object NextClass : HyperOsWidgetRequest
    data object NextClassTime : HyperOsWidgetRequest
    data object TodayClasses : HyperOsWidgetRequest
    data class Electricity(val meterId: String) : HyperOsWidgetRequest
    data object CampusCard : HyperOsWidgetRequest
}

enum class HyperOsWidgetInstallResult { Sent, PermissionRequired, Unsupported, Failed }

interface HyperOsWidgetInstaller {
    fun isLauncherSupported(): Boolean

    fun isShortcutPermissionGranted(): Boolean

    suspend fun requestInstall(request: HyperOsWidgetRequest): HyperOsWidgetInstallResult

    suspend fun openPermissionSettingsAndRetry(request: HyperOsWidgetRequest): HyperOsWidgetInstallResult?
}
