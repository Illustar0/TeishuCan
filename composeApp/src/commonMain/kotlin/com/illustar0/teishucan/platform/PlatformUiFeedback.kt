package com.illustar0.teishucan.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ClipEntry

enum class ToastLength {
    Short,
    Long,
}

fun interface ToastPresenter {
    fun show(message: String, length: ToastLength)

    fun show(message: String) = show(message, ToastLength.Short)
}

@Composable
internal expect fun rememberPlatformToastPresenter(): ToastPresenter

internal expect fun plainTextClipEntry(label: String, text: String): ClipEntry
