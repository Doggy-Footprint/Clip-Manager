package com.doggy.clip_manager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BrowsingSaver
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.Incoming
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalSelectionActions
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.extension.TakeoverMode
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlin.math.roundToInt

private enum class LayerLayout { WIDE, THIN, PORTRAIT, FULLSCREEN }

private enum class LayerSlot { SIDE, MAIN }

private val LayerLayout.paneGap: Dp
    @Composable get() = if (this == LayerLayout.FULLSCREEN) 0.dp else dimensionResource(R.dimen.pane_gap)

private val LayerLayout.paneShape: Shape
    @Composable get() = if (this == LayerLayout.FULLSCREEN) RectangleShape else MaterialTheme.shapes.extraLarge

@Composable
fun ClipApp() {
    val registry: ExtensionsViewModel = hiltViewModel()
    val settings: AppSettingsViewModel = hiltViewModel()
    val tab = rememberSaveable(stateSaver = TabKeySaver) { mutableStateOf(startTabKey(settings.storedLastTabId(), registry.tabIds)) }
    val settingsTarget = rememberSaveable { mutableStateOf<String?>(null) }
    val openState = rememberSaveable(stateSaver = OpenState.Saver) { mutableStateOf(OpenState()) }
    val fullscreen = rememberSaveable { mutableStateOf(false) }
    val browsing = rememberSaveable(stateSaver = BrowsingSaver) { mutableStateOf<FileOperationSource?>(null) }
    val navigator = remember { ShellNavigator(tab, settingsTarget, openState, fullscreen, browsing) }
    val incoming: IncomingViewModel = hiltViewModel()
    LaunchedEffect(incoming) {
        incoming.routes.collect { route ->
            when (route) {
                is Incoming.View -> navigator.open(route.request)
                is Incoming.Browse -> navigator.browse(route.archive)
            }
            if (tab.value == TabKey.Settings) tab.value = firstTabKey(registry.tabIds)
        }
    }
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val defaultPanelOffsetPx = with(density) { dimensionResource(R.dimen.floating_panel_default_offset).toPx() }
    var panelOffsetX by rememberSaveable { mutableStateOf(defaultPanelOffsetPx) }
    var panelOffsetY by rememberSaveable { mutableStateOf(defaultPanelOffsetPx) }
    val effectiveTab = resolveTabKey(tab.value, registry.tabIds)
    LaunchedEffect(effectiveTab) {
        if (effectiveTab is TabKey.Tab) settings.setLastTabId(effectiveTab.id)
    }
    val (takeover, takeoverMode) = registry.takeovers.map { it to it.mode() }
        .firstOrNull { (_, mode) -> mode != TakeoverMode.OFF } ?: (null to TakeoverMode.OFF)

    BackHandler(enabled = fullscreen.value) { fullscreen.value = false }

    val windowColor = with(MaterialTheme.colorScheme) { if (takeoverMode == TakeoverMode.WINDOW) surface else surfaceContainer }
    Surface(Modifier.fillMaxSize(), color = windowColor) {
        CompositionLocalProvider(LocalExtensionNavigator provides navigator, LocalSelectionActions provides registry.selectionActions) {
            val insetColor = if (fullscreen.value) colorResource(R.color.fullscreen_inset) else Color.Transparent
            BoxWithConstraints(Modifier.background(insetColor).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                if (takeover != null && takeoverMode == TakeoverMode.WINDOW) {
                    val outerMaxWidth = maxWidth
                    val outerMaxHeight = maxHeight
                    Box(Modifier.fillMaxSize().imePadding()) {
                        takeover.Main(Modifier.fillMaxSize())
                        if (panelOpen) {
                            val panelWidth = dimensionResource(R.dimen.floating_panel_width)
                            val panelHeight = dimensionResource(R.dimen.floating_panel_height)
                            val panelWidthPx = with(density) { panelWidth.toPx() }
                            val panelHeightPx = with(density) { panelHeight.toPx() }
                            val maxWidthPx = with(density) { outerMaxWidth.toPx() }
                            val maxHeightPx = with(density) { outerMaxHeight.toPx() }
                            val clampedOffsetX = panelOffsetX.coerceIn(0f, maxOf(0f, maxWidthPx - panelWidthPx))
                            val clampedOffsetY = panelOffsetY.coerceIn(0f, maxOf(0f, maxHeightPx - panelHeightPx))
                            SideEffect {
                                panelOffsetX = clampedOffsetX
                                panelOffsetY = clampedOffsetY
                            }
                            Surface(
                                tonalElevation = dimensionResource(R.dimen.floating_panel_elevation),
                                modifier = Modifier
                                    .offset { IntOffset(clampedOffsetX.roundToInt(), clampedOffsetY.roundToInt()) }
                                    .size(panelWidth, panelHeight)
                                    .pointerInput(maxWidthPx, maxHeightPx, panelWidthPx, panelHeightPx) {
                                        awaitEachGesture {
                                            val pointerId = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).id
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                if (!change.pressed) break
                                                val dragAmount = change.position - change.previousPosition
                                                if (dragAmount.x != 0f || dragAmount.y != 0f) {
                                                    change.consume()
                                                    panelOffsetX = (panelOffsetX + dragAmount.x).coerceIn(0f, maxOf(0f, maxWidthPx - panelWidthPx))
                                                    panelOffsetY = (panelOffsetY + dragAmount.y).coerceIn(0f, maxOf(0f, maxHeightPx - panelHeightPx))
                                                }
                                            }
                                        }
                                    },
                            ) {
                                takeover.Side(Modifier.fillMaxSize())
                            }
                        }
                        IconButton(
                            onClick = { panelOpen = !panelOpen },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(dimensionResource(R.dimen.floating_panel_toggle_padding)),
                        ) {
                            Icon(
                                imageVector = if (panelOpen) ClipIcons.FolderOpen else ClipIcons.Folder,
                                contentDescription = stringResource(
                                    if (panelOpen) R.string.floating_panel_close else R.string.floating_panel_open,
                                ),
                                tint = colorResource(R.color.floating_panel_toggle_icon),
                            )
                        }
                    }
                    return@BoxWithConstraints
                }
                val windowed = changedAfterTheResizingFrame(
                    when {
                        maxHeight > maxWidth -> LayerLayout.PORTRAIT
                        maxHeight < dimensionResource(R.dimen.thin_layout_max_height) -> LayerLayout.THIN
                        else -> LayerLayout.WIDE
                    },
                )
                val layout = if (fullscreen.value) LayerLayout.FULLSCREEN else windowed
                val settingsShown = layout != LayerLayout.FULLSCREEN && effectiveTab == TabKey.Settings
                val request = openState.value.current
                val sideFills = takeover == null && request == null && layout != LayerLayout.FULLSCREEN
                Row(Modifier.fillMaxSize().imePadding()) {
                    if (layout != LayerLayout.FULLSCREEN) {
                        TabLayer(
                            selected = effectiveTab,
                            onSelect = { tab.value = it },
                            tabs = registry.tabs,
                            actions = registry.railActions,
                            compact = layout != LayerLayout.WIDE,
                            labelled = layout != LayerLayout.THIN,
                        )
                    }
                    Box(Modifier.weight(1f).padding(end = layout.paneGap)) {
                        Layers(layout, sideFills) {
                            if (layout != LayerLayout.FULLSCREEN && !settingsShown) {
                                Pane(layout, Modifier.layoutId(LayerSlot.SIDE)) {
                                    CompositionLocalProvider(LocalCompactSideLayer provides (layout == LayerLayout.THIN && !sideFills)) {
                                        if (takeover != null) {
                                            takeover.Side(Modifier.fillMaxSize())
                                        } else {
                                            val selected = registry.tabs.firstOrNull { TabKey.Tab(it.id) == effectiveTab }
                                            if (selected != null) key(selected.id) {
                                                val override = registry.overrides[selected.id]
                                                val modifier = Modifier.fillMaxSize()
                                                if (override != null) override.Content(modifier) { selected.Content(it) } else selected.Content(modifier)
                                            }
                                        }
                                    }
                                }
                            }
                            CoveredWhen(settingsShown, Modifier.layoutId(LayerSlot.MAIN)) {
                                Pane(layout) {
                                    if (takeover != null) {
                                        takeover.Main(Modifier.fillMaxSize())
                                    } else {
                                        ViewerFileActionsHost(request, navigator) { registry.viewerFor(request)?.Content(request, Modifier.fillMaxSize()) }
                                    }
                                }
                            }
                        }
                        if (settingsShown) {
                            Pane(layout) {
                                SettingsScreen(
                                    sections = registry.sections,
                                    modifier = Modifier.fillMaxSize(),
                                    scrollToSectionId = settingsTarget.value,
                                    onScrolledToSection = { settingsTarget.value = null },
                                )
                            }
                        }
                    }
                }
            }
            registry.rootContents.forEach { it.Content() }
        }
    }
}

