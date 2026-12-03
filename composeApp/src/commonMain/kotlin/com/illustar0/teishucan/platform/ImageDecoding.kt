package com.illustar0.teishucan.platform

import androidx.compose.ui.graphics.ImageBitmap

internal expect fun decodeImageBitmapOrNull(bytes: ByteArray): ImageBitmap?
