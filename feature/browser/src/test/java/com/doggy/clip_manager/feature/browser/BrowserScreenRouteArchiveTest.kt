package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.ArchivePasswordHost
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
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
class BrowserScreenRouteArchiveTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun showRoute(dir: File): OperationViewModel {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(dir), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            Box {
                BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
                ArchivePasswordHost(operations)
            }
        }
        composeTestRule.waitForIdle()
        return operations
    }

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun zipOf(target: File, entries: Map<String, String>): File {
        ZipOutputStream(target.outputStream()).use { out ->
            entries.forEach { (path, text) ->
                out.putNextEntry(ZipEntry(path))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return target
    }

    private fun entriesOf(zip: File): Set<String> = ZipFile(zip).use { file -> file.entries().toList().map { it.name }.toSet() }

    private fun openRowMenu(name: String, item: String) {
        composeTestRule.onNodeWithContentDescription("$name 메뉴").performClick()
        composeTestRule.onNodeWithText(item).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun zip_fromRowMenu_suggestsTheStemAndAddsTheSuffixToTheChosenName() {
        val dir = tempFolder.newFolder("zip-row")
        File(dir, "clip.mp4").writeText("clip")
        showRoute(dir)

        openRowMenu("clip.mp4", "압축 (ZIP)")
        composeTestRule.onNodeWithTag("nameField").assertTextEquals("clip.zip")
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("holiday")
        composeTestRule.onNodeWithText("확인").performClick()

        composeTestRule.waitRunningMain(5_000) { File(dir, "holiday.zip").isFile }
        composeTestRule.waitRunningMain(5_000) { shows("holiday.zip") }
        assertEquals(setOf("clip.mp4"), entriesOf(File(dir, "holiday.zip")))
        composeTestRule.onNodeWithTag("nameField").assertDoesNotExist()
    }

    @Test
    fun zip_fromRowMenu_skipsTheArchivesOwnNameAndKeepsAFoldersWholeName() {
        val dir = tempFolder.newFolder("zip-names")
        zipOf(File(dir, "bundle.zip"), mapOf("a.txt" to "a"))
        File(dir, "my.trip").mkdir()
        showRoute(dir)

        openRowMenu("bundle.zip", "압축 (ZIP)")
        composeTestRule.onNodeWithTag("nameField").assertTextEquals("bundle (2).zip")
        composeTestRule.onNodeWithText("취소").performClick()

        openRowMenu("my.trip", "압축 (ZIP)")
        composeTestRule.onNodeWithTag("nameField").assertTextEquals("my.trip.zip")
    }

    @Test
    fun zip_fromSelectionAtTheRoot_suggestsTheStorageLabel() {
        val dir = tempFolder.newFolder("0")
        File(dir, "a.mp4").writeText("a")
        File(dir, "b.mp4").writeText("b")
        showRoute(dir)

        composeTestRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeTestRule.onNodeWithText("b.mp4").performClick()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()
        composeTestRule.onNodeWithTag("nameField").assertTextEquals("내장 저장소.zip")
    }

    @Test
    fun zip_fromSelection_suggestsTheFoldersName() {
        val root = tempFolder.newFolder("0")
        val dir = File(root, "trip").apply { mkdir() }
        File(dir, "a.mp4").writeText("a")
        File(dir, "b.mp4").writeText("b")
        showRoute(root)
        composeTestRule.onNodeWithText("trip").performClick()
        composeTestRule.waitRunningMain(5_000) { shows("a.mp4") }

        composeTestRule.onNodeWithText("a.mp4").performTouchInput { longClick() }
        composeTestRule.onNodeWithText("b.mp4").performClick()
        composeTestRule.onNodeWithContentDescription("더보기").performClick()
        composeTestRule.onNodeWithText("ZIP").performClick()
        composeTestRule.onNodeWithTag("nameField").assertTextEquals("trip.zip")
        composeTestRule.onNodeWithText("확인").performClick()

        composeTestRule.waitRunningMain(5_000) { File(dir, "trip.zip").isFile }
        assertEquals(setOf("a.mp4", "b.mp4"), entriesOf(File(dir, "trip.zip")))
        composeTestRule.waitRunningMain(5_000) { shows("trip.zip") }
    }

    @Test
    fun zip_toATakenOrIllegalName_keepsTheDialogOpenWithTheReason() {
        val dir = tempFolder.newFolder("zip-taken")
        File(dir, "clip.mp4").writeText("clip")
        File(dir, "clip.zip").writeText("keep")
        showRoute(dir)

        openRowMenu("clip.mp4", "압축 (ZIP)")
        composeTestRule.onNodeWithTag("nameField").assertTextEquals("clip (2).zip")
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("clip")
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitRunningMain(5_000) { shows("같은 이름의 항목이 이미 있습니다") }
        composeTestRule.onNodeWithTag("nameField").performTextReplacement("a/b.zip")
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitRunningMain(5_000) { shows("이름에 \" * / : < > ? \\ | 기호와 제어 문자를 쓸 수 없습니다") }

        assertEquals("keep", File(dir, "clip.zip").readText())
        assertEquals(setOf("clip.mp4", "clip.zip"), dir.list().orEmpty().toSet())
    }

    @Test
    fun extract_fromRowMenu_createsAFolderNamedAfterTheArchive() {
        val dir = tempFolder.newFolder("extract-row")
        zipOf(File(dir, "bundle.zip"), mapOf("a.txt" to "a", "pages/b.txt" to "b"))
        File(dir, "clip.mp4").writeText("clip")
        showRoute(dir)

        composeTestRule.onNodeWithContentDescription("clip.mp4 메뉴").performClick()
        composeTestRule.onNodeWithText("압축 풀기").assertDoesNotExist()
        composeTestRule.onNodeWithText("압축 (ZIP)").performClick()
        composeTestRule.onNodeWithText("취소").performClick()
        openRowMenu("bundle.zip", "압축 풀기")

        composeTestRule.waitRunningMain(5_000) { File(dir, "bundle/pages/b.txt").isFile }
        assertEquals("a", File(dir, "bundle/a.txt").readText())
        composeTestRule.waitRunningMain(5_000) { shows("bundle") }
    }

    @Test
    fun extract_whenTheFolderExists_picksTheNextFreeName() {
        val dir = tempFolder.newFolder("extract-taken")
        File(dir, "bundle").mkdir()
        zipOf(File(dir, "bundle.zip"), mapOf("a.txt" to "a"))
        showRoute(dir)

        openRowMenu("bundle.zip", "압축 풀기")

        composeTestRule.waitRunningMain(5_000) { File(dir, "bundle (2)/a.txt").isFile }
        assertEquals(emptyList<String>(), File(dir, "bundle").list().orEmpty().toList())
        composeTestRule.waitRunningMain(5_000) { shows("bundle (2)") }
    }

    @Test
    fun extract_encrypted_asksForThePasswordUntilItIsRight() {
        val dir = tempFolder.newFolder("extract-secret")
        File(dir, "secret.zip").outputStream().use { out ->
            checkNotNull(javaClass.getResourceAsStream("/archives/secret.zip")).use { it.copyTo(out) }
        }
        val operations = showRoute(dir)

        openRowMenu("secret.zip", "압축 풀기")
        composeTestRule.waitRunningMain(5_000) { shows("암호") }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("totally-wrong")
        composeTestRule.onNodeWithText("확인").performClick()
        composeTestRule.waitRunningMain(5_000) { shows("암호가 올바르지 않습니다") }
        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("route-secret")
        composeTestRule.onNodeWithText("확인").performClick()

        composeTestRule.waitRunningMain(5_000) { File(dir, "secret/inside.txt").isFile && !operations.busy.value }
        composeTestRule.waitRunningMain(5_000) { !shows("암호") && shows("secret") }
        assertEquals(setOf("secret.zip", "secret"), dir.list().orEmpty().toSet())
    }

    @Test
    fun extract_scrollsTheNewFolderIntoView() {
        val dir = tempFolder.newFolder("extract-reveal")
        val folders = (0 until 40).map { "f%02d".format(it) }
        folders.forEach { File(dir, it).mkdir() }
        zipOf(File(dir, "a.zip"), mapOf("a.txt" to "a"))
        showRoute(dir)
        composeTestRule.waitRunningMain(5_000) { shows(folders.first()) }
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(folders.size)

        openRowMenu("a.zip", "압축 풀기")
        composeTestRule.waitRunningMain(5_000) { File(dir, "a/a.txt").isFile }

        composeTestRule.waitRunningMain(5_000) { shows("a") && composeTestRule.onNodeWithText("a").isDisplayed() }
    }

    @Test
    fun open_aBrokenArchive_explainsWhyInPlainWords() {
        val dir = tempFolder.newFolder("broken")
        File(dir, "broken.zip").writeText("not a zip at all")
        showRoute(dir)

        composeTestRule.onNodeWithText("broken.zip").performClick()

        composeTestRule.waitRunningMain(5_000) { shows("압축을 열 수 없습니다") }
        assertEquals(true, shows("압축 파일이 손상되었거나 형식이 올바르지 않습니다"))
        assertEquals(false, shows("CORRUPT"))
    }
}
