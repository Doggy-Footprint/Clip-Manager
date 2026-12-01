package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PdfViewerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val fivePages = FakePdfSession(List(5) { PageSize(612, 792) })

    private fun show(session: PdfSession) {
        composeTestRule.setContent { PdfViewer(session) }
    }

    @Test
    fun indicatorShowsTheFirstPageOfTheTotal() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
    }

    @Test
    fun pagesRenderAtTheirOnScreenWidth() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("1페이지"), 5_000)
        composeTestRule.waitForIdle()
        val pageWidthPx = composeTestRule.onNodeWithContentDescription("1페이지").fetchSemanticsNode().size.width
        val firstPage = fivePages.renders.first { it.page == 0 }
        assertEquals(pageWidthPx, firstPage.pageWidthPx)
        assertEquals(PageRegion.FULL, firstPage.region)
    }

    @Test
    fun jumpToPage_bringsThatPageIntoViewAndUpdatesTheIndicator() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        composeTestRule.onNodeWithText("1 / 5").performClick()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("4")
        composeTestRule.onNodeWithText("이동").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("4 / 5"), 5_000)
        composeTestRule.onNodeWithContentDescription("4페이지").assertExists()
    }

    @Test
    fun swipingUp_movesTheIndicatorPastTheFirstPage() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        composeTestRule.onRoot().performTouchInput { swipeUp() }
        composeTestRule.onRoot().performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1 / 5").assertDoesNotExist()
    }

    @Test
    fun leavingTheViewer_closesTheSessionExactlyOnce() {
        var shown by mutableStateOf(true)
        composeTestRule.setContent { if (shown) PdfViewer(fivePages) }
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        shown = false
        composeTestRule.waitForIdle()
        assertEquals(1, fivePages.closeCount)
    }

    @Test
    fun unreadablePdf_showsAMessageAndClosesTheSession() {
        val broken = FakePdfSession(List(1) { PageSize(612, 792) }, openFailure = IOException("not a pdf"))
        show(broken)
        composeTestRule.waitUntilAtLeastOneExists(hasText("PDF를 열 수 없습니다"), 5_000)
        assertEquals(1, broken.closeCount)
    }

    @Test
    fun passwordProtectedPdf_saysSo() {
        val locked = FakePdfSession(List(1) { PageSize(612, 792) }, openFailure = SecurityException("password"))
        show(locked)
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호로 보호된 PDF는 열 수 없습니다"), 5_000)
        assertTrue(locked.renders.isEmpty())
    }
}
