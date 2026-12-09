package com.illustar0.teishucan.ui.services

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.CampusService
import com.illustar0.teishucan.domain.ThemeSettings
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.destination_services
import com.illustar0.teishucan.resources.services_search_empty
import com.illustar0.teishucan.resources.services_search_placeholder
import com.illustar0.teishucan.ui.component.LocalGlassNavigationRailState
import com.illustar0.teishucan.ui.component.PageTopAppBar
import com.illustar0.teishucan.ui.theme.CardSpacing
import com.illustar0.teishucan.ui.theme.LocalIsBlurEnabled
import com.illustar0.teishucan.ui.theme.TeishuCanTheme
import com.illustar0.teishucan.ui.theme.blurSource
import com.illustar0.teishucan.ui.theme.rememberBlurBackdrop
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.glass.rememberGlassSearchBarAlpha
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val SearchResultsTopPadding = 6.dp
private val CollapsedRailSearchGap = 4.dp

private val ServiceGroups = ServiceGroup.entries.filterNot(ServiceGroup::isUndergradEas)

@Composable
fun ServicesPage(
    openingService: CampusService?,
    onOpen: (ServiceTarget) -> Unit,
    bottomPadding: Dp,
    onSearchActiveChange: (Boolean) -> Unit = {},
) {
    val scrollBehavior = MiuixScrollBehavior()
    val isBlurEnabled = LocalIsBlurEnabled.current
    val backdrop = rememberBlurBackdrop()
    val railState = LocalGlassNavigationRailState.current
    val focusManager = LocalFocusManager.current
    val searchPlaceholder = stringResource(Res.string.services_search_placeholder)
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val searchBarAlpha = rememberGlassSearchBarAlpha(isSearchExpanded)
    val searchListState = rememberLazyListState()
    val searchTopPadding: () -> Dp = remember(railState) {
        if (railState == null) {
            { 0.dp }
        } else {
            {
                (
                    GlassNavigationRailDefaults.CollapsedTop +
                        GlassNavigationRailDefaults.CollapsedHeight +
                        CollapsedRailSearchGap
                    ) * (1f - railState.progress)
            }
        }
    }
    val currentOnSearchActiveChange by rememberUpdatedState(onSearchActiveChange)

    LaunchedEffect(isSearchExpanded) {
        currentOnSearchActiveChange(isSearchExpanded)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnSearchActiveChange(false) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .graphicsLayer { alpha = searchBarAlpha.value }
                .then(if (isSearchExpanded) Modifier.clearAndSetSemantics {} else Modifier),
            topBar = {
                PageTopAppBar(
                    title = stringResource(Res.string.destination_services),
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    contentModifier = Modifier.glassSearchBarTransition(
                        expanded = isSearchExpanded,
                        blurEnabled = isBlurEnabled,
                    ) { 1f },
                    actions = {
                        GlassIconButton(onClick = { isSearchExpanded = true }) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                contentDescription = searchPlaceholder,
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    },
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .blurSource(backdrop)
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = bottomPadding + CardSpacing,
                ),
                overscrollEffect = null,
            ) {
                items(ServiceGroups, key = { it.titleRes.key }) { group ->
                    ServiceGroupSection(
                        group = group,
                        openingService = openingService,
                        onOpen = onOpen,
                    )
                }
            }
        }

        val searchBarSpace = GlassSearchOverlayDefaults.BarHeight + GlassSearchOverlayDefaults.VerticalPadding * 2
        GlassSearchOverlay(
            expanded = isSearchExpanded,
            onDismissRequest = { isSearchExpanded = false },
            scrollMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding + SearchResultsTopPadding,
            label = searchPlaceholder,
            scrollOffset = {
                when {
                    searchListState.layoutInfo.totalItemsCount == 0 -> 0f
                    searchListState.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
                    else -> searchListState.firstVisibleItemScrollOffset.toFloat()
                }
            },
            searchTopPadding = searchTopPadding,
            blurEnabled = isBlurEnabled,
        ) { query ->
            LaunchedEffect(query) {
                if (searchListState.firstVisibleItemIndex != 0 || searchListState.firstVisibleItemScrollOffset != 0) {
                    searchListState.scrollToItem(0)
                }
            }
            if (query.isNotBlank()) {
                val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                    searchTopPadding() +
                    searchBarSpace
                ServiceSearchResults(
                    entries = matchingServiceEntries(query),
                    openingService = openingService,
                    listState = searchListState,
                    topPadding = topInset,
                    bottomPadding = bottomPadding,
                    onOpen = { target ->
                        focusManager.clearFocus()
                        onOpen(target)
                    },
                )
            }
        }
    }
}

@Composable
private fun ServiceSearchResults(
    entries: List<ServiceEntry>,
    openingService: CampusService?,
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    onOpen: (ServiceTarget) -> Unit,
) {
    if (entries.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topPadding)
                .padding(horizontal = 24.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(Res.string.services_search_empty),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }
    val imeBottomPadding = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic()
            .overScrollVertical(),
        contentPadding = PaddingValues(
            top = topPadding + SearchResultsTopPadding,
            bottom = maxOf(imeBottomPadding, bottomPadding) + CardSpacing,
        ),
        overscrollEffect = null,
    ) {
        item(key = "results") {
            Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
                entries.forEach { entry ->
                    ServiceEntryRow(
                        entry = entry,
                        isOpening = entry.isOpening(openingService),
                        onClick = { onOpen(entry.target) },
                    )
                }
            }
        }
    }
}

@Composable
private fun matchingServiceEntries(query: String): List<ServiceEntry> =
    ServiceEntry.entries.filter { entry ->
        matchesServiceQuery(
            query,
            stringResource(entry.titleRes),
            stringResource(entry.summaryRes),
            stringResource(entry.group.titleRes),
        )
    }

@Preview(showBackground = true)
@Composable
private fun ServicesPagePreview() {
    TeishuCanTheme(settings = ThemeSettings(isBlurEnabled = false), isDark = false) {
        ServicesPage(
            openingService = null,
            onOpen = {},
            bottomPadding = 0.dp,
        )
    }
}
