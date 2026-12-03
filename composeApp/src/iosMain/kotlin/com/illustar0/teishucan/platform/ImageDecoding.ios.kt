package com.illustar0.teishucan.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

internal actual fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap? = try {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
} catch (_: IllegalArgumentException) {
    // Skia 以 IllegalArgumentException 报告无法识别的图片数据，与 Android 解码失败返回 null 对齐。
    null
}