@Composable
private fun changedAfterTheResizingFrame(layout: LayerLayout): LayerLayout {
    var shown by remember { mutableStateOf(layout) }
    LaunchedEffect(layout) { withFrameNanos { shown = layout } }
    return shown
}

@Composable
private fun Pane(layout: LayerLayout, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier.fillMaxSize(), shape = layout.paneShape, color = MaterialTheme.colorScheme.surface, content = content)

@Composable
private fun Layers(layerLayout: LayerLayout, sideFills: Boolean, content: @Composable () -> Unit) {
    val sideWidth = dimensionResource(if (layerLayout == LayerLayout.THIN) R.dimen.side_layer_thin_width else R.dimen.side_layer_width)
    val paneGap = layerLayout.paneGap
    Layout(content, Modifier.fillMaxSize()) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        fun slot(id: LayerSlot) = measurables.firstOrNull { it.layoutId == id }
        val gap = paneGap.roundToPx()
        val sideSize = when {
            sideFills -> IntSize(width, height)
            layerLayout == LayerLayout.FULLSCREEN -> IntSize.Zero
            layerLayout == LayerLayout.PORTRAIT -> IntSize(width, (height - gap).coerceAtLeast(0) / 2)
            else -> IntSize(sideWidth.roundToPx().coerceAtMost(width), height)
        }
        val mainOffset = when (layerLayout) {
            LayerLayout.PORTRAIT -> IntOffset(0, sideSize.height + gap)
            else -> IntOffset(sideSize.width + gap, 0)
        }
        val side = slot(LayerSlot.SIDE)?.measure(Constraints.fixed(sideSize.width, sideSize.height))
        val main = slot(LayerSlot.MAIN)?.measure(
            Constraints.fixed((width - mainOffset.x).coerceAtLeast(0), (height - mainOffset.y).coerceAtLeast(0)),
        )
        layout(width, height) {
            side?.place(0, 0)
            if (!sideFills) main?.place(mainOffset)
        }
    }
}

