package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale

internal fun DrawScope.fitted(content: Size): Rect {
    val fit = ContentScale.Fit.computeScaleFactor(content, size)
    val width = content.width * fit.scaleX
    val height = content.height * fit.scaleY
    return Rect(Offset((size.width - width) / 2f, (size.height - height) / 2f), Size(width, height))
}

internal fun DrawScope.drawOriented(orientation: Orientation, target: Rect, draw: DrawScope.(stored: Size) -> Unit) {
    val stored = orientation.stored(target.size)
    withTransform({
        translate(target.center.x, target.center.y)
        if (orientation.mirrored) scale(-1f, 1f, pivot = Offset.Zero)
        rotate(orientation.degrees.toFloat(), pivot = Offset.Zero)
        translate(-stored.width / 2f, -stored.height / 2f)
    }) {
        draw(stored)
    }
}

internal fun DrawScope.drawBitmap(bitmap: ImageBitmap, orientation: Orientation, target: Rect) = drawOriented(orientation, target) { stored ->
    scale(stored.width / bitmap.width, stored.height / bitmap.height, pivot = Offset.Zero) {
        drawImage(bitmap)
    }
}
