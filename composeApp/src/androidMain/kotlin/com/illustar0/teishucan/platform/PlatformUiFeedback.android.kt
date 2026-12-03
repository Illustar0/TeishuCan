package com.illustar0.teishucan.platform

import android.content.ClipData
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberPlatformToastPresenter(): ToastPresenter {
    val appContext = LocalContext.current.applicationContext
    return remember(appContext) {
        ToastPresenter { message, length ->
            val duration = when (length) {
                ToastLength.Short -> Toast.LENGTH_SHORT
                ToastLength.Long -> Toast.LENGTH_LONG
            }
            Toast.makeText(appContext, message, duration).show()
        }
    }
}

internal actual fun plainTextClipEntry(label: String, text: String): ClipEntry =
    ClipEntry(ClipData.newPlainText(label, text))
