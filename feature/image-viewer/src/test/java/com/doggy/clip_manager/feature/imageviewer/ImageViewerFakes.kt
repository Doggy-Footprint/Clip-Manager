package com.doggy.clip_manager.feature.imageviewer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File

internal class QueueNavigator : ExtensionNavigator {
    var closed = 0
    val adjacentOffsets = mutableListOf<Int>()

    override var openState by mutableStateOf(OpenState())
    override val isFullscreen = false

    override fun open(request: OpenRequest, queue: List<OpenRequest>) {
        openState = openState.open(request, queue)
    }

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = openState.adjacent(from, offset)

    override fun openAdjacent(from: OpenRequest, offset: Int) {
        adjacentOffsets += offset
        openState = openState.openAdjacent(from, offset)
    }

    override fun closeOverlay() {
        closed++
    }

    override fun closeVideo() {
        openState = openState.closeVideo()
    }

    override fun setFullscreen(fullscreen: Boolean) = Unit

    override fun openSettings(sectionId: String?) = Unit

    override val browsing: FileOperationSource? = null

    override fun browse(archive: FileOperationSource) = Unit

    override fun consumeBrowse() = Unit
}

internal fun pngFile(dir: File, name: String, width: Int, height: Int): OpenRequest.File {
    val file = File(dir, name)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 60, 40)) }
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return OpenRequest.File(FileOperationSource.Local(file))
}
