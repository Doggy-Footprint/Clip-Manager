package com.doggy.clip_manager.feature.videoplayer.cover

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.doggy.clip_manager.feature.videoplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

private const val TAG = "CoverPreview"

@Composable
internal fun CoverPreview(draft: File) {
    val resources = LocalContext.current.resources
    val picture by produceState<Drawable?>(null, draft) {
        value = withContext(Dispatchers.IO) { pictureIn(draft, resources) }
    }
    val description = stringResource(R.string.feature_video_player_cover_preview)
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
        update = { view ->
            view.setImageDrawable(picture)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) (picture as? AnimatedImageDrawable)?.start()
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.feature_video_player_cover_preview_height))
            .semantics {
                contentDescription = description
                role = Role.Image
            },
    )
}

private fun pictureIn(draft: File, resources: Resources): Drawable? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return BitmapFactory.decodeFile(draft.path)?.let { BitmapDrawable(resources, it) }
    return try {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(draft.readBytes())))
    } catch (e: IOException) {
        Log.w(TAG, "the cover preview cannot be shown", e)
        null
    }
}
