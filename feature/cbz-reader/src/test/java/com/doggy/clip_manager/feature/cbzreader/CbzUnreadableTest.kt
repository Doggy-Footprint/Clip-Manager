package com.doggy.clip_manager.feature.cbzreader

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CbzUnreadableTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val reader = CbzReaderRobot(composeTestRule)

    private fun awaitText(text: String) = composeTestRule.waitUntilAtLeastOneExists(hasText(text), 5_000)

    private fun open(file: File) {
        reader.showReopenableViewer { FileOperationSource.Local(file) }
    }

    @Test
    fun aDamagedComic_saysWhyInAPlainSentence() {
        val damaged = File(tempFolder.root, "damaged.cbz").apply { writeText("not a comic") }

        open(damaged)

        awaitText(ArchiveFailure.CORRUPT.message)
        composeTestRule.onNodeWithText(ArchiveFailure.CORRUPT.name).assertDoesNotExist()
    }

    @Test
    fun aPageThatLoads_showsNoMessage_andAPageThatDoesNot_saysItCannotBeShown() {
        val page = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        reader.showContent {
            CbzReader(title = "book", pageCount = 2, loadPage = { index, _ -> page.takeIf { index == 0 } }, onClose = {})
        }

        composeTestRule.onNodeWithText(UNREADABLE).assertDoesNotExist()

        reader.tapRight()

        reader.assertBadge("2/2")
        composeTestRule.onNodeWithText(UNREADABLE).assertExists()
    }

    @Test
    fun aPageTooLargeForTheMemory_saysItCannotBeShown() {
        reader.showContent { CbzReader(title = "book", pageCount = 1, loadPage = { _, _ -> throw OutOfMemoryError() }, onClose = {}) }

        composeTestRule.onNodeWithText(UNREADABLE).assertExists()
    }

    @Test
    fun pagesOverTheOpenCapOrNotAnImage_eachSayTheyCannotBeShown() {
        val book = File(tempFolder.root, "book.cbz")
        ZipOutputStream(book.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("p0.png"))
            val chunk = ByteArray(MIB)
            repeat(OVER_OPEN_CAP_MIB) { zip.write(chunk) }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("p1.png"))
            zip.write("not an image".toByteArray())
            zip.closeEntry()
        }

        open(book)

        reader.awaitBadge("1/2")
        awaitText(UNREADABLE)
        reader.tapRight()
        reader.assertBadge("2/2")
        awaitText(UNREADABLE)
    }

    private companion object {
        const val UNREADABLE = "이 페이지를 열 수 없습니다"
        const val MIB = 1024 * 1024
        const val OVER_OPEN_CAP_MIB = 33
    }
}
