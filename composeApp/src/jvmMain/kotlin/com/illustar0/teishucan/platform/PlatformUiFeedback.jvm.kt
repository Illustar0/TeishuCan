package com.illustar0.teishucan.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import com.illustar0.teishucan.ui.component.ToastHostPresenter
import java.awt.datatransfer.StringSelection

/** 桌面系统没有轻提示组件，提示交给宿主外层的 `ToastHost` 显示。 */
@Composable
internal actual fun rememberPlatformToastPresenter(): ToastPresenter = ToastHostPresenter

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun plainTextClipEntry(label: String, text: String): ClipEntry = ClipEntry(StringSelection(text))
