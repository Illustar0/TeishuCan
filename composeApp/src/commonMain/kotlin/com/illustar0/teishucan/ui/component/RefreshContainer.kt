package com.illustar0.teishucan.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.refresh_done
import com.illustar0.teishucan.resources.refresh_pull
import com.illustar0.teishucan.resources.refresh_release
import com.illustar0.teishucan.resources.refresh_running
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.ScrollBehavior

@Composable
fun RefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    scrollBehavior: ScrollBehavior,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        contentPadding = contentPadding,
        topAppBarScrollBehavior = scrollBehavior,
        refreshTexts = listOf(
            stringResource(Res.string.refresh_pull),
            stringResource(Res.string.refresh_release),
            stringResource(Res.string.refresh_running),
            stringResource(Res.string.refresh_done),
        ),
        content = content,
    )
}
