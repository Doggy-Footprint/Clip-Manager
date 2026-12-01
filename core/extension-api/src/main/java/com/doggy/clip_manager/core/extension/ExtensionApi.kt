package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.model.ViewerKind

/**
 * The side-layer tabs every build ships. A built-in tab registers as a [TabExtension] with this
 * [tabId] and [order], which places it ahead of every other tab; a [BuiltInTabOverride] finds its
 * tab by [tabId].
 */
enum class BuiltInTab(val tabId: String) {
    FILES("files"),
    VIDEOS("videos"),
    AUDIO("audio"),
    IMAGES("images"),
    ;

    val order: Int get() = Int.MIN_VALUE + ordinal
}

interface TabExtension {
    val id: String
    val icon: ImageVector
    val order: Int

    @Composable
    fun label(): String

    @Composable
    fun Content(modifier: Modifier)
}

/** A section of the settings screen. A blank [title] draws no heading above [Content]. */
interface SettingsSection {
    val id: String
    val order: Int

    @Composable
    fun title(): String

    @Composable
    fun Content()
}

interface BuiltInTabOverride {
    val target: BuiltInTab

    @Composable
    fun Content(modifier: Modifier, default: @Composable (Modifier) -> Unit)
}

/** A rail item under the tabs that runs an action instead of opening a side-layer page. */
interface RailAction {
    val id: String
    val icon: ImageVector
    val order: Int

    @Composable
    fun label(): String

    /** Returns the click handler. It is built in composition so it can reach the feature's ViewModels. */
    @Composable
    fun rememberOnClick(): () -> Unit
}

/** Composed at the app root in every layout: dialogs and activity-result launchers a feature owns. */
interface RootContent {
    @Composable
    fun Content()
}

/**
 * Shows what is open in the main layer, for each request whose [OpenRequest.kind] is in [kinds]. The
 * shell keys every provider by the kinds it declares and fails at startup when two declare one kind.
 */
interface ViewerProvider {
    /**
     * The kinds this provider shows. The provider of [ViewerKind.VIDEO] also shows the empty main
     * layer, which [Content] receives as a `null` request.
     */
    val kinds: Set<ViewerKind>

    @Composable
    fun Content(request: OpenRequest?, modifier: Modifier)
}

enum class TakeoverMode {
    /** The selected tab and the open item show as usual. */
    OFF,

    /** [LayerTakeover.Side] and [LayerTakeover.Main] replace the side and main layers; the rail stays. */
    LAYERS,

    /** [LayerTakeover.Main] fills the window and [LayerTakeover.Side] floats in a movable panel. */
    WINDOW,
}

/** A mode that replaces the side and main layers while it runs, such as video editing. */
interface LayerTakeover {
    /** Read in composition, so the shell follows the owning feature's own state. */
    @Composable
    fun mode(): TakeoverMode

    @Composable
    fun Side(modifier: Modifier)

    @Composable
    fun Main(modifier: Modifier)
}

/** Lets the user pick an image on the device. The editor shows it to add image overlays. */
interface ImagePicker {
    @Composable
    fun Content(onImageSelected: (ImageAsset) -> Unit, modifier: Modifier)
}

/** Starts editing a local video. The player offers its edit button through this. */
interface VideoEditor {
    /** Returns the action that starts editing the video at a path, given its duration in microseconds. */
    @Composable
    fun rememberStartEditing(): (path: String, durationUs: Long) -> Unit
}