@Composable
private fun CoveredWhen(covered: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val host = LocalLifecycleOwner.current.lifecycle
    val owner = remember(host) { CoverableLifecycleOwner(host, covered) }
    DisposableEffect(owner) {
        host.addObserver(owner)
        onDispose { host.removeObserver(owner) }
    }
    SideEffect { owner.covered = covered }
    Box(if (covered) modifier.clearAndSetSemantics {} else modifier) {
        CompositionLocalProvider(LocalLifecycleOwner provides owner, content = content)
    }
}

private class CoverableLifecycleOwner(private val host: Lifecycle, covered: Boolean) : LifecycleOwner, LifecycleEventObserver {
    override val lifecycle = LifecycleRegistry(this)

    var covered = covered
        set(value) {
            field = value
            follow()
        }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) = follow()

    private fun follow() {
        lifecycle.currentState = if (covered) minOf(host.currentState, Lifecycle.State.CREATED) else host.currentState
    }
}

internal class ShellNavigator(
    private val tab: MutableState<TabKey>,
    private val settingsTarget: MutableState<String?>,
    private val open: MutableState<OpenState>,
    private val fullscreen: MutableState<Boolean>,
    private val pendingBrowse: MutableState<FileOperationSource?>,
) : ExtensionNavigator {
    override val openState: OpenState get() = open.value
    override val isFullscreen: Boolean get() = fullscreen.value
    override val browsing: FileOperationSource? get() = pendingBrowse.value

    override fun open(request: OpenRequest, queue: List<OpenRequest>) {
        open.value = open.value.open(request, queue)
    }

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = open.value.adjacent(from, offset)

    override fun openAdjacent(from: OpenRequest, offset: Int) {
        open.value = open.value.openAdjacent(from, offset)
    }

    override fun closeOverlay() {
        open.value = open.value.closeOverlay()
    }

    override fun closeVideo() {
        open.value = open.value.closeVideo()
        fullscreen.value = false
    }

    override fun setFullscreen(fullscreen: Boolean) {
        this.fullscreen.value = fullscreen
    }

    override fun openSettings(sectionId: String?) {
        tab.value = TabKey.Settings
        settingsTarget.value = sectionId
    }

    override fun browse(archive: FileOperationSource) {
        pendingBrowse.value = archive
        tab.value = TabKey.Tab(BuiltInTab.FILES.tabId)
        fullscreen.value = false
    }

    override fun consumeBrowse() {
        pendingBrowse.value = null
    }
}
