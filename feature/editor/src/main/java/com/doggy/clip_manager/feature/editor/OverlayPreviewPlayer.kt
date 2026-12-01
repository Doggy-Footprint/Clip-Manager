package com.doggy.clip_manager.feature.editor

import android.content.Context
import android.media.MediaMetadataRetriever
import android.view.Surface
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.CompositionPlayer
import androidx.media3.transformer.EditedMediaItemSequence
import com.doggy.clip_manager.feature.editor.engine.EditSpec
import com.doggy.clip_manager.feature.editor.engine.EditedMediaItemFactory
import java.io.File

@UnstableApi
class OverlayPreviewPlayer(private val context: Context) {
    private var player: CompositionPlayer? = null

    fun show(spec: EditSpec, durationUs: Long, surface: Surface, size: Size): Result<Unit> =
        runCatching {
            val input = File(spec.inputPath)
            require(input.isFile) { "input does not exist: ${spec.inputPath}" }
            val (sourceWidth, sourceHeight) = probeSize(spec.inputPath)
            val items = EditedMediaItemFactory.buildPreview(
                context = context,
                inputPath = spec.inputPath,
                durationUs = durationUs,
                keepRanges = spec.keepRanges,
                effects = spec.effects,
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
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

    private fun probeSize(inputPath: String): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(inputPath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            return width to height
        } finally {
            retriever.release()
        }
    }
}
