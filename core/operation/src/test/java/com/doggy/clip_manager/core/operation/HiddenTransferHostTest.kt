package com.doggy.clip_manager.core.operation

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h854dp-480dpi")
class HiddenTransferHostTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val asked = mutableListOf<Any?>()
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            asked += input
        }
    }
    private val trashGoesOn = CountDownLatch(1)
    private val operations by lazy {
        val archives = ArchiveRepository()
        val trash = TrashRepository(context, archives) {
            trashGoesOn.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            System.currentTimeMillis()
        }
        viewModels.track(OperationViewModel(FileOperationRepository(context, archives), trash))
    }

    @After
    fun letGo() = trashGoesOn.countDown()

    private fun showHost(watching: Boolean = false) = compose.setContent {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { FileOperationsContent(operations, watching) }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun deleteInTheDialog(vararg names: String): List<File> {
        val files = names.map { tempFolder.newFile(it) }
        operations.delete(files.map { FileOperationSource.Local(it) })
        compose.mainClock.advanceTimeBy(DIALOG_DELAY_MS)
        compose.waitRunningMain(TIMEOUT_MS) { shows("숨기기") }
        return files
    }

    @Test
    fun hide_leavesABarThatOpensTheDialogAgain() {
        showHost()
        deleteInTheDialog("photo.jpg")

        compose.onNodeWithText("숨기기").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { !shows("숨기기") }
        compose.onNodeWithText("photo.jpg").assertIsDisplayed()
        compose.onNodeWithText("0%").assertIsDisplayed()

        compose.onNodeWithText("삭제 중").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { shows("숨기기") }
        trashGoesOn.countDown()
        compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value && !shows("삭제 중") }
    }

    @Test
    fun cancelOnTheBar_stopsTheTransfer() {
        showHost()
        val (first, second) = deleteInTheDialog("first.jpg", "second.jpg")
        compose.onNodeWithText("숨기기").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { !shows("숨기기") }

        compose.onNodeWithContentDescription("취소").performClick()
        trashGoesOn.countDown()
        compose.waitRunningMain(TIMEOUT_MS) { shows("취소됨, 완료 1건") }

        assertEquals(listOf(false, true), listOf(first.exists(), second.exists()))
    }

    @Test
    fun hide_asksToShowNotifications_andTheTransferGoesOnWithoutAnAnswer() {
        showHost()
        deleteInTheDialog("photo.jpg")

        compose.onNodeWithText("숨기기").performClick()

        compose.runOnIdle { assertEquals(listOf<Any?>(Manifest.permission.POST_NOTIFICATIONS), asked) }
        trashGoesOn.countDown()
        compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value }
    }

    @Test
    fun hide_asksNothing_whenNotificationsAreAllowed() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        showHost()
        deleteInTheDialog("photo.jpg")

        compose.onNodeWithText("숨기기").performClick()

        compose.runOnIdle { assertTrue(asked.isEmpty()) }
    }

    @Test
    fun theBar_staysAwayFromFullscreen() {
        showHost(watching = true)
        deleteInTheDialog("photo.jpg")

        compose.onNodeWithText("숨기기").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { !shows("숨기기") }

        assertTrue(operations.transferHidden.value)
        assertFalse(shows("삭제 중"))
    }

    @Test
    fun aConflictAfterHiding_isAnsweredOverTheApp() {
        showHost()
        val target = tempFolder.newFolder("target")
        File(target, "a.txt").writeText("old")
        val source = tempFolder.newFile("a.txt").apply { writeText("new") }
        operations.stage(move = false, sources = listOf(FileOperationSource.Local(source)))
        operations.paste(OperationDestination.Directory(target))
        operations.hideTransfer()

        compose.waitRunningMain(TIMEOUT_MS) { shows("이름 충돌") }
        compose.onNodeWithText("자동 이름 변경").performClick()
        compose.waitRunningMain(TIMEOUT_MS) { shows("‘target’ 폴더에 1개를 복사했습니다") }

        assertEquals(setOf("old", "new"), target.listFiles().orEmpty().map { it.readText() }.toSet())
    }

    @Test
    fun screenshot_barOnAPhone() {
        compose.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.testTag(BAR)) {
                    HiddenTransferBar(
                        TransferProgress(bytesDone = 42, bytesTotal = 100, currentName = "a-rather-long-holiday-recording-from-last-summer.mp4"),
                        TransferKind.COPY,
                        onShow = {},
                        onCancel = {},
                        Modifier.padding(12.dp),
                    )
                }
            }
        }
        compose.onNodeWithTag(BAR).captureRoboImage("src/test/screenshots/HiddenTransferBar_phone.png")
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val DIALOG_DELAY_MS = 1_000L
        const val BAR = "bar"
    }
}
