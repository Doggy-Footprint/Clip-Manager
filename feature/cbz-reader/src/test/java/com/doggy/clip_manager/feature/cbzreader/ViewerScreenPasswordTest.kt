package com.doggy.clip_manager.feature.cbzreader

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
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
class ViewerScreenPasswordTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun copyFixture(): File {
        val target = tempFolder.newFile("secret.cbz")
        javaClass.getResourceAsStream("/archives/secret.cbz")!!.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target
    }

    @Test
    fun openEncryptedCbz_showsPasswordDialog() {
        val cbz = copyFixture()
        val books = CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context))

        composeTestRule.setContent {
            CbzViewerScreen(source = FileOperationSource.Local(cbz), onClose = {}, books = books)
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호"), 5_000)

        composeTestRule.onNodeWithText("암호").assertExists()
    }

    @Test
    fun openEncryptedCbz_wrongPassword_showsWrongPasswordMessage() {
        val cbz = copyFixture()
        val books = CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context))

        composeTestRule.setContent {
            CbzViewerScreen(source = FileOperationSource.Local(cbz), onClose = {}, books = books)
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호"), 5_000)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("wrong-cbz-password")
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호가 올바르지 않습니다"), 5_000)

        composeTestRule.onNodeWithText("암호가 올바르지 않습니다").assertExists()
    }

    @Test
    fun openEncryptedCbz_correctPassword_showsPageIndicator() {
        val cbz = copyFixture()
        val books = CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context))

        composeTestRule.setContent {
            CbzViewerScreen(source = FileOperationSource.Local(cbz), onClose = {}, books = books)
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호"), 5_000)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("cbz-secret")
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitUntilAtLeastOneExists(hasText("1/1"), 5_000)

        composeTestRule.onNodeWithText("1/1").assertExists()
        composeTestRule.onNodeWithText("암호").assertDoesNotExist()
    }

    @Test
    fun theKeyboardsDoneKey_opensAnEncryptedCbz() {
        val books = CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context))
        val cbz = copyFixture()
        composeTestRule.setContent {
            CbzViewerScreen(source = FileOperationSource.Local(cbz), onClose = {}, books = books)
        }
        composeTestRule.waitUntilAtLeastOneExists(hasText("암호"), 5_000)

        composeTestRule.onNode(hasSetTextAction()).performTextInput("cbz-secret")
        composeTestRule.onNode(hasSetTextAction()).performImeAction()

        composeTestRule.waitUntilAtLeastOneExists(hasText("1/1"), 5_000)
    }
}
