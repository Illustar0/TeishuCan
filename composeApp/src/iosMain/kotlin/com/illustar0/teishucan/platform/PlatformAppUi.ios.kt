package com.illustar0.teishucan.platform

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.app_name
import com.illustar0.teishucan.ui.settings.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.stringResource
import platform.Foundation.NSBundle
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation

/** 系统“设置 › 本应用 › 语言”与应用内切换写的是同一个键，二者始终一致。 */
private const val AppleLanguagesKey = "AppleLanguages"

/** 主屏幕图标的圆角比例，近似 iOS 的连续圆角遮罩。 */
private const val AppIconCornerPercent = 22

private val mutableSelectedAppLanguage = MutableStateFlow(readSelectedAppLanguage())

/**
 * 应用内选定的界面语言。
 *
 * Compose 在 iOS 上从 `NSLocale.preferredLanguages` 读当前语言，改写 [AppleLanguagesKey] 后它立即跟着变；
 * 宿主界面与后台任务共同订阅它，切换语言后已组合的界面和后台输出随之更新。
 */
internal val selectedAppLanguage: StateFlow<AppLanguage> = mutableSelectedAppLanguage.asStateFlow()

/** 只看本应用自己的偏好域：全局域里的 AppleLanguages 是系统语言列表，不代表用户为本应用选过语言。 */
private fun readSelectedAppLanguage(): AppLanguage {
    val bundleId = NSBundle.mainBundle.bundleIdentifier ?: return AppLanguage.System
    val appDomain = NSUserDefaults.standardUserDefaults.persistentDomainForName(bundleId)
    val languages = appDomain?.get(AppleLanguagesKey) as? List<*> ?: return AppLanguage.System
    return AppLanguage.fromLanguageTags(languages.joinToString(","))
}

internal actual fun currentPlatformAppLanguage(): AppLanguage = selectedAppLanguage.value

internal actual fun applyPlatformAppLanguage(language: AppLanguage) {
    val defaults = NSUserDefaults.standardUserDefaults
    if (language == AppLanguage.System) {
        defaults.removeObjectForKey(AppleLanguagesKey)
    } else {
        defaults.setObject(listOf(language.languageTag), AppleLanguagesKey)
    }
    mutableSelectedAppLanguage.value = language
}

@Composable
internal actual fun platformWallpaperSeedColor(): Color =
    error("Wallpaper colors are unavailable on iOS; check PlatformCapabilities.isWallpaperColorSupported first")

@Composable
internal actual fun PlatformAppIcon(modifier: Modifier) {
    val icon = remember { loadBundleAppIcon() } ?: return
    Image(
        bitmap = icon,
        contentDescription = stringResource(Res.string.app_name),
        modifier = modifier.clip(RoundedCornerShape(percent = AppIconCornerPercent)),
    )
}

/** 资源目录里的 AppIcon 不能按名字直接加载，要从 Info.plist 记录的图标文件名里取最大的那张。 */
private fun loadBundleAppIcon(): ImageBitmap? {
    val icons = NSBundle.mainBundle.infoDictionary?.get("CFBundleIcons") as? Map<*, *>
    val primaryIcon = icons?.get("CFBundlePrimaryIcon") as? Map<*, *>
    val iconName = (primaryIcon?.get("CFBundleIconFiles") as? List<*>)?.lastOrNull() as? String ?: return null
    val image = UIImage.imageNamed(iconName) ?: return null
    val png = UIImagePNGRepresentation(image) ?: return null
    return decodeImageBitmapOrNull(png.toByteArray())
}
