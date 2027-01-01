package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class BrowserScreenRouteBreadcrumbsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun showRoute(root: File) {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        val browserViewModel = BrowserViewModel(TestDirFileRepository(root), archives, InMemoryListingOptionsStore(), TestFileInfoRepository(), TestMediaIdentityRepository(), onlyLocalFiles)
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        composeTestRule.setContent {
            BrowserScreenRoute(navigator = RecordingNavigator(), viewModel = browserViewModel, operations = operations)
        }
        composeTestRule.waitForIdle()
    }

    private fun clickable(text: String): SemanticsMatcher = hasText(text) and hasClickAction()

    private fun shows(text: String): Boolean = composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(clickable(text)).fetchSemanticsNodes().size == 1 }
        composeTestRule.onNode(clickable(text)).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun breadcrumbs_tappingASegmentOpensThatFolder() {
        val root = tempFolder.newFolder("crumbs-root")
        File(root, "a/b/c").mkdirs()
        File(root, "a/b/c/deep.txt").writeText("d")
        showRoute(root)
        tap("a")
        tap("b")
        tap("c")
        composeTestRule.waitRunningMain(5_000) { shows("deep.txt") }

        tap("a")

        composeTestRule.waitRunningMain(5_000) { shows("b") && !shows("deep.txt") && !shows("c") }

        tap("내장 저장소")

        composeTestRule.waitRunningMain(5_000) { !shows("b") && shows("a") }
    }

    @Test
    fun breadcrumbs_continueIntoTheArchivePath() {
        val root = tempFolder.newFolder("crumbs-archive")
        ZipOutputStream(File(root, "pack.zip").outputStream()).use { zip ->
            listOf("docs/", "docs/inner/").forEach { zip.putNextEntry(ZipEntry(it)); zip.closeEntry() }
            zip.putNextEntry(ZipEntry("docs/inner/x.txt"))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
        showRoute(root)
        tap("pack.zip")
        tap("docs")
        tap("inner")
        composeTestRule.waitRunningMain(5_000) { shows("x.txt") }

        tap("docs")

        composeTestRule.waitRunningMain(5_000) { shows("inner") && !shows("x.txt") }

        tap("pack.zip")

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(clickable("docs")).fetchSemanticsNodes().size == 1 && !shows("inner") }

        tap("내장 저장소")

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(clickable("pack.zip")).fetchSemanticsNodes().size == 1 && !shows("docs") }
    }

    @Test
    fun breadcrumbs_keepTheCurrentFolderInView() {
        val names = listOf("first-folder-with-a-long-name", "second-folder-with-a-long-name", "third-folder-with-a-long-name")
        val root = tempFolder.newFolder("crumbs-long")
        File(root, names.joinToString("/")).mkdirs()
        showRoute(root)
        names.forEach { tap(it) }

        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodes(clickable(names.last())).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.waitForIdle()

        val screen = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val current = composeTestRule.onNode(clickable(names.last())).getUnclippedBoundsInRoot()
        assertTrue("current folder crumb $current sits inside the screen $screen", current.left >= screen.left && current.right <= screen.right)
    }
}
