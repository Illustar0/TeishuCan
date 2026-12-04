package com.illustar0.teishucan.ui.component

import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.search_cancel
import com.illustar0.teishucan.resources.search_clear
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SearchBarDefaults
import top.yukonga.miuix.kmp.basic.SearchClearButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** [SearchClearButton] 把清除图形固定画成 20 dp，搜索图标取相同大小。 */
private val IconGlyphSize = 20.dp
private val IconOuterPadding = 16.dp
private val IconInnerPadding = 8.dp

/**
 * [SearchClearButton] 在传入的 modifier 之后才接 clickable，用 padding 留白会落到可点区域之外，
 * 所以只给尺寸、让图形居中：两侧各留 [IconOuterPadding]，整块高度与输入框一致。
 */
private val ClearButtonSize = DpSize(
    width = IconOuterPadding + IconGlyphSize + IconOuterPadding,
    height = SearchBarDefaults.InputFieldMinHeight,
)

private val CancelStartPadding = 4.dp
private val CancelEndPadding = 16.dp
private val CancelVerticalPadding = 8.dp

/** 搜索输入框的首部图标。 */
@Composable
internal fun SearchLeadingIcon() {
    Icon(
        painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
        contentDescription = null,
        modifier = Modifier
            .padding(start = IconOuterPadding, end = IconInnerPadding)
            .size(IconGlyphSize),
        tint = MiuixTheme.colorScheme.onSurfaceContainerHigh,
    )
}

/** 搜索输入框的尾部清除按钮，[isVisible] 变化时缩放淡入淡出。 */
@Composable
internal fun SearchClearAction(isVisible: Boolean, onClear: () -> Unit) {
    CapturedAnimatedVisibility(
        visible = isVisible,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
    ) {
        SearchClearButton(
            onClick = onClear,
            modifier = Modifier.size(ClearButtonSize),
            contentDescription = stringResource(Res.string.search_clear),
        )
    }
}

/**
 * 搜索栏展开后输入框外侧的“取消”。
 *
 * [startPadding] 与 [endPadding] 是文字到输入框、到外侧边缘的留白，默认值配合输入框外已有 12 dp 边距、
 * 右侧紧贴屏幕边缘的页面级搜索栏。输入框胶囊下方另有 [capsuleBottomPadding] 留白时，
 * 文字随之上移以与胶囊居中对齐，点按区域仍覆盖这段留白。
 */
@Composable
internal fun SearchCancelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    startPadding: Dp = CancelStartPadding,
    endPadding: Dp = CancelEndPadding,
    capsuleBottomPadding: Dp = 0.dp,
) {
    Text(
        text = stringResource(Res.string.search_cancel),
        modifier = modifier
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                start = startPadding,
                top = CancelVerticalPadding,
                end = endPadding,
                bottom = capsuleBottomPadding + CancelVerticalPadding,
            ),
        color = MiuixTheme.colorScheme.primary,
        fontSize = SearchBarDefaults.InputFieldFontSize,
        fontWeight = FontWeight.Bold,
    )
}
