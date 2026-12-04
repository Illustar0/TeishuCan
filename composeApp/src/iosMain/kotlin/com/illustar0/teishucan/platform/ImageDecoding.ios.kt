package com.illustar0.teishucan.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

internal actual fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = try {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
} catch (_: IllegalArgumentException) {
    // Skia 的 Image.makeFromEncoded 遇到损坏或无法识别的图片数据时抛出 IllegalArgumentException。
    null
}
