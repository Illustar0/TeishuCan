package com.illustar0.teishucan.ui.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar

/**
 * 页面的玻璃顶栏，[backdrop] 是页面内容的采样层。
 *
 * 有采样层时背景带渐进模糊后方内容，按钮也采样它；为 `null`（关闭模糊或不支持着色器）时背景带是实色渐变，
 * 按钮用回退填色。[navigationIcon] 与 [actions] 里的按钮用 [GlassIconButton]。
 */
@Composable
fun PageTopAppBar(
    title: String,
    backdrop: LayerBackdrop?,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    GlassTopAppBar(
        title = title,
        modifier = modifier,
        progressiveBlur = backdrop != null,
        backdrop = backdrop,
        subtitle = subtitle,
        scrollBehavior = scrollBehavior,
        navigationIcon = navigationIcon,
        actions = actions,
        bottomContent = bottomContent,
    )
}
