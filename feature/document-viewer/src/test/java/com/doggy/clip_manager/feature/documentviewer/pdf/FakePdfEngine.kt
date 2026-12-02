package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import java.util.concurrent.CopyOnWriteArrayList

internal class FakePdfEngine(
    private val pages: List<PageSize>,
    private val openFailures: Map<Int, RuntimeException> = emptyMap(),
    private val drawFailures: Map<Int, RuntimeException> = emptyMap(),
) : PdfEngine {
    val drawn = CopyOnWriteArrayList<Int>()

    override val pageCount: Int get() = pages.size

    override fun openPage(index: Int): PdfEnginePage {
        openFailures[index]?.let { throw it }
        return FakePage(index)
    }

    override fun close() = Unit

    private inner class FakePage(private val index: Int) : PdfEnginePage {
        override val width: Int get() = pages[index].width
        override val height: Int get() = pages[index].height

        override fun render(destination: Bitmap, transform: Matrix) {
            drawFailures[index]?.let { throw it }
            drawn += index
        }

        override fun close() = Unit
    }
}
