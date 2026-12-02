@file:OptIn(ExperimentalScrollBarApi::class)

package com.illustar0.teishucan.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.BuildConfig
import com.illustar0.teishucan.R
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.UpdateDownload
import com.illustar0.teishucan.domain.isHttpsUrl
import com.illustar0.teishucan.domain.isValidCustomProxyUrl
import com.illustar0.teishucan.platform.InvalidUpdateApkException
import com.illustar0.teishucan.platform.UpdateInstallResult
import com.illustar0.teishucan.platform.installUpdateApk
import com.illustar0.teishucan.platform.shareLogFile
import com.illustar0.teishucan.ui.component.FailureToasts
import com.illustar0.teishucan.ui.component.effect.BgEffectBackground
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.component.tryOpenUri
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.BlurredBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.InlineBadgeSpacing
import com.illustar0.teishucan.ui.theme.LocalIsDarkTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import java.io.File
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.NavRole
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val log = Logger.withTag("TeishuCan.Update")
private val logsLog = Logger.withTag("TeishuCan.Logs")

private const val SourceCodeUrl = "https://github.com/Illustar0/TeishuCan"
private const val LicenseUrl = "https://www.gnu.org/licenses/gpl-3.0.html"
private const val LogoSpacerKey = "logoSpacer"
private const val PercentScale = 100

/** 头部与标题栏之间的留白。 */
private val HeaderTopPadding = 92.dp

/** 头部与下方卡片之间的留白。列表滚过头部和这段留白时推进 scrollProgress。 */
private val HeaderBottomGap = 126.dp

/** 量到头部实际高度之前用的估计值，只影响第一帧的占位。 */
private val EstimatedHeaderHeight = 300.dp

private val LogoSize = 88.dp
private val LogoForegroundSize = 160.dp
private val AppIconSize = 80.dp

/** 自适应图标前景自带外圈留白，在绘制阶段放大到 [LogoForegroundSize]，避免子项 requiredSize 越界嵌套图层。 */
private val LogoForegroundScale = object : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor =
        ContentScale.Fit.computeScaleFactor(srcSize, dstSize) * (LogoForegroundSize / LogoSize)
}
private val TextureShape = RoundedCornerShape(16.dp)
private val ReleaseNotesMaxHeight = 240.dp
private const val CardBlurRadius = 60f
private const val LogoBlurRadius = 200f
private const val TitleBlurRadius = 150f

/** 头部各行开始淡出时的 scrollProgress。越靠下的越早淡出，因为列表先盖住它们。 */
private const val LogoFadeStart = 0.35f
private const val TitleFadeStart = 0.20f
private const val VersionFadeStart = 0.05f
private const val FadeOutSpan = 0.15f
private const val FadeOutShrink = 0.05f

// 以下混色取自 Miuix 示例应用的 ColorBlendToken 与关于页。
private val PuredRegularLight = listOf(
    BlendColorEntry(Color(0x340034F9), BlurBlendMode.Overlay),
    BlendColorEntry(Color(0xB3FFFFFF), BlurBlendMode.HardLight),
)
private val OverlayExtraThinDark = listOf(
    BlendColorEntry(Color(0x757A7A7A), BlurBlendMode.Luminosity),
)
private val LogoBlendLight = listOf(
    BlendColorEntry(Color(0xcc4a4a4a), BlurBlendMode.ColorBurn),
    BlendColorEntry(Color(0xff4f4f4f), BlurBlendMode.LinearLight),
    BlendColorEntry(Color(0xff1af200), BlurBlendMode.Lab),
)
private val LogoBlendDark = listOf(
    BlendColorEntry(Color(0xe6a1a1a1), BlurBlendMode.ColorDodge),
    BlendColorEntry(Color(0x4de6e6e6), BlurBlendMode.LinearLight),
    BlendColorEntry(Color(0xff1af500), BlurBlendMode.Lab),
)

