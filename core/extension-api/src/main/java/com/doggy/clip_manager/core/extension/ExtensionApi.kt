package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.model.ViewerKind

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

interface RailAction {
    val id: String
    val icon: ImageVector
    val order: Int

    @Composable
    fun label(): String

    @Composable
    fun rememberOnClick(): () -> Unit
}

interface RootContent {
    @Composable
    fun Content()
}

interface ViewerProvider {
    val kinds: Set<ViewerKind>

    @Composable
    fun Content(request: OpenRequest?, modifier: Modifier)
}

enum class TakeoverMode {
    OFF,

    LAYERS,

    WINDOW,
}

interface LayerTakeover {
    @Composable
    fun mode(): TakeoverMode

    @Composable
    fun Side(modifier: Modifier)

    @Composable
    fun Main(modifier: Modifier)
}

interface ImagePicker {
    @Composable
    fun Content(onImageSelected: (ImageAsset) -> Unit, modifier: Modifier)
}

interface VideoEditor {
    @Composable
    fun rememberStartEditing(): (path: String, durationUs: Long) -> Unit
}
