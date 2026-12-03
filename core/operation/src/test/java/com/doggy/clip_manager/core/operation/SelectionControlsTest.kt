package com.doggy.clip_manager.core.operation

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.FileOperationSource
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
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
@Config(sdk = [35], qualifiers = "w360dp-h200dp-480dpi")
class SelectionControlsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun showBar(share: List<FileOperationSource>?) {
        composeTestRule.setContent {
            SelectionBottomBar(enabled = true, onCopy = {}, onMove = {}, onZip = {}, onDelete = {}, onInfo = {}, share = share)
        }
    }

    private fun sharedStreams(): List<Uri> {
        composeTestRule.waitUntil(5_000) { shadowOf(app).peekNextStartedActivity() != null }
        val chooser = checkNotNull(shadowOf(app).nextStartedActivity)
        val target = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        return checkNotNull(IntentCompat.getParcelableArrayListExtra(target, Intent.EXTRA_STREAM, Uri::class.java))
    }

    @Test
    fun selectionBar_withoutAShareList_keepsItsOldButtons() {
        showBar(share = null)

        composeTestRule.onNodeWithText("공유").assertDoesNotExist()
        composeTestRule.onNodeWithText("복사").assertExists()
    }

    @Test
    fun selectionBar_sharesEverySelectedFile() {
        val a = tempFolder.newFile("a.jpg").apply { writeBytes(byteArrayOf(1)) }
        val b = tempFolder.newFile("b.jpg").apply { writeBytes(byteArrayOf(2)) }
        showBar(share = listOf(FileOperationSource.Local(a), FileOperationSource.Local(b)))

        composeTestRule.onNodeWithText("공유").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        val streams = sharedStreams()
        assertEquals(listOf(listOf<Byte>(1), listOf<Byte>(2)), streams.map { uri ->
            checkNotNull(app.contentResolver.openInputStream(uri)).use { it.readBytes().toList() }
        })
    }

    @Test
    fun selectionBar_disablesShare_whenTheSelectionHoldsAFolder() {
        val photo = tempFolder.newFile("a.jpg")
        val album = tempFolder.newFolder("album")
        showBar(share = listOf(FileOperationSource.Local(photo), FileOperationSource.Local(album)))

        composeTestRule.onNodeWithText("공유").assertIsNotEnabled()
    }

    @Test
    fun selectionBar_disablesShare_whenTheSelectionHoldsAnArchivedEntry() {
        val photo = tempFolder.newFile("a.jpg")
        val inZip = FileOperationSource.Archived(File(tempFolder.root, "b.zip"), "c.jpg")
        showBar(share = listOf(FileOperationSource.Local(photo), inZip))

        composeTestRule.onNodeWithText("공유").assertIsNotEnabled()
    }

    @Test
    fun selectionBar_disablesShare_whenNothingIsSelected() {
        showBar(share = emptyList())

        composeTestRule.onNodeWithText("공유").assertIsNotEnabled()
    }

    @Test
    fun itemMenu_offersShareAndOpenWith_onlyWhenGivenThem() {
        val chosen = mutableListOf<String>()
        var handOff by mutableStateOf(false)
        composeTestRule.setContent {
            ItemActionsMenu(
                expanded = true,
                onDismiss = {},
                onCopy = {},
                onMove = {},
                onZip = {},
                onDelete = {},
                onInfo = {},
                onShare = if (handOff) ({ chosen += "share" }) else null,
                onOpenWith = if (handOff) ({ chosen += "openWith" }) else null,
            )
        }
        composeTestRule.onNodeWithText("공유").assertDoesNotExist()
        composeTestRule.onNodeWithText("다른 앱으로 열기").assertDoesNotExist()

        handOff = true
        composeTestRule.onNodeWithText("공유").performClick()
        composeTestRule.onNodeWithText("다른 앱으로 열기").performClick()

        assertEquals(listOf("share", "openWith"), chosen)
    }

    @Test
    fun screenshot_selectionBarWithShare() {
        val photo = tempFolder.newFile("a.jpg")
        val album = tempFolder.newFolder("album")
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface {
                    Column {
                        SelectionBottomBar(true, {}, {}, {}, {}, {}, share = listOf(FileOperationSource.Local(photo)))
                        SelectionBottomBar(true, {}, {}, {}, {}, {}, share = listOf(FileOperationSource.Local(album)))
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/SelectionBottomBar_share.png")
    }
}
