package com.illustar0.teishucan.platform

import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap

/** 解码图片数据，数据损坏或格式无法识别时返回 null。 */
internal fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = try {
    bytes.decodeToImageBitmap()
} catch (_: IllegalArgumentException) {
    // iOS 和桌面端用 Skia 的 Image.makeFromEncoded 解码，遇到坏数据时抛出 IllegalArgumentException。
    null
} catch (_: NullPointerException) {
    // Android 的 BitmapFactory 遇到坏数据返回 null，Compose 资源库随后对它调用 asImageBitmap()，抛出空指针异常。
    null
}
