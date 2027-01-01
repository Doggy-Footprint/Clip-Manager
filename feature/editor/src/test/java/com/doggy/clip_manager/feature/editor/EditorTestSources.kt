package com.doggy.clip_manager.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.feature.editor.engine.ReadableSource
import com.doggy.clip_manager.feature.editor.engine.SourceCheck
import com.doggy.clip_manager.feature.editor.engine.SourceTrack
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow

private const val FRAME_WIDTH = 112
private const val FRAME_HEIGHT = 63
private const val HUE_STEP = 30f

internal val AacMp4 = sourceOf("clip.mp4", "video/avc", "audio/mp4a-latm")

internal fun sourceOf(name: String, video: String, vararg audio: String): ReadableSource =
    ReadableSource("/sdcard/test/$name", SourceTrack(video), audio.map { SourceTrack(it, channels = 2) })

internal val NoTrimFrames = TrimFrames { emptyFlow() }

internal val ColoredTrimFrames = TrimFrames { request ->
    List(request.count) { index -> coloredFrame(index * HUE_STEP) }.asFlow()
}

@Composable
internal fun WithEditorSources(
    frames: TrimFrames = NoTrimFrames,
    source: SourceVerdict? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTrimFrames provides frames,
        LocalSourceCheck provides SourceCheck { source ?: awaitCancellation() },
    ) {
        ClipTheme(darkTheme = true, content = content)
    }
}

private fun coloredFrame(hue: Float): Bitmap =
    Bitmap.createBitmap(FRAME_WIDTH, FRAME_HEIGHT, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawColor(Color.HSVToColor(floatArrayOf(hue, 0.6f, 0.8f)))
    }
