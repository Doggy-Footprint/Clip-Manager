package com.doggy.clip_manager.feature.editor

import android.content.Context
import android.view.Surface
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.CompositionPlayer
import androidx.media3.transformer.EditedMediaItemSequence
import com.doggy.clip_manager.feature.editor.engine.EditSpec
import com.doggy.clip_manager.feature.editor.engine.EditedMediaItemFactory
import com.doggy.clip_manager.feature.editor.engine.MediaProbe

@UnstableApi
class OverlayPreviewPlayer(private val context: Context) {
    private var player: CompositionPlayer? = null

    fun show(spec: EditSpec, durationUs: Long, surface: Surface, size: Size): Result<Unit> =
        runCatching {
            val source = MediaProbe.probe(spec.inputPath)
            val items = EditedMediaItemFactory.buildPreview(
                context = context,
                spec = spec,
                durationUs = durationUs,
                sourceWidth = source.width,
                sourceHeight = source.height,
            )
            release()
            val composition = Composition.Builder(listOf(EditedMediaItemSequence.Builder(items).build())).build()
            CompositionPlayer.Builder(context).build().also {
                player = it
                it.setVideoSurface(surface, size)
                it.setComposition(composition)
                it.prepare()
                it.play()
            }
            Unit
        }

    fun release() {
        player?.release()
        player = null
    }
}
