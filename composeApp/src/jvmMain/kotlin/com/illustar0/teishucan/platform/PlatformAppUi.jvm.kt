package com.illustar0.teishucan.platform

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.app_name
import com.illustar0.teishucan.resources.ic_launcher_foreground
import com.illustar0.teishucan.ui.settings.AppLanguage
import java.util.Locale
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 进程启动时的系统语言，改回跟随系统时用它恢复。 */
private val systemLocale: Locale = Locale.getDefault()

/** 应用内选定的界面语言，只保存在内存里，重启后恢复跟随系统。 */
private var selectedAppLanguage = AppLanguage.System

internal actual fun currentPlatformAppLanguage(): AppLanguage = selectedAppLanguage

internal actual fun applyPlatformAppLanguage(language: AppLanguage) {
    selectedAppLanguage = language
    Locale.setDefault(if (language == AppLanguage.System) systemLocale else Locale.forLanguageTag(language.languageTag))
}

@Composable
internal actual fun platformWallpaperSeedColor(): Color =
    error("Wallpaper colors are unavailable on JVM; check PlatformCapabilities.isWallpaperColorSupported first")

/** JVM 进程读不到打包后的应用图标，直接画图标的前景矢量图。 */
@Composable
internal actual fun PlatformAppIcon(modifier: Modifier) {
    Image(
        painter = painterResource(Res.drawable.ic_launcher_foreground),
        contentDescription = stringResource(Res.string.app_name),
        modifier = modifier,
    )
}
