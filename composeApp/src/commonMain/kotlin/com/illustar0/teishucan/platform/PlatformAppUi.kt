package com.illustar0.teishucan.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.illustar0.teishucan.ui.settings.AppLanguage

internal fun currentPlatformAppBuildInfo(): AppBuildInfo = AppBuildInfo(
    versionName = GeneratedAppBuildInfo.VERSION_NAME,
    versionCode = GeneratedAppBuildInfo.VERSION_CODE,
)

internal expect fun currentPlatformAppLanguage(): AppLanguage

internal expect fun applyPlatformAppLanguage(language: AppLanguage)

@Composable
internal expect fun platformWallpaperSeedColor(): Color

@Composable
internal expect fun PlatformAppIcon(modifier: Modifier = Modifier)
