package com.illustar0.teishucan.ui.component

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.platform.PlatformCapabilities
import com.illustar0.teishucan.platform.plainTextClipEntry
import com.illustar0.teishucan.platform.rememberPlatformToastPresenter
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.detail_copied
import com.illustar0.teishucan.resources.dialog_cancel
import com.illustar0.teishucan.resources.timetable_detail_copy
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.PageSlideSpec
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val log = Logger.withTag("TeishuCan.Link")

private val CopiedIndicatorDuration = 2.seconds

/** 在 [BasicComponent] 自带的 8 dp 间距外再补 6 dp，与服务页等处的带图标列表行对齐。 */
private val DetailRowIconEndPadding = 6.dp

/** 弹层顶部至少露出的遮罩高度：一个最小触控目标那么高，点得到也看得出底下还有页面。 */
private val SheetTopScrimMinHeight = 48.dp

/**
 * 让弹层内容少占 [SheetTopScrimMinHeight]，内容再长弹层顶部也会留出一截可点按关闭的遮罩。
 *
 * Miuix 弹层最高可以长到状态栏下沿，那时露出的遮罩只剩状态栏，点那里容易拉下通知栏。
 * 弹层交给内容的最大高度已经扣掉了标题栏与拖动条，所以只需再少占这一截。用在内容最外层，
 * 内部的滚动容器才会在缩小后的高度内滚动。
 */
fun Modifier.sheetContentMaxHeight(): Modifier = layout { measurable, constraints ->
    val maxHeight = if (constraints.hasBoundedHeight) {
        (constraints.maxHeight - SheetTopScrimMinHeight.roundToPx()).coerceAtLeast(constraints.minHeight)
    } else {
        constraints.maxHeight
    }
    val placeable = measurable.measure(constraints.copy(maxHeight = maxHeight))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

/** 打开 [uri]；设备上没有能处理它的应用时返回 false。 */
fun UriHandler.tryOpenUri(uri: String): Boolean = try {
    openUri(uri)
    true
} catch (_: IllegalArgumentException) {
    // 不记录链接和异常：单点登录与收银台链接里带着凭据，异常文本也会引用链接。
    log.w { "Could not open link: no app can handle it" }
    false
}

class ShownContent<T : Any>(
    val value: T?,
    /** 不再需要最后一个值时调用，例如交给弹层的 onDismissFinished。 */
    val release: () -> Unit,
)

/**
 * 让弹层或页面在 [current] 变成 null 之后还能画完离场动画。
 *
 * 弹层展示的东西（例如一次登录尝试）在用户关闭时就该结束，离场动画却在那之后才播放，还要画最后一帧。
 * 这里只为动画留住最后一个非 null 的值，直到 [ShownContent.release] 或离开组合。
 * 不能反过来等 onDismissFinished 才结束它：弹层在关闭途中被重建（例如转屏）时，这个回调根本不会来。
 */
@Composable
fun <T : Any> rememberShownContent(current: T?): ShownContent<T> {
    var last by remember { mutableStateOf<T?>(null) }
    SideEffect { if (current != null) last = current }
    return ShownContent(value = current ?: last, release = { last = null })
}

fun pageSlide(isForward: Boolean): ContentTransform {
    val direction = if (isForward) 1 else -1
    return slideInHorizontally(PageSlideSpec) { width -> direction * width } togetherWith
        slideOutHorizontally(PageSlideSpec) { width -> -direction * width }
}

@Composable
fun LoadingButton(
    text: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColorsPrimary(),
) {
    Button(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors) {
        if (isLoading) {
            InfiniteProgressIndicator(color = LocalContentColor.current)
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, style = MiuixTheme.textStyles.button)
    }
}

/** 弹层标题栏的玻璃按钮。玻璃按钮没有禁用态：[enabled] 为 false 时忽略点按、图标变灰，并向无障碍服务报告为禁用。 */
@Composable
fun SheetActionButton(
    icon: VariableSymbol,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    GlassIconButton(
        onClick = { if (enabled) onClick() },
        modifier = Modifier.semantics { if (!enabled) disabled() },
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = contentDescription,
            tint = if (enabled) {
                MiuixTheme.colorScheme.onBackground
            } else {
                MiuixTheme.colorScheme.disabledOnSecondaryVariant
            },
        )
    }
}

/**
 * [enabled] 时让返回手势执行 [onBack]，回到弹层的上一页，不关闭整个弹层。[onBack] 应与左上角返回按钮一致。
 *
 * Miuix 弹层自带的返回处理器只看弹层是否显示，手势一完成就关闭整个弹层。在弹层内容里调用本函数，
 * 它组合得比弹层的处理器晚，启用时先拿到手势；停用时手势交还弹层，照常关闭。
 * 要无条件调用，只用 [enabled] 控制开关：放进条件分支会改变组合顺序，手势可能换给别的处理器。
 * [enabled] 要包含弹层的 show：离场动画期间内容仍在组合中，不停用就会截走本该交给底下页面的返回手势。
 */
