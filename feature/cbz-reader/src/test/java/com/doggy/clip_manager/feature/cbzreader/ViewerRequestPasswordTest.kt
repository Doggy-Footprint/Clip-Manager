package com.doggy.clip_manager.feature.cbzreader

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ViewerRequestPasswordTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val viewer by lazy {
        CbzViewer(CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context)))
    }

    private fun passwordZipOfPictures(): FileOperationSource {
        val target = tempFolder.newFile("comic.zip")
        javaClass.getResourceAsStream("/archives/secret.cbz")!!.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return FileOperationSource.Local(target)
    }

    private fun show(request: () -> OpenRequest) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalExtensionNavigator provides StillNavigator) {
                viewer.Content(request(), Modifier)
            }
        }
    }

    @Test
    fun requestWithTheRightPassword_showsTheFirstPageWithoutAskingAgain() {
        val request = OpenRequest.File(passwordZipOfPictures(), ViewerKind.CBZ, "cbz-secret".toCharArray())

        show { request }
        composeTestRule.waitUntilAtLeastOneExists(hasText("1/1"), 5_000)

        composeTestRule.onNodeWithText("1/1").assertExists()
        composeTestRule.onNodeWithText("암호").assertDoesNotExist()
    }

    @Test
    fun requestWithAWrongPassword_asksAgainAndSaysItIsWrong() {
        val request = OpenRequest.File(passwordZipOfPictures(), ViewerKind.CBZ, "wrong-cbz-password".toCharArray())

        show { request }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호가 올바르지 않습니다"), 5_000)

        composeTestRule.onNodeWithText("암호").assertExists()
        composeTestRule.onNodeWithText("암호가 올바르지 않습니다").assertExists()
    }

    @Test
    fun requestWithoutAPassword_asksForIt() {
        val request = OpenRequest.File(passwordZipOfPictures(), ViewerKind.CBZ)

        show { request }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호"), 5_000)

        composeTestRule.onNodeWithText("암호").assertExists()
        composeTestRule.onNodeWithText("암호가 올바르지 않습니다").assertDoesNotExist()
    }

    @Test
    fun aNewRequestWithTheRightPassword_replacesTheDialogWithTheFirstPage() {
        val source = passwordZipOfPictures()
        var request by mutableStateOf(OpenRequest.File(source, ViewerKind.CBZ, "wrong-cbz-password".toCharArray()))

        show { request }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호가 올바르지 않습니다"), 5_000)
        request = OpenRequest.File(source, ViewerKind.CBZ, "cbz-secret".toCharArray())
        composeTestRule.waitUntilAtLeastOneExists(hasText("1/1"), 5_000)

        composeTestRule.onNodeWithText("1/1").assertExists()
        composeTestRule.onNodeWithText("암호").assertDoesNotExist()
    }
}

private object StillNavigator : ExtensionNavigator {
    override val openState = OpenState()
    override val isFullscreen = false
    override val browsing: FileOperationSource? = null

    override fun open(request: OpenRequest, queue: List<OpenRequest>) = Unit

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = null

    override fun openAdjacent(from: OpenRequest, offset: Int) = Unit

    override fun closeOverlay() = Unit

    override fun closeVideo() = Unit

    override fun setFullscreen(fullscreen: Boolean) = Unit

    override fun openSettings(sectionId: String?) = Unit

    override fun browse(archive: FileOperationSource) = Unit

    override fun consumeBrowse() = Unit
}
