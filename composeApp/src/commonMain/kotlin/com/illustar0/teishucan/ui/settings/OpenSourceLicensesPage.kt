package com.illustar0.teishucan.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.di.OpenSourceLibrariesJsonLoader
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.navigate_back
import com.illustar0.teishucan.resources.settings_about_open_source_licenses
import com.illustar0.teishucan.resources.settings_about_open_source_licenses_close
import com.illustar0.teishucan.resources.settings_about_open_source_licenses_license
import com.illustar0.teishucan.resources.settings_about_open_source_licenses_no_text
import com.illustar0.teishucan.resources.settings_about_open_source_licenses_website
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.component.rememberShownContent
import com.illustar0.teishucan.ui.theme.ActionButtonSpacing
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalOverlayBackdrop
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val LicenseChipAlpha = 0.2f

private val LicenseTextMaxHeight = 420.dp

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class OpenSourceLicensesViewModel(
    loader: OpenSourceLibrariesJsonLoader,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    val libraries: StateFlow<List<Library>> = flow {
        emit(Libs.Builder().withJson(loader.load()).build().libraries)
    }.flowOn(ioDispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}

@Composable
fun OpenSourceLicensesRoute(onBack: () -> Unit) {
    val viewModel = metroViewModel<OpenSourceLicensesViewModel>()
    val libraries by viewModel.libraries.collectAsStateWithLifecycle()
    OpenSourceLicensesPage(libraries = libraries, onBack = onBack)
}

@Composable
fun OpenSourceLicensesPage(libraries: List<Library>, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()
    var selectedLibrary by remember { mutableStateOf<Library?>(null) }

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(Res.string.settings_about_open_source_licenses),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                            contentDescription = stringResource(Res.string.navigate_back),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .blurSource(backdrop)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 16.dp,
                bottom = innerPadding.calculateBottomPadding(),
            ),
            overscrollEffect = null,
        ) {
            items(libraries, key = { it.uniqueId }) { library ->
                LibraryCard(
                    library = library,
                    onClick = { selectedLibrary = library },
                )
            }
        }
        val dialog = rememberShownContent(selectedLibrary)
        dialog.value?.let { library ->
            LicenseDialog(
                library = library,
                show = selectedLibrary != null,
                onDismissRequest = { selectedLibrary = null },
                onDismissFinished = dialog.release,
            )
        }
    }
}

@Composable
private fun LibraryCard(library: Library, onClick: () -> Unit) {
    Card(
        modifier = Modifier.padding(start = CardSpacing, end = CardSpacing, bottom = CardSpacing),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = library.name,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 5.dp),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    style = MiuixTheme.textStyles.title2,
                )
                library.artifactVersion?.let { version ->
                    Text(
                        text = version,
                        color = MiuixTheme.colorScheme.secondary,
                        style = MiuixTheme.textStyles.headline1,
                    )
                }
            }
            if (library.author.isNotEmpty()) {
                Text(
                    text = library.author,
                    modifier = Modifier.padding(top = 8.dp),
                    color = MiuixTheme.colorScheme.onSurface,
                    style = MiuixTheme.textStyles.body1,
                )
            }
            FlowRow(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                library.licenses.forEach { license -> LicenseChip(name = license.name) }
            }
        }
    }
}

@Composable
private fun LicenseChip(name: String) {
    Card(
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primaryContainer.copy(alpha = LicenseChipAlpha),
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
    ) {
        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(
                text = name,
                color = MiuixTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
    }
}

@Composable
private fun LicenseDialog(
    library: Library,
    show: Boolean,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    GlassDialog(
        show = show,
        backdrop = LocalOverlayBackdrop.current,
        title = library.name,
        summary = stringResource(
            Res.string.settings_about_open_source_licenses_license,
            library.licenses.joinToString { it.name },
        ),
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
    ) {
        val dismiss = LocalDismissState.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = LicenseTextMaxHeight),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .scrollEndHaptic()
                    .overScrollVertical(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                overscrollEffect = null,
            ) {
                items(library.licenses.toList(), key = { it.hash }) { license ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = license.name,
                                modifier = license.url?.let { url ->
                                    Modifier.clickable { uriHandler.openUri(url) }
                                } ?: Modifier,
                                color = MiuixTheme.colorScheme.primary,
                                style = MiuixTheme.textStyles.title4,
                            )
                            Text(
                                text = license.licenseContent
                                    ?: stringResource(Res.string.settings_about_open_source_licenses_no_text),
                                modifier = Modifier.padding(top = 8.dp),
                                color = MiuixTheme.colorScheme.onSurfaceContainer,
                                style = MiuixTheme.textStyles.body2,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
            ) {
                library.website?.takeIf { it.isNotBlank() }?.let { website ->
                    GlassDialogButton(
                        onClick = { uriHandler.openUri(website) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(Res.string.settings_about_open_source_licenses_website),
                            style = MiuixTheme.textStyles.button,
                        )
                    }
                }
                GlassDialogButton(
                    onClick = { dismiss?.invoke() },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(
                        text = stringResource(Res.string.settings_about_open_source_licenses_close),
                        style = MiuixTheme.textStyles.button,
                    )
                }
            }
        }
    }
}

private val Library.author: String
    get() = developers.mapNotNull { it.name }.joinToString().ifEmpty { organization?.name.orEmpty() }
