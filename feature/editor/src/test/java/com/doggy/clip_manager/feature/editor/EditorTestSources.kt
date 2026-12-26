package com.doggy.clip_manager.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict
import com.doggy.clip_manager.feature.editor.engine.StreamCopyCheck
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow

private const val FRAME_WIDTH = 112
private const val FRAME_HEIGHT = 63
private const val HUE_STEP = 30f

internal val NoTrimFrames = TrimFrames { emptyFlow() }

internal val ColoredTrimFrames = TrimFrames { request ->
    List(request.count) { index -> coloredFrame(index * HUE_STEP) }.asFlow()
}

@Composable
internal fun WithEditorSources(
    frames: TrimFrames = NoTrimFrames,
    verdict: SourceVerdict? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTrimFrames provides frames,
        LocalStreamCopyCheck provides StreamCopyCheck { verdict ?: awaitCancellation() },
    ) {
        ClipTheme(darkTheme = true, content = content)
    }
}

private fun coloredFrame(hue: Float): Bitmap =
    Bitmap.createBitmap(FRAME_WIDTH, FRAME_HEIGHT, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawColor(Color.HSVToColor(floatArrayOf(hue, 0.6f, 0.8f)))
    }
