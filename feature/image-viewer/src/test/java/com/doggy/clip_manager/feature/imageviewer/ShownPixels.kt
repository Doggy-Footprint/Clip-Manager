package com.doggy.clip_manager.feature.imageviewer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription

internal fun AndroidComposeTestRule<*, out ComponentActivity>.pixelsOf(name: String): Bitmap {
    waitForIdle()
    val bounds = onNodeWithContentDescription(name).fetchSemanticsNode().boundsInWindow
    val root = activity.window.decorView
    val window = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    return Bitmap.createBitmap(window, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
}

internal fun Bitmap.positions(): List<Pair<Int, Int>> = (0 until height).flatMap { y -> (0 until width).map { x -> x to y } }
