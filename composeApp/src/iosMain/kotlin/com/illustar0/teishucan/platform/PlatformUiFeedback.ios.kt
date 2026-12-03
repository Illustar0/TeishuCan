package com.illustar0.teishucan.platform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/** 每次 [ToastPresenter.show] 都新建一个请求，内容相同的提示连续出现时也会重新计时。 */
private class ToastRequest(val message: String, val length: ToastLength)

/** 应用只有一个窗口，提示状态随进程常驻；任何页面发出的提示都由唯一的 [ToastHost] 显示。 */
private object ToastState : ToastPresenter {
    var current by mutableStateOf<ToastRequest?>(null)
    var lastShown by mutableStateOf<ToastRequest?>(null)

    override fun show(message: String, length: ToastLength) {
        val request = ToastRequest(message, length)
        current = request
        lastShown = request
    }
}

/** 与 Android `Toast.LENGTH_SHORT` / `LENGTH_LONG` 的显示时长一致。 */
private val ToastLength.duration: Duration
    get() = when (this) {
        ToastLength.Short -> 2_000.milliseconds
        ToastLength.Long -> 3_500.milliseconds
    }

private val ToastBackground = Color(0xE6323232)
private val ToastShape = RoundedCornerShape(percent = 50)
private val ToastTextStyle = TextStyle(color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)

/**
 * iOS 没有系统 Toast，由它在界面底部叠加一条短暂的提示，代替 Android 的 `Toast`。
 *
 * 新提示直接替换正在显示的那条；消失时保留最后的文字直到淡出结束。
 */
@Composable
internal fun ToastHost(content: @Composable () -> Unit) {
    val current = ToastState.current
    LaunchedEffect(current) {
        val request = current ?: return@LaunchedEffect
        delay(request.length.duration)
        ToastState.current = null
    }

    Box(Modifier.fillMaxSize()) {
        content()
        AnimatedVisibility(
            visible = current != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 32.dp, end = 32.dp, bottom = 64.dp),
        ) {
            BasicText(
                text = ToastState.lastShown?.message.orEmpty(),
                style = ToastTextStyle,
                modifier = Modifier
                    .background(ToastBackground, ToastShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
internal actual fun rememberPlatformToastPresenter(): ToastPresenter = ToastState

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun plainTextClipEntry(label: String, text: String): ClipEntry = ClipEntry.withPlainText(text)
