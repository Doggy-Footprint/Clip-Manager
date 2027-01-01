package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveListing
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserScreenRoutePasswordTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val correctPassword = "route-secret"
    private val navigator = RecordingNavigator()

    private fun copyFixture(dir: File): File {
        val target = File(dir, "secret.zip")
        javaClass.getResourceAsStream("/archives/secret.zip")!!.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target
    }

    private class HeldArchives(private val holds: (password: CharArray?) -> Boolean) : ArchiveRepository() {
        val listingMayFinish = CompletableDeferred<Unit>()

        override suspend fun list(archive: File, path: String, password: CharArray?): ArchiveListing {
            if (holds(password)) listingMayFinish.await()
            return super.list(archive, path, password)
        }
    }

    private fun setUpRoute(dir: File, archives: ArchiveRepository = ArchiveRepository()): BrowserViewModel {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val trash = TrashRepository(context, archives) { System.currentTimeMillis() }
        val operations = OperationViewModel(FileOperationRepository(context, archives), trash)

        composeTestRule.setContent {
            BrowserScreenRoute(
                navigator = navigator,
                viewModel = browserViewModel,
                operations = operations,
            )
        }
        composeTestRule.waitForIdle()
        return browserViewModel
    }

    @Test
    fun openEncryptedZip_tappingShowsPasswordDialog() {
        val dir = tempFolder.newFolder("pw-root-1")
        copyFixture(dir)
        val browserViewModel = setUpRoute(dir)

        composeTestRule.onNodeWithText("secret.zip").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordRequest.value != null }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("암호").assertExists()
    }

    @Test
    fun openEncryptedZip_wrongPassword_showsWrongPasswordMessage() {
        val dir = tempFolder.newFolder("pw-root-2")
        copyFixture(dir)
        val browserViewModel = setUpRoute(dir)

        composeTestRule.onNodeWithText("secret.zip").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordRequest.value != null }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("totally-wrong")
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordError.value }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("암호가 올바르지 않습니다").assertExists()
    }

    @Test
    fun openEncryptedZip_correctPassword_showsEntries() {
        val dir = tempFolder.newFolder("pw-root-3")
        copyFixture(dir)
        lateinit var browserViewModel: BrowserViewModel
        val archives = HeldArchives { password -> password != null && browserViewModel.passwordRequest.value == null }
        browserViewModel = setUpRoute(dir, archives)

        composeTestRule.onNodeWithText("secret.zip").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordRequest.value != null }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performTextInput(correctPassword)
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordRequest.value == null }
        archives.listingMayFinish.complete(Unit)

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText("inside.txt").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun openEncryptedZip_cancel_returnsToOriginalListing() {
        val dir = tempFolder.newFolder("pw-root-4")
        copyFixture(dir)
        val sibling = File(dir, "sibling.mp4").apply { writeBytes(ByteArray(1)) }
        val browserViewModel = setUpRoute(dir)

        composeTestRule.onNodeWithText("secret.zip").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordRequest.value != null }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("취소").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("암호").assertDoesNotExist()
        composeTestRule.onNodeWithText("secret.zip").assertExists()
        composeTestRule.onNodeWithText(sibling.name).assertExists()
    }

    @Test
    fun aPasswordZipOfPictures_opensInTheComicViewerWithThePasswordTyped() {
        val dir = tempFolder.newFolder("pw-root-5")
        val book = encryptedZipOf(dir, "book.zip", correctPassword, "001.png", "pages/002.png")
        val browserViewModel = setUpRoute(dir)

        composeTestRule.onNodeWithText("book.zip").performClick()
        composeTestRule.waitRunningMain(5_000) { browserViewModel.passwordRequest.value != null }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performTextInput(correctPassword)
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithText("만화로 보기").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("만화로 보기").performClick()

        val typed = checkNotNull((browserViewModel.uiState.value as BrowserUiState.Success).archive).password
        assertEquals(correctPassword, typed?.concatToString())
        assertEquals(OpenRequest.File(FileOperationSource.Local(book), ViewerKind.CBZ, typed), navigator.opened.last().request)
    }
}
