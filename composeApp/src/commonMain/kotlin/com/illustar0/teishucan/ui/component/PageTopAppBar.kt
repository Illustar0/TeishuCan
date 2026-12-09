package com.illustar0.teishucan.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.refresh
import com.illustar0.teishucan.ui.theme.TopBarActionSpacing
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 页面旁玻璃侧栏的状态，不在玻璃侧栏旁时为 `null`。
 *
 * 侧栏折叠后成为顶部居中的胶囊，盖住顶栏标题的位置，所以 [PageTopAppBar] 在侧栏旁只用紧凑标题，
 * 并随侧栏折叠隐去标题。
 */
val LocalGlassNavigationRailState = staticCompositionLocalOf<GlassNavigationRailState?> { null }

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
    contentModifier: Modifier = Modifier,
    subtitle: String = "",
    navigationIcon: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    val railState = LocalGlassNavigationRailState.current
    val titleAlpha: () -> Float = remember(railState) {
        if (railState == null) {
            { 1f }
        } else {
            { railState.progress }
        }
    }
    val isRailCollapsed = railState != null && !railState.expanded && railState.collapsedWidth > 0.dp
    GlassTopAppBar(
        title = title,
        modifier = modifier,
        contentModifier = contentModifier,
        expandable = railState == null,
        progressiveBlur = backdrop != null,
        backdrop = backdrop,
        subtitle = subtitle,
        scrollBehavior = scrollBehavior,
        titleAlpha = titleAlpha,
        centerObstructionStart = if (isRailCollapsed) railState.collapsedStart else Dp.Unspecified,
        navigationIcon = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TopBarActionSpacing),
                verticalAlignment = Alignment.CenterVertically,
                content = navigationIcon,
            )
        },
        actions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TopBarActionSpacing),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        },
        bottomContent = bottomContent,
    )
}

/** 玻璃顶栏里的刷新按钮；玻璃按钮没有禁用态，刷新期间忽略点按并置灰，同时向无障碍服务报告为禁用。 */
@Composable
fun TopBarRefreshButton(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassIconButton(
        onClick = { if (!isRefreshing) onRefresh() },
        modifier = modifier.semantics { if (isRefreshing) disabled() },
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
            contentDescription = stringResource(Res.string.refresh),
            tint = if (isRefreshing) {
                MiuixTheme.colorScheme.disabledOnSecondaryVariant
            } else {
                MiuixTheme.colorScheme.onBackground
            },
        )
    }
}