@Composable
fun AboutRoute(
    appPreferences: AppPreferences,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onBack: () -> Unit,
    onOpenOpenSourceLicenses: () -> Unit,
) {
    val viewModel = hiltViewModel<AboutViewModel>()
    val updateState by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val upToDateMessage = stringResource(R.string.settings_about_update_none)
    val emptyLogsMessage = stringResource(R.string.settings_about_export_logs_empty)
    val exportChooserTitle = stringResource(R.string.settings_about_export_logs)

    LaunchedEffect(viewModel, context, upToDateMessage) {
        viewModel.upToDateNotices.collect {
            Toast.makeText(context, upToDateMessage, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(viewModel, context, emptyLogsMessage, exportChooserTitle) {
        viewModel.logExportEvents.collect { event ->
            when (event) {
                LogExportEvent.Empty -> Toast.makeText(context, emptyLogsMessage, Toast.LENGTH_SHORT).show()
                is LogExportEvent.Ready -> launchLogShare(context, event.file, exportChooserTitle)
            }
        }
    }

    FailureToasts(viewModel.failure)

    AboutPage(
        appPreferences = appPreferences,
        updateState = updateState,
        onAppPreferencesUpdate = onAppPreferencesUpdate,
        onCheckUpdate = viewModel::onUpdateClick,
        onStartDownload = viewModel::startDownload,
        onInstallApk = { apk -> launchUpdateInstall(context = context, apk = apk) },
        onDismissUpdateDialog = viewModel::dismissUpdateDialog,
        onExportLogs = viewModel::exportLogs,
        onBack = onBack,
        onOpenOpenSourceLicenses = onOpenOpenSourceLicenses,
    )
}

/** 仿照 InstallerX Revived 的关于页：动态背景上的大标题随滚动淡出，标题栏随之浮现。 */
@Composable
fun AboutPage(
    appPreferences: AppPreferences,
    updateState: AboutUpdateUiState,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onCheckUpdate: () -> Unit,
    onStartDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onExportLogs: () -> Unit,
    onBack: () -> Unit,
    onOpenOpenSourceLicenses: () -> Unit,
) {
    val lazyListState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()
    val scrollProgress by remember {
        derivedStateOf {
            if (lazyListState.firstVisibleItemIndex > 0) return@derivedStateOf 1f
            val spacer = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == LogoSpacerKey }
            if (spacer == null || spacer.size <= 0) return@derivedStateOf 0f
            (lazyListState.firstVisibleItemScrollOffset.toFloat() / spacer.size).coerceIn(0f, 1f)
        }
    }
    // 只在越过阈值时翻转，标题栏不必每帧重组。
    val isCollapsed by remember { derivedStateOf { scrollProgress == 1f } }
    val topBarBackdrop = rememberBlurBackdrop()
    var isCustomProxyDialogVisible by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BlurredBar(topBarBackdrop.takeIf { isCollapsed }) { containerColor ->
                SmallTopAppBar(
                    title = stringResource(R.string.settings_about),
                    color = if (isCollapsed) containerColor else Color.Transparent,
                    titleColor = MiuixTheme.colorScheme.onSurface.copy(alpha = scrollProgress),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = MiuixIcons.Back,
                                contentDescription = stringResource(R.string.navigate_back),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { innerPadding ->
        AboutContent(
            padding = innerPadding,
            lazyListState = lazyListState,
            scrollBehavior = scrollBehavior,
            scrollProgress = { scrollProgress },
            appPreferences = appPreferences,
            updateState = updateState,
            onAppPreferencesUpdate = onAppPreferencesUpdate,
            onCheckUpdate = onCheckUpdate,
            onOpenCustomProxyDialog = { isCustomProxyDialogVisible = true },
            onOpenOpenSourceLicenses = onOpenOpenSourceLicenses,
            onExportLogs = onExportLogs,
            modifier = Modifier.blurSource(topBarBackdrop),
        )
        UpdateReleaseDialog(
            release = updateState.dialogRelease,
            download = updateState.download,
            onStartDownload = onStartDownload,
            onInstallApk = onInstallApk,
            onDismissRequest = onDismissUpdateDialog,
        )
        CustomProxyDialog(
            show = isCustomProxyDialogVisible,
            initialUrl = appPreferences.customGithubProxyUrl,
            onSave = { url ->
                onAppPreferencesUpdate { it.copy(customGithubProxyUrl = url) }
                isCustomProxyDialogVisible = false
            },
            onDismissRequest = { isCustomProxyDialogVisible = false },
        )
    }
}

@Composable
private fun AboutContent(
    padding: PaddingValues,
    lazyListState: LazyListState,
    scrollBehavior: ScrollBehavior,
    scrollProgress: () -> Float,
    appPreferences: AppPreferences,
    updateState: AboutUpdateUiState,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenCustomProxyDialog: () -> Unit,
    onOpenOpenSourceLicenses: () -> Unit,
    onExportLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    // 只录入动态背景，供 Logo、标题与卡片透出它的颜色。
    val backdrop = rememberBlurBackdrop()
    // 被盖住的页面仍留在组合里，背景动画要自己停下。role 随转场逐帧变化，这里只在它跨过边界时重组。
    val navTransition = LocalNavTransitionScope.current
    val isCovered by remember(navTransition) { derivedStateOf { navTransition.role == NavRole.Covered } }
    var headerHeight by remember { mutableStateOf(EstimatedHeaderHeight) }
    var viewportHeight by remember { mutableStateOf(0.dp) }
    val listPadding = PaddingValues(
        start = padding.calculateStartPadding(layoutDirection),
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
    )

    BgEffectBackground(
        dynamicBackground = !isCovered,
        modifier = modifier.fillMaxSize(),
        bgModifier = Modifier.blurSource(backdrop),
        alpha = { 1f - scrollProgress() },
    ) {
        AboutHeader(
            backdrop = backdrop,
            scrollProgress = scrollProgress,
            modifier = Modifier
                .padding(
                    start = listPadding.calculateStartPadding(layoutDirection),
                    top = listPadding.calculateTopPadding() + HeaderTopPadding,
                    end = listPadding.calculateEndPadding(layoutDirection),
                )
                .onSizeChanged { size -> headerHeight = with(density) { size.height.toDp() } },
        )
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    viewportHeight = (with(density) { size.height.toDp() } - listPadding.calculateTopPadding())
                        .coerceAtLeast(0.dp)
                }
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = listPadding,
            overscrollEffect = null,
        ) {
            // 透明占位，让列表从头部下方开始，并在滚过它时推进 scrollProgress。
            item(key = LogoSpacerKey) {
                Spacer(modifier = Modifier.fillMaxWidth().height(headerHeight + HeaderTopPadding + HeaderBottomGap))
            }
            item(key = "about") {
                Column(
                    modifier = Modifier
                        .heightIn(min = viewportHeight)
                        .padding(bottom = padding.calculateBottomPadding()),
                ) {
                    SmallTitle(text = stringResource(R.string.settings_about_updates_section))
                    AboutCard(backdrop = backdrop) {
                        UpdateCheckSection(
                            appPreferences = appPreferences,
                            updateState = updateState,
                            onAppPreferencesUpdate = onAppPreferencesUpdate,
                            onCheckUpdate = onCheckUpdate,
                            onOpenCustomProxyDialog = onOpenCustomProxyDialog,
                        )
                    }
                    Spacer(modifier = Modifier.height(CardSpacing))
                    SmallTitle(text = stringResource(R.string.settings_about))
                    AboutCard(backdrop = backdrop) {
                        ArrowPreference(
                            title = stringResource(R.string.settings_about_source_code),
                            summary = stringResource(R.string.settings_about_source_code_summary),
                            onClick = { uriHandler.tryOpenUri(SourceCodeUrl) },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_about_license),
                            summary = stringResource(R.string.settings_about_license_summary),
                            onClick = { uriHandler.tryOpenUri(LicenseUrl) },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_about_open_source_licenses),
                            summary = stringResource(R.string.settings_about_open_source_licenses_summary),
                            onClick = onOpenOpenSourceLicenses,
                        )
                    }
                    Spacer(modifier = Modifier.height(CardSpacing))
                    SmallTitle(text = stringResource(R.string.settings_about_debug_section))
                    AboutCard(backdrop = backdrop) {
                        DebugLogsSection(
                            isFileLoggingEnabled = appPreferences.isFileLoggingEnabled,
                            isExportingLogs = updateState.isExportingLogs,
                            onFileLoggingChange = { isEnabled ->
                                onAppPreferencesUpdate { it.copy(isFileLoggingEnabled = isEnabled) }
                            },
                            onExportLogs = onExportLogs,
                        )
                    }
                    Spacer(modifier = Modifier.height(CardSpacing))
                }
            }
        }
        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(lazyListState),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
            trackPadding = padding,
        )
    }
}

