package com.doggy.clip_manager.feature.videoplayer.export

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.feature.videoplayer.R
import com.doggy.clip_manager.feature.videoplayer.engine.MediaExporter
import com.doggy.clip_manager.feature.videoplayer.engine.NativeExporter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Inject

private const val FIRST_ACTION_ORDER = 30

private fun File.isVideo(): Boolean = ViewerKind.of(name) == ViewerKind.VIDEO && isFile

@Composable
private fun rememberExportSelection(format: ExportFormat): (List<FileOperationSource>) -> Unit {
    val start = rememberStartExport()
    val operations: OperationViewModel = hiltViewModel()
    return remember(start, operations, format) {
        { sources ->
            val files = sources.filterIsInstance<FileOperationSource.Local>().map { it.file }
            if (start(ExportRequest(format, files))) operations.clearSelection()
        }
    }
}

internal class SaveGifAction @Inject constructor() : SelectionAction {
    override val id = "videoplayer.gif"
    override val icon = Icons.Rounded.GifBox
    override val order = FIRST_ACTION_ORDER

    @Composable
    override fun label() = stringResource(R.string.feature_video_player_export_gif)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.all { it is FileOperationSource.Local && it.file.isVideo() }

    @Composable
    override fun rememberOnClick() = rememberExportSelection(ExportFormat.GIF)
}

internal class SaveMp3Action @Inject constructor() : SelectionAction {
    override val id = "videoplayer.mp3"
    override val icon = Icons.Rounded.MusicNote
    override val order = FIRST_ACTION_ORDER + 1

    @Composable
    override fun label() = stringResource(R.string.feature_video_player_export_mp3)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.all {
        it is FileOperationSource.Local && (it.file.isVideo() || soundFilesIn(it.file).isNotEmpty())
    }

    @Composable
    override fun rememberOnClick() = rememberExportSelection(ExportFormat.MP3)
}

internal class ExportHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val operations: OperationViewModel = hiltViewModel()
        ExportFlow(hiltViewModel(), operations::filesChanged)
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ExportModule {
    @Binds
    fun exporter(exporter: NativeExporter): MediaExporter

    @Binds
    fun mediaIndex(index: SystemMediaIndex): MediaIndex

    @Binds
    @IntoSet
    fun gifAction(action: SaveGifAction): SelectionAction

    @Binds
    @IntoSet
    fun mp3Action(action: SaveMp3Action): SelectionAction

    @Binds
    @IntoSet
    fun host(host: ExportHost): RootContent
}
