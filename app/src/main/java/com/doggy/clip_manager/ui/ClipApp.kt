package com.doggy.clip_manager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.navigation.compose.hiltViewModel
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.extension.TakeoverMode
import kotlin.math.roundToInt

private enum class LayerLayout { WIDE, THIN, PORTRAIT }

/**
 * The app shell: a tab rail, a side layer and a main layer, laid out for the window. Everything
 * they show comes from the contributions [ExtensionsViewModel] collects.
 */
@Composable
fun ClipApp() {
    val registry: ExtensionsViewModel = hiltViewModel()
    val tab = rememberSaveable(stateSaver = TabKeySaver) { mutableStateOf(firstTabKey(registry.tabIds)) }
    val settingsTarget = rememberSaveable { mutableStateOf<String?>(null) }
    val openState = rememberSaveable(stateSaver = OpenState.Saver) { mutableStateOf(OpenState()) }
    val fullscreen = rememberSaveable { mutableStateOf(false) }
    val navigator = remember { ShellNavigator(tab, settingsTarget, openState, fullscreen) }
    // The floating panel's open state and position survive rotation and process restore the same
    // way the rest of the shell's navigation state does.
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    // The default offset clears the toggle button: opening at (0, 0) would put the panel on top of
    // the button that opens it.
    val density = LocalDensity.current
    val defaultPanelOffsetPx = with(density) { dimensionResource(R.dimen.floating_panel_default_offset).toPx() }
    var panelOffsetX by rememberSaveable { mutableStateOf(defaultPanelOffsetPx) }
    var panelOffsetY by rememberSaveable { mutableStateOf(defaultPanelOffsetPx) }
    val effectiveTab = resolveTabKey(tab.value, registry.tabIds)
    // Every takeover's mode is read on every composition, so the composition keeps one shape.
    val (takeover, takeoverMode) = registry.takeovers.map { it to it.mode() }
        .firstOrNull { (_, mode) -> mode != TakeoverMode.OFF } ?: (null to TakeoverMode.OFF)

    BackHandler(enabled = fullscreen.value) { fullscreen.value = false }

    Surface(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
            BoxWithConstraints(Modifier.safeDrawingPadding()) {
                val mainLayer = @Composable { modifier: Modifier ->
                    if (takeover != null) {
                        takeover.Main(modifier)
                    } else {
                        val request = openState.value.current
                        registry.viewerFor(request)?.Content(request, modifier)
                    }
                }
                if (takeover != null && takeoverMode == TakeoverMode.WINDOW) {
                    // Captured here: BoxWithConstraintsScope.maxWidth/maxHeight are only visible
                    // through this composable's implicit receiver, which the nested Box below shadows.
                    val outerMaxWidth = maxWidth
                    val outerMaxHeight = maxHeight
                    Box(Modifier.fillMaxSize()) {
                        takeover.Main(Modifier.fillMaxSize())
                        if (panelOpen) {
                            val panelWidth = dimensionResource(R.dimen.floating_panel_width)
                            val panelHeight = dimensionResource(R.dimen.floating_panel_height)
                            val panelWidthPx = with(density) { panelWidth.toPx() }
                            val panelHeightPx = with(density) { panelHeight.toPx() }
                            val maxWidthPx = with(density) { outerMaxWidth.toPx() }
                            val maxHeightPx = with(density) { outerMaxHeight.toPx() }
                            // Re-clamped on every composition (not just while dragging), so a saved
                            // offset from a larger window - or one restored before this window's size
                            // is known - is corrected as soon as the new bounds are available, e.g. a
                            // rotation, rather than only when the user next drags the panel.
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
                                    // The side content's own children (grid items, strips) claim the
                                    // Down for their own tap/scroll handling in the (later) Main pass
                                    // before a plain detectDragGestures on this ancestor Surface would
                                    // ever see an unconsumed Down, so this reads movement directly in
                                    // PointerEventPass.Initial instead, and only consumes once actual
                                    // movement occurs (a plain tap on a child is left alone).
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
                                                    // Clamped so the panel can be pushed to an edge but never
                                                    // dragged fully outside the window.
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
                        // Drawn after the panel: the toggle must stay clickable and visible on top
                        // of the panel, not be covered by it, so the user can always close it.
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
                                // The default content color is too dark against the black editor
                                // background to be visible here.
                                tint = colorResource(R.color.floating_panel_toggle_icon),
                            )
                        }
                    }
                    return@BoxWithConstraints
                }
                if (fullscreen.value) {
                    mainLayer(Modifier.fillMaxSize())
                    return@BoxWithConstraints
                }
                val layout = when {
                    maxHeight > maxWidth -> LayerLayout.PORTRAIT
                    maxHeight < dimensionResource(R.dimen.thin_layout_max_height) -> LayerLayout.THIN
                    else -> LayerLayout.WIDE
                }
                Row(Modifier.fillMaxSize()) {
                    TabLayer(
                        selected = effectiveTab,
                        onSelect = { tab.value = it },
                        tabs = registry.tabs,
                        actions = registry.railActions,
                        compact = layout != LayerLayout.WIDE,
                    )
                    VerticalDivider()
                    if (effectiveTab == TabKey.Settings) {
                        SettingsScreen(
                            sections = registry.sections,
                            modifier = Modifier.weight(1f),
                            scrollToSectionId = settingsTarget.value,
                            onScrolledToSection = { settingsTarget.value = null },
                        )
                    } else {
                        val sideLayer = @Composable { modifier: Modifier ->
                            CompositionLocalProvider(LocalCompactSideLayer provides (layout == LayerLayout.THIN)) {
                                if (takeover != null) {
                                    takeover.Side(modifier)
                                } else {
                                    val selected = registry.tabs.firstOrNull { TabKey.Tab(it.id) == effectiveTab }
                                    // Keyed by tab, so switching tabs disposes the previous tab's content
                                    // even when two tabs share one composable.
                                    if (selected != null) key(selected.id) {
                                        val override = registry.overrides[selected.id]
                                        if (override != null) override.Content(modifier) { selected.Content(it) } else selected.Content(modifier)
                                    }
                                }
                            }
                        }
                        when (layout) {
                            LayerLayout.PORTRAIT -> Column(Modifier.weight(1f)) {
                                sideLayer(Modifier.weight(1f))
                                mainLayer(Modifier.weight(1f))
                            }
                            else -> {
                                val sideLayerWidth = if (layout == LayerLayout.THIN) R.dimen.side_layer_thin_width else R.dimen.side_layer_width
                                sideLayer(Modifier.width(dimensionResource(sideLayerWidth)).fillMaxHeight())
                                VerticalDivider()
                                mainLayer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            registry.rootContents.forEach { it.Content() }
        }
    }
}

/** Lets contributions read and change the shell's navigation state. */
private class ShellNavigator(
    private val tab: MutableState<TabKey>,
    private val settingsTarget: MutableState<String?>,
    private val open: MutableState<OpenState>,
    private val fullscreen: MutableState<Boolean>,
) : ExtensionNavigator {
    override val openState: OpenState get() = open.value
    override val isFullscreen: Boolean get() = fullscreen.value

    override fun open(request: OpenRequest) {
        open.value = open.value.open(request)
    }

    override fun closeOverlay() {
        open.value = open.value.closeOverlay()
    }

    override fun setFullscreen(fullscreen: Boolean) {
        this.fullscreen.value = fullscreen
    }

    override fun openSettings(sectionId: String?) {
        tab.value = TabKey.Settings
        settingsTarget.value = sectionId
    }
}
