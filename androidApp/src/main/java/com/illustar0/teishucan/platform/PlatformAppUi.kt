package com.illustar0.teishucan.platform

import android.annotation.SuppressLint
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.LocaleListCompat
import com.illustar0.teishucan.BuildConfig
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.app_name
import com.illustar0.teishucan.ui.settings.AppLanguage
import org.jetbrains.compose.resources.stringResource

internal fun currentPlatformAppBuildInfo(): AppBuildInfo = AppBuildInfo(
    versionName = BuildConfig.VERSION_NAME,
    versionCode = BuildConfig.VERSION_CODE,
)

internal fun currentPlatformAppLanguage(): AppLanguage =
    AppLanguage.fromLanguageTags(AppCompatDelegate.getApplicationLocales().toLanguageTags())

internal fun applyPlatformAppLanguage(language: AppLanguage) {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.languageTag))
}

@SuppressLint("NewApi") // 外层已由 PlatformCapabilities.isWallpaperColorSupported 守卫。
@Composable
internal fun platformWallpaperSeedColor(): Color = colorResource(android.R.color.system_accent1_500)

@Composable
internal fun PlatformAppIcon(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
    }
    Image(bitmap = icon, contentDescription = stringResource(Res.string.app_name), modifier = modifier)
}
