package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.extension.ImagePicker
import com.doggy.clip_manager.core.extension.LayerTakeover
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.TakeoverMode
import com.doggy.clip_manager.core.extension.VideoEditor
import com.doggy.clip_manager.feature.editor.engine.PendingOutputs
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@UnstableApi
internal class EditorTakeover @Inject constructor(private val imagePicker: ImagePicker) : LayerTakeover {
    @Composable
    override fun mode(): TakeoverMode {
        val editor: EditorViewModel = hiltViewModel()
        val context = LocalContext.current.applicationContext
        LaunchedEffect(context) { withContext(Dispatchers.IO) { PendingOutputs.discardLeftovers(context) } }
        return when {
            !editor.editing -> TakeoverMode.OFF
            editor.fullscreen -> TakeoverMode.WINDOW
            else -> TakeoverMode.LAYERS
        }
    }

    @Composable
    override fun Side(modifier: Modifier) {
        val editor: EditorViewModel = hiltViewModel()
        val overlays by editor.overlays.collectAsStateWithLifecycle()
        Column(modifier) {
            Text(
                stringResource(R.string.feature_editor_picker_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(dimensionResource(R.dimen.feature_editor_picker_title_padding)).semantics { heading() },
            )
            imagePicker.Content(onImageSelected = { editor.addImageOverlay(it) }, modifier = Modifier.weight(1f))
            if (overlays.isNotEmpty()) EditorToolboxStrip(
                overlays = overlays,
                stowedOverlayIds = editor.stowedOverlayIds,
                onUnstow = editor::unstow,
                onStow = editor::stow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dimensionResource(R.dimen.feature_editor_toolbox_strip_height)),
            )
        }
    }

    @Composable
    override fun Main(modifier: Modifier) {
        val editor: EditorViewModel = hiltViewModel()
        val navigator = LocalExtensionNavigator.current
        EditorPane(
            viewModel = editor,
            onOpen = { path ->
                editor.end()
                navigator.open(OpenRequest.Video(path))
            },
            modifier = modifier,
        )
    }
}

@UnstableApi
internal class EditorVideoEditor @Inject constructor() : VideoEditor {
    @Composable
    override fun rememberStartEditing(): (path: String, durationUs: Long) -> Unit {
        val start = rememberStartEditingRange()
        return remember(start) { { path, durationUs -> start(path, durationUs, null) } }
    }

    @Composable
    override fun rememberStartEditingRange(): (path: String, durationUs: Long, range: ClipRange?) -> Unit {
        val editor: EditorViewModel = hiltViewModel()
        return remember(editor) { editor::begin }
    }
}

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
internal interface EditorModule {
    @Binds
    @IntoSet
    fun takeover(takeover: EditorTakeover): LayerTakeover

    @Binds
    fun videoEditor(editor: EditorVideoEditor): VideoEditor
}
