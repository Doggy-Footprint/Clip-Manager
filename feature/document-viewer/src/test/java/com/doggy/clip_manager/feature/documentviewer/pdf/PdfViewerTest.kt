package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.IOException
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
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

    @get:Rule
    val folder = TemporaryFolder()

    private val fivePages = FakePdfSession(List(5) { PageSize(612, 792) })

    private fun show(session: PdfSession) {
        composeTestRule.setContent { PdfViewer(session) }
    }

    private fun sessionOver(engine: PdfEngine) = RendererPdfSession(folder.newFile("document.pdf")) { engine }

    private fun unreadableMessageOn(page: String) =
        hasText("이 페이지를 열 수 없습니다") and hasAnyAncestor(hasContentDescription(page))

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
    @Config(qualifiers = "w800dp-h900dp-xhdpi")
    fun aVeryTallPage_staysUnderTheDrawLimit_andItsVisiblePartRendersAtScreenWidth() {
        val receipt = FakePdfSession(listOf(PageSize(300, 14_400)))
        show(receipt)
        composeTestRule.waitUntilAtLeastOneExists(hasContentDescription("1페이지"), 5_000)
        val pageWidthPx = composeTestRule.onNodeWithContentDescription("1페이지").fetchSemanticsNode().size.width
        composeTestRule.waitRunningMain(5_000) { receipt.renders.any { it.region != PageRegion.FULL } }
        val tile = receipt.renders.last { it.region != PageRegion.FULL }
        assertEquals(pageWidthPx, tile.pageWidthPx)
        assertEquals(0f, tile.region.top, 0.001f)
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

    @Test
    fun aPageThatCannotBeRead_saysSo_whileThePagesAroundItRender() {
        val cutShort = FakePdfSession(List(3) { PageSize(612, 792) }, unreadablePages = setOf(1))
        show(cutShort)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 3"), 5_000)

        composeTestRule.waitUntilAtLeastOneExists(hasText("이 페이지를 열 수 없습니다"), 5_000)
        composeTestRule.onRoot().performTouchInput { swipeUp() }
        composeTestRule.onRoot().performTouchInput { swipeUp() }

        composeTestRule.waitRunningMain(5_000) { cutShort.renders.any { it.page == 2 } }
        assertTrue(cutShort.renders.any { it.page == 0 })
    }

    @Test
    fun aFirstPageTheEngineCannotOpen_saysSoOnThatPage_andTheDocumentStillOpens() {
        val firstPageBroken = FakePdfEngine(
            List(3) { PageSize(612, 792) },
            openFailures = mapOf(0 to IllegalStateException("cannot load page")),
        )
        show(sessionOver(firstPageBroken))
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 3"), 5_000)

        composeTestRule.waitUntilAtLeastOneExists(unreadableMessageOn("1페이지"), 5_000)
        composeTestRule.waitRunningMain(5_000) { 1 in firstPageBroken.drawn }
    }

    @Test
    fun aPageTheEngineFailsToDraw_saysSo_whileThePagesAroundItRender() {
        val drawingBreaks = FakePdfEngine(
            List(3) { PageSize(612, 792) },
            drawFailures = mapOf(1 to RuntimeException("pdfium could not draw the page")),
        )
        show(sessionOver(drawingBreaks))
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 3"), 5_000)

        composeTestRule.waitUntilAtLeastOneExists(unreadableMessageOn("2페이지"), 5_000)
        composeTestRule.onRoot().performTouchInput { swipeUp() }
        composeTestRule.onRoot().performTouchInput { swipeUp() }

        composeTestRule.waitRunningMain(5_000) { 2 in drawingBreaks.drawn }
        assertTrue(0 in drawingBreaks.drawn)
    }

    @Test
    fun doubleTap_zoomsAroundTheTapAndDoubleTapAgainZoomsBackOut() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        val page = composeTestRule.onNodeWithContentDescription("1페이지")
        val before = page.fetchSemanticsNode().positionInRoot
        val tap = Offset(160f, 200f)
        composeTestRule.onRoot().performTouchInput { doubleClick(tap) }
        composeTestRule.waitForIdle()
        val zoomed = page.fetchSemanticsNode().positionInRoot
        assertEquals(tap.x - (tap.x - before.x) * DOUBLE_TAP_ZOOM, zoomed.x, 1f)
        assertEquals(tap.y - (tap.y - before.y) * DOUBLE_TAP_ZOOM, zoomed.y, 1f)
        composeTestRule.onRoot().performTouchInput { doubleClick(tap) }
        composeTestRule.waitForIdle()
        val restored = page.fetchSemanticsNode().positionInRoot
        assertEquals(before.x, restored.x, 1f)
        assertEquals(before.y, restored.y, 1f)
    }

    private fun pinchOut() {
        composeTestRule.onRoot().performTouchInput {
            pinch(
                start0 = center - Offset(300f, 0f),
                end0 = center - Offset(30f, 0f),
                start1 = center + Offset(300f, 0f),
                end1 = center + Offset(30f, 0f),
            )
        }
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-xhdpi")
    fun onAWideLowScreen_pinchingOut_showsAWholePageInTheMiddle() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        val screen = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        pinchOut()
        val page = composeTestRule.onNodeWithContentDescription("1페이지").fetchSemanticsNode().boundsInRoot
        assertEquals("the visible part of page 1 is the whole page", 792f / 612f, page.height / page.width, 0.01f)
        assertEquals(screen.center.x, page.center.x, 1f)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-xhdpi")
    fun doubleTap_afterPinchingOut_fitsThePageWidthAgain() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        val page = composeTestRule.onNodeWithContentDescription("1페이지")
        val fitWidth = page.fetchSemanticsNode().boundsInRoot
        pinchOut()
        composeTestRule.onRoot().performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()
        val restored = page.fetchSemanticsNode().boundsInRoot
        assertEquals(fitWidth.left, restored.left, 1f)
        assertEquals(fitWidth.width, restored.width, 1f)
    }

    @Test
    fun afterZoomSettles_theVisiblePartRendersAtScreenResolution() {
        show(fivePages)
        composeTestRule.waitUntilAtLeastOneExists(hasText("1 / 5"), 5_000)
        val pageWidthPx = composeTestRule.onNodeWithContentDescription("1페이지").fetchSemanticsNode().size.width
        composeTestRule.onRoot().performTouchInput { doubleClick(Offset(160f, 200f)) }
        composeTestRule.waitRunningMain(5_000) { fivePages.renders.any { it.region != PageRegion.FULL } }
        val tile = fivePages.renders.last { it.region != PageRegion.FULL }
        assertEquals((pageWidthPx * DOUBLE_TAP_ZOOM).roundToInt(), tile.pageWidthPx)
        assertTrue(tile.region.width < 1f && tile.region.height < 1f)
    }
}
