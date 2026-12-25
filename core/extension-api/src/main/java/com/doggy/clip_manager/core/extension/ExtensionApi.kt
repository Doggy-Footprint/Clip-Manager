package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.model.MediaKind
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

interface SelectionAction {
    val id: String
    val icon: ImageVector
    val order: Int

    @Composable
    fun label(): String

    suspend fun appliesTo(sources: List<FileOperationSource>): Boolean

    @Composable
    fun rememberOnClick(): (List<FileOperationSource>) -> Unit
}

val LocalSelectionActions = staticCompositionLocalOf<List<SelectionAction>> { emptyList() }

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

data class ClipRange(val startUs: Long, val endUs: Long) {
    init {
        require(startUs in 0 until endUs) { "a range must start at 0 or later and end after it starts, was $startUs..$endUs" }
    }
}

interface VideoEditor {
    @Composable
    fun rememberStartEditing(): (path: String, durationUs: Long) -> Unit

    @Composable
    fun rememberStartEditingRange(): (path: String, durationUs: Long, range: ClipRange?) -> Unit {
        val start = rememberStartEditing()
        return remember(start) { { path, durationUs, _ -> start(path, durationUs) } }
    }
}

interface FileInfoEditor {
    @Composable
    fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit)
}

interface BackupPart {
    val id: String

    suspend fun export(): String

    suspend fun import(content: String)
}
