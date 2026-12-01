package com.doggy.clip_manager.feature.cbzreader

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals

internal class CbzReaderRobot(private val rule: ComposeContentTestRule) {
    private var density = Density(1f)

    fun show(pageCount: Int, reader: @Composable (pageCount: Int, loadPage: suspend (Int, Int?) -> Bitmap?) -> Unit = { count, load -> plainReader(count, load) }) =
        showContent { reader(pageCount) { _, _ -> Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) } }

    fun showContent(content: @Composable () -> Unit) {
        rule.setContent {
            density = LocalDensity.current
            Box(Modifier.size(300.dp, 440.dp)) { content() }
        }
        rule.waitForIdle()
    }

    fun dp(v: Float): Float = with(density) { v.dp.toPx() }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(READER).performTouchInput(block)
    }

    fun tapAt(x: Float, y: Float) {
        touch { click(Offset(x, y)) }
        rule.mainClock.advanceTimeBy(DOUBLE_TAP_WINDOW_MS)
        rule.waitForIdle()
    }

    fun doubleTapAt(x: Float, y: Float) {
        touch { doubleClick(Offset(x, y)) }
        rule.waitForIdle()
    }

    fun tapLeft() = tapAt(dp(30f), dp(80f))
    fun tapRight() = tapAt(dp(270f), dp(80f))
    fun tapCenter() = tapAt(dp(150f), dp(220f))
    fun tapStrip() = tapAt(dp(150f), dp(428f))
    fun doubleTapCenter() = doubleTapAt(dp(150f), dp(220f))

    fun swipe(startDp: Float, deltaDp: Float) {
        touch { swipe(Offset(dp(startDp), dp(80f)), Offset(dp(startDp + deltaDp), dp(80f))) }
        rule.waitForIdle()
    }

    fun swipeLeft() = swipe(280f, -250f)
    fun swipeRight() = swipe(20f, 250f)

    private fun badge(text: String) = hasTestTag(BADGE) and (hasText(text) or hasAnyDescendant(hasText(text)))

    fun assertBadge(text: String) {
        rule.onNode(badge(text)).assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    fun awaitBadge(text: String) = rule.waitUntilAtLeastOneExists(badge(text), 5_000)

    fun assertTopBar(shown: Boolean) = assertCount(TOP_BAR, shown)

    fun assertPreview(shown: Boolean) = assertCount(PREVIEW, shown)

    private fun assertCount(tag: String, shown: Boolean) {
        assertEquals(tag, if (shown) 1 else 0, rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size)
    }

    companion object {
        const val READER = "cbz_reader"
        const val BADGE = "cbz_page_badge"
        const val TOP_BAR = "cbz_top_bar"
        const val PREVIEW = "cbz_preview"
        const val DOUBLE_TAP_WINDOW_MS = 500L
    }
}

@Composable
private fun plainReader(pageCount: Int, loadPage: suspend (Int, Int?) -> Bitmap?) {
    CbzReader(title = "book", pageCount = pageCount, loadPage = loadPage, onClose = {}, modifier = Modifier.fillMaxSize())
}