@Composable
private fun UpdateCheckSection(
    appPreferences: AppPreferences,
    updateState: AboutUpdateUiState,
    onAppPreferencesUpdate: ((AppPreferences) -> AppPreferences) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenCustomProxyDialog: () -> Unit,
) {
    val releaseDownload = updateState.download?.takeIf { it.version == updateState.availableRelease?.version }
    val inProgress = releaseDownload as? UpdateDownload.InProgress
    val isReadyToInstall = releaseDownload is UpdateDownload.Ready
    val statusLabel = when {
        inProgress != null -> inProgress.progress?.let { "${(it * PercentScale).toInt()}%" }
            ?: stringResource(R.string.about_update_downloading)
        isReadyToInstall -> stringResource(R.string.about_update_install)
        updateState.isChecking -> stringResource(R.string.settings_about_update_checking)
        updateState.isUpdateAvailable -> stringResource(R.string.settings_about_update_available)
        else -> null
    }
    val showBadge = !updateState.isChecking && inProgress == null && updateState.isUpdateAvailable
    Column {
        ArrowPreference(
            title = stringResource(R.string.settings_about_check_update),
            enabled = !updateState.isChecking,
            endActions = {
                if (showBadge) {
                    Badge(modifier = Modifier.align(Alignment.CenterVertically))
                    if (statusLabel != null) {
                        Spacer(modifier = Modifier.width(InlineBadgeSpacing))
                    }
                }
                if (statusLabel != null) {
                    Text(
                        text = statusLabel,
                        modifier = Modifier.align(Alignment.CenterVertically),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
            },
            onClick = onCheckUpdate,
        )
        OverlayDropdownPreference(
            title = stringResource(R.string.settings_about_update_channel),
            items = GithubUpdateChannel.entries.map { stringResource(it.labelRes) },
            selectedIndex = appPreferences.githubUpdateChannel.ordinal,
            onSelectedIndexChange = { index ->
                val selected = GithubUpdateChannel.entries[index]
                onAppPreferencesUpdate { it.copy(githubUpdateChannel = selected) }
            },
        )
        if (appPreferences.githubUpdateChannel == GithubUpdateChannel.Custom) {
            ArrowPreference(
                title = stringResource(R.string.settings_about_custom_proxy),
                summary = appPreferences.customGithubProxyUrl.ifBlank {
                    stringResource(R.string.settings_about_custom_proxy_unset)
                },
                onClick = onOpenCustomProxyDialog,
            )
        }
    }
}

@Composable
private fun DebugLogsSection(
    isFileLoggingEnabled: Boolean,
    isExportingLogs: Boolean,
    onFileLoggingChange: (Boolean) -> Unit,
    onExportLogs: () -> Unit,
) {
    Column {
        SwitchPreference(
            checked = isFileLoggingEnabled,
            onCheckedChange = onFileLoggingChange,
            title = stringResource(R.string.settings_about_save_logs),
            summary = stringResource(R.string.settings_about_save_logs_summary),
        )
        AnimatedVisibility(
            visible = isFileLoggingEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            ArrowPreference(
                title = stringResource(R.string.settings_about_export_logs),
                summary = stringResource(R.string.settings_about_export_logs_summary),
                enabled = !isExportingLogs,
                onClick = onExportLogs,
            )
        }
    }
}

@Composable
private fun UpdateReleaseDialog(
    release: AppRelease?,
    download: UpdateDownload?,
    onStartDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val dialog = rememberShownContent(release)
    val shownRelease = dialog.value ?: return
    val uriHandler = LocalUriHandler.current
    val releaseDownload = download?.takeIf { it.version == shownRelease.version }
    val inProgress = releaseDownload as? UpdateDownload.InProgress
    val readyFile = (releaseDownload as? UpdateDownload.Ready)?.file
    val isDownloading = inProgress != null

    OverlayDialog(
        show = release != null,
        title = stringResource(R.string.about_update_dialog_title, shownRelease.displayTag),
        onDismissRequest = onDismissRequest,
        onDismissFinished = dialog.release,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(
                visible = !isDownloading,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                if (shownRelease.notes.isBlank()) {
                    Text(
                        text = stringResource(R.string.about_update_no_notes),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    ReleaseNotes(
                        notes = shownRelease.notes,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = ReleaseNotesMaxHeight)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
            AnimatedVisibility(
                visible = isDownloading,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val progress = inProgress?.progress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
            val canDownloadInApp = shownRelease.asset != null || readyFile != null
            if (!canDownloadInApp) {
                Text(
                    text = stringResource(R.string.about_update_apk_unavailable),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            val primaryLabel = when {
                inProgress != null -> inProgress.progress?.let { "${(it * PercentScale).toInt()}%" }
                    ?: stringResource(R.string.about_update_downloading)
                readyFile != null -> stringResource(R.string.about_update_install)
                else -> stringResource(R.string.about_update_download)
            }
            val hasReleaseUrl = isHttpsUrl(shownRelease.releaseUrl)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
            ) {
                if (hasReleaseUrl && !isDownloading) {
                    TextButton(
                        text = stringResource(R.string.about_update_open_release),
                        onClick = { uriHandler.tryOpenUri(shownRelease.releaseUrl) },
                        modifier = Modifier.weight(1f),
                        colors = if (canDownloadInApp) {
                            ButtonDefaults.textButtonColors()
                        } else {
                            ButtonDefaults.textButtonColorsPrimary()
                        },
                    )
                }
                if (canDownloadInApp) {
                    TextButton(
                        text = primaryLabel,
                        onClick = {
                            if (readyFile != null) {
                                onInstallApk(readyFile)
                            } else {
                                onStartDownload()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isDownloading,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                } else if (!hasReleaseUrl) {
                    TextButton(
                        text = stringResource(R.string.settings_about_open_source_licenses_close),
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomProxyDialog(
    show: Boolean,
    initialUrl: String,
    onSave: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val inputState = rememberTextFieldState(initialText = initialUrl)
    var hasValidationError by remember { mutableStateOf(false) }

    LaunchedEffect(show, initialUrl) {
        if (show) {
            inputState.edit { replace(0, length, initialUrl) }
            hasValidationError = false
        }
    }

    OverlayDialog(
        show = show,
        title = stringResource(R.string.settings_about_custom_proxy),
        onDismissRequest = onDismissRequest,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextField(
                state = inputState,
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.settings_about_custom_proxy_placeholder),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            if (hasValidationError) {
                Text(
                    text = stringResource(R.string.settings_about_custom_proxy_invalid),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
            ) {
                TextButton(
                    text = stringResource(R.string.dialog_cancel),
                    onClick = onDismissRequest,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.settings_about_custom_proxy_save),
                    onClick = {
                        val trimmed = inputState.text.toString().trim()
                        if (trimmed.isEmpty() || isValidCustomProxyUrl(trimmed)) {
                            onSave(trimmed)
                        } else {
                            hasValidationError = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

private fun launchUpdateInstall(
    context: Context,
    apk: File,
) {
    try {
        when (installUpdateApk(context, apk)) {
            UpdateInstallResult.PermissionRequired -> Toast.makeText(
                context,
                context.getString(R.string.about_update_install_permission),
                Toast.LENGTH_LONG,
            ).show()

            UpdateInstallResult.InstallerOpened -> Unit
        }
    } catch (cause: InvalidUpdateApkException) {
        log.w(cause) { "Rejected invalid update APK ${apk.name}: $cause" }
        Toast.makeText(
            context,
            context.getString(R.string.about_update_verification_failed),
            Toast.LENGTH_LONG,
        ).show()
    } catch (cause: Exception) {
        log.e(cause) { "Could not open system installer for ${apk.name}: $cause" }
        Toast.makeText(
            context,
            context.getString(R.string.about_update_install_failed),
            Toast.LENGTH_LONG,
        ).show()
    }
}

private fun launchLogShare(
    context: Context,
    logFile: File,
    chooserTitle: String,
) {
    try {
        shareLogFile(context = context, logFile = logFile, chooserTitle = chooserTitle)
    } catch (cause: Exception) {
        logsLog.e(cause) { "Could not share log file ${logFile.name}: $cause" }
        Toast.makeText(
            context,
            context.getString(R.string.settings_about_export_logs_failed),
            Toast.LENGTH_LONG,
        ).show()
    }
}

@Composable
private fun AboutHeader(
    backdrop: LayerBackdrop?,
    scrollProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val logoBlend = if (LocalIsDarkTheme.current) LogoBlendDark else LogoBlendLight

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (backdrop != null) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                contentScale = LogoForegroundScale,
                modifier = Modifier
                    .size(LogoSize)
                    .fadeOutOnScroll(scrollProgress, start = LogoFadeStart)
                    .textureBlur(
                        backdrop = backdrop,
                        shape = TextureShape,
                        blurRadius = LogoBlurRadius,
                        colors = BlurDefaults.blurColors(blendColors = logoBlend),
                        contentBlendMode = BlendMode.DstIn,
                    ),
            )
        } else {
            AppIcon(
                modifier = Modifier
                    .size(LogoSize)
                    .fadeOutOnScroll(scrollProgress, start = LogoFadeStart)
                    .padding((LogoSize - AppIconSize) / 2),
            )
        }
        Text(
            text = stringResource(R.string.app_name),
            modifier = Modifier
                .padding(top = 12.dp, bottom = 5.dp)
                .fadeOutOnScroll(scrollProgress, start = TitleFadeStart)
                .then(
                    if (backdrop != null) {
                        Modifier.textureBlur(
                            backdrop = backdrop,
                            shape = TextureShape,
                            blurRadius = TitleBlurRadius,
                            colors = BlurDefaults.blurColors(blendColors = logoBlend),
                            contentBlendMode = BlendMode.DstIn,
                        )
                    } else {
                        Modifier
                    },
                ),
            fontWeight = FontWeight.Bold,
            style = MiuixTheme.textStyles.title1,
        )
        Text(
            text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            modifier = Modifier
                .fillMaxWidth()
                .fadeOutOnScroll(scrollProgress, start = VersionFadeStart),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            style = MiuixTheme.textStyles.body2,
        )
    }
}

private fun Modifier.fadeOutOnScroll(scrollProgress: () -> Float, start: Float): Modifier = graphicsLayer {
    val progress = ((scrollProgress() - start) / FadeOutSpan).coerceIn(0f, 1f)
    alpha = 1f - progress
    scaleX = 1f - progress * FadeOutShrink
    scaleY = 1f - progress * FadeOutShrink
}

/** 模糊关闭或不受支持时，Logo 退回系统裁切后的应用图标。 */
@Composable
private fun AppIcon(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
    }
    Image(bitmap = icon, contentDescription = stringResource(R.string.app_name), modifier = modifier)
}

@Composable
private fun AboutCard(backdrop: LayerBackdrop?, content: @Composable () -> Unit) {
    val blendColors = if (LocalIsDarkTheme.current) OverlayExtraThinDark else PuredRegularLight
    Card(
        modifier = Modifier
            .padding(horizontal = CardSpacing)
            .then(
                if (backdrop != null) {
                    Modifier.textureBlur(
                        backdrop = backdrop,
                        shape = TextureShape,
                        blurRadius = CardBlurRadius,
                        colors = BlurDefaults.blurColors(blendColors = blendColors),
                    )
                } else {
                    Modifier
                },
            ),
        colors = CardDefaults.defaultColors(
            color = if (backdrop != null) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer,
            contentColor = Color.Transparent,
        ),
    ) {
        content()
    }
}

@get:StringRes
private val GithubUpdateChannel.labelRes: Int
    get() = when (this) {
        GithubUpdateChannel.Official -> R.string.update_channel_official
        GithubUpdateChannel.Proxy7ed -> R.string.update_channel_proxy_7ed
        GithubUpdateChannel.Custom -> R.string.update_channel_custom
    }
