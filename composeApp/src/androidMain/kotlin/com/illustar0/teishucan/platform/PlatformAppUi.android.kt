package com.illustar0.teishucan.platform

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.core.app.LocaleManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.LocaleListCompat
import com.illustar0.teishucan.di.AndroidAppGraphOwner
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.app_name
import com.illustar0.teishucan.ui.settings.AppLanguage
import java.util.Locale
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal actual fun currentPlatformAppLanguage(): AppLanguage =
    AppLanguage.fromLanguageTags(AppCompatDelegate.getApplicationLocales().toLanguageTags())

internal actual fun applyPlatformAppLanguage(language: AppLanguage) {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.languageTag))
    // Android 13 起系统会发出 LOCALE_CHANGED 广播；更早的系统只在进程内改掉语言，要自己通知提醒和小组件跟着换语言。
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        val activity = AndroidActivityHolder.activity ?: return
        val appGraph = (activity.applicationContext as AndroidAppGraphOwner).appGraph
        appGraph.applicationScope.launch {
            appGraph.classReminders.sync()
            appGraph.classWidgets.refresh()
        }
    }
}

/** 应用当前生效的语言：优先取应用内选定的语言，跟随系统时取系统语言。 */
internal fun Context.appLocale(): Locale = appLocales()[0] ?: Locale.getDefault()

/** 按应用当前生效的语言包出一层 [Context]，在界面之外取字符串和日期格式时使用。 */
internal fun Context.localizedForApp(): Context {
    val configuration = Configuration(resources.configuration)
    configuration.setLocales(appLocales().unwrap() as LocaleList)
    return createConfigurationContext(configuration)
}

private fun Context.appLocales(): LocaleListCompat {
    val chosen = if (
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && AndroidActivityHolder.activity != null
    ) {
        AppCompatDelegate.getApplicationLocales()
    } else {
        LocaleManagerCompat.getApplicationLocales(this)
    }
    return if (chosen.isEmpty) LocaleManagerCompat.getSystemLocales(this) else chosen
}

@SuppressLint("NewApi") // 外层已由 PlatformCapabilities.isWallpaperColorSupported 守卫。
@Composable
internal actual fun platformWallpaperSeedColor(): Color = colorResource(android.R.color.system_accent1_500)

@Composable
internal actual fun PlatformAppIcon(modifier: Modifier) {
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
    }
    Image(bitmap = icon, contentDescription = stringResource(Res.string.app_name), modifier = modifier)
}