@Composable
fun SheetPageBackHandler(enabled: Boolean, onBack: () -> Unit) {
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = onBack,
    )
}

@Composable
fun DestructiveConfirmDialog(
    show: Boolean,
    title: String,
    summary: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    GlassDialog(
        show = show,
        backdrop = LocalOverlayBackdrop.current,
        title = title,
        summary = summary,
        onDismissRequest = onDismissRequest,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
        ) {
            GlassDialogButton(
                onClick = onDismissRequest,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = stringResource(Res.string.dialog_cancel), style = MiuixTheme.textStyles.button)
            }
            GlassDialogButton(
                onClick = {
                    onConfirm()
                    onDismissRequest()
                },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Destructive,
            ) {
                Text(text = confirmText, style = MiuixTheme.textStyles.button)
            }
        }
    }
}

/**
 * 带类别图标的详情行：行首图标的无障碍说明设为 [label]，长按整行复制 [copyText] 并触发 [onCopy]
 * （默认在系统未自带复制反馈的平台上弹出轻提示）。
 */
@Composable
fun DetailRow(
    icon: VariableSymbol,
    label: String,
    title: String,
    summary: String? = null,
    copyLabel: String = label,
    copyText: String = title,
    onCopy: () -> Unit = rememberCopyConfirmation(),
    endActions: @Composable (RowScope.() -> Unit)? = null,
) {
    val copy = rememberClipboardCopy(label = copyLabel, text = copyText, onCopy = onCopy)
    BasicComponent(
        modifier = Modifier.combinedClickable(
            onLongClickLabel = stringResource(Res.string.timetable_detail_copy),
            onLongClick = copy,
            onClick = {},
        ),
        title = title,
        summary = summary,
        startAction = {
            Icon(
                painter = rememberSymbolPainter(icon),
                contentDescription = label,
                modifier = Modifier.padding(end = DetailRowIconEndPadding),
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        },
        endActions = endActions,
    )
}

/**
 * 离开标签就看不懂的值（如账号、身份类型）用这一行：[label] 作标题，[value] 靠右，长按整行复制 [value]。
 * 值自己就能说明的，用 [DetailRow]。
 */
@Composable
fun LabeledDetailRow(label: String, value: String) {
    val copy = rememberClipboardCopy(label = label, text = value, onCopy = rememberCopyConfirmation())
    BasicComponent(
        modifier = Modifier.combinedClickable(
            onLongClickLabel = stringResource(Res.string.timetable_detail_copy),
            onLongClick = copy,
            onClick = {},
        ),
        title = label,
        endActions = {
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/** 地点和教室名常要拿去导航或发给同学，所以单独给一个复制按钮，复制后短暂显示对勾。 */
@Composable
fun CopyableDetailRow(
    icon: VariableSymbol,
    label: String,
    title: String,
    summary: String? = null,
    copyLabel: String = label,
    copyText: String = title,
) {
    val hapticFeedback = LocalHapticFeedback.current
    var isCopied by remember(copyText) { mutableStateOf(false) }
    val markCopied = { isCopied = true }
    val copy = rememberClipboardCopy(
        label = copyLabel,
        text = copyText,
        onCopy = markCopied,
    )

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(CopiedIndicatorDuration)
            isCopied = false
        }
    }

    DetailRow(
        icon = icon,
        label = label,
        title = title,
        summary = summary,
        copyLabel = copyLabel,
        copyText = copyText,
        onCopy = markCopied,
    ) {
        IconButton(
            onClick = {
                copy()
                hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
            },
        ) {
            Crossfade(targetState = isCopied, label = "DetailCopyIcon") { copied ->
                Icon(
                    painter = rememberSymbolPainter(if (copied) MiuixIcons.Symbol.Ok else MiuixIcons.Symbol.Copy),
                    contentDescription = stringResource(Res.string.timetable_detail_copy),
                    tint = if (copied) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantActions
                    },
                )
            }
        }
    }
}

/**
 * 复制成功后的提示。系统已经会提示时（见 [PlatformCapabilities.isSystemCopyConfirmationShown]）什么也不做，
 * 否则用 Toast 补上，免得提示两遍。不用 Snackbar：复制多在弹层里发生，而 Scaffold 把弹层画在 Snackbar 之上。
 */
@Composable
private fun rememberCopyConfirmation(): () -> Unit {
    val toast = rememberPlatformToastPresenter()
    val message = stringResource(Res.string.detail_copied)
    return remember(toast, message) {
        if (PlatformCapabilities.isSystemCopyConfirmationShown) {
            {}
        } else {
            { toast.show(message) }
        }
    }
}

@Composable
private fun rememberClipboardCopy(
    label: String,
    text: String,
    onCopy: () -> Unit,
): () -> Unit {
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    return {
        coroutineScope.launch {
            clipboard.setClipEntry(plainTextClipEntry(label, text))
            onCopy()
        }
    }
}
