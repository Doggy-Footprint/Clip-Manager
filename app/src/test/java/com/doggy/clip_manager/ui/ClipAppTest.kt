package com.doggy.clip_manager.ui

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.data.media.MediaSource
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.BuiltInTabOverride
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.TabExtension
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Drives the whole app through MainActivity, with the production Hilt graph plus one extension
 * tab, settings sections, an Images-tab override and a media source of known entries.
 *
 * API 29, because the browser's storage-permission check calls Environment.isExternalStorageManager
 * on API 30+, which Robolectric 4.16 cannot run. The window is the 1280x800 tablet size the app is
 * checked on, so the side layer, main layer and tab rail sit side by side.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [29],
    qualifiers = "w1280dp-h800dp-mdpi",
    instrumentedPackages = ["com.doggy.clip_manager.core.player"],
    shadows = [ShadowNativePlayer::class],
)
class ClipAppTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
            Fixture.root.mkdirs()
            File(Fixture.root, BROWSER_VIDEO).writeBytes(ByteArray(1))
            Fixture.mediaDir.mkdirs()
            listOf(GRID_VIDEO, URI_ONLY_VIDEO, AUDIO, IMAGE).forEach { File(Fixture.mediaDir, it).writeBytes(ByteArray(1)) }
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun builtInTabs_switchSideLayerContent() {
        shows(BROWSER_VIDEO)

        clickRail("동영상")
        shows(GRID_VIDEO)
        compose.onNodeWithText(AUDIO).assertDoesNotExist()

        clickRail("음성")
        shows(AUDIO)
        compose.onNodeWithText(GRID_VIDEO).assertDoesNotExist()

        clickRail("이미지")
        shows(IMAGE)

        clickRail("파일")
        shows(BROWSER_VIDEO)
        compose.onNodeWithText(IMAGE).assertDoesNotExist()
    }

    @Test
    fun browserVideo_opensInPlayer_andHighlightsOnlyItsRow() {
        compose.onNodeWithText(PLAYER_EMPTY).assertIsDisplayed()
        val unselected = backgroundOf(listItem(BROWSER_VIDEO))

        click(listItem(BROWSER_VIDEO))

        compose.onNodeWithText(PLAYER_EMPTY).assertDoesNotExist()
        compose.onNode(hasText(BROWSER_VIDEO) and !hasAnyAncestor(hasScrollAction())).assertIsDisplayed()
        compose.onNodeWithContentDescription(EDIT).assertIsDisplayed()
        compose.onNodeWithContentDescription(BACK).assertDoesNotExist()
        clickRail("동영상")
        clickRail("파일")
        assertNotEquals(unselected, backgroundOf(listItem(BROWSER_VIDEO)))
        assertEquals(unselected, backgroundOf(listItem(MEDIA_DIR)))
    }

    @Test
    fun gridImage_opensInImageViewer_andHighlightsOnlyItsCell() {
        clickRail("이미지")
        val unselected = backgroundOf(listItem(IMAGE))

        click(listItem(IMAGE))

        compose.onNodeWithText(PLAYER_EMPTY).assertDoesNotExist()
        compose.onNodeWithContentDescription(BACK).assertDoesNotExist()
        compose.onNodeWithContentDescription(EDIT).assertDoesNotExist()
        clickRail("동영상")
        assertEquals(unselected, backgroundOf(listItem(GRID_VIDEO)))
        clickRail("이미지")
        assertNotEquals(unselected, backgroundOf(listItem(IMAGE)))
    }

    @Test
    fun gridAudio_opensInViewerScreen_andBackReturnsToPlayer() {
        clickRail("음성")

        click(listItem(AUDIO))
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodesWithText(OPEN_FAILED).fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithContentDescription(BACK).assertIsDisplayed()
        compose.onNodeWithContentDescription(EDIT).assertDoesNotExist()

        compose.onNodeWithContentDescription(BACK).performClick()
        compose.onNodeWithText(PLAYER_EMPTY).assertIsDisplayed()
    }

    @Test
    fun gridVideoWithoutPath_opensInViewerScreen() {
        clickRail("동영상")

        click(listItem(URI_ONLY_VIDEO))
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodesWithText("_$URI_ONLY_VIDEO", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription(BACK).assertIsDisplayed()
        compose.onNodeWithContentDescription(EDIT).assertDoesNotExist()
    }

    @Test
    fun gridVideoWithPath_opensInPlayer_andItsCellStaysHighlightedAfterABrowserOpen() {
        clickRail("동영상")
        val unselected = backgroundOf(listItem(GRID_VIDEO))

        click(listItem(GRID_VIDEO))

        compose.onNodeWithContentDescription(EDIT).assertIsDisplayed()
        compose.onNodeWithContentDescription(BACK).assertDoesNotExist()
        clickRail("파일")
        click(listItem(BROWSER_VIDEO))
        clickRail("동영상")
        assertNotEquals(unselected, backgroundOf(listItem(GRID_VIDEO)))
        assertEquals(unselected, backgroundOf(listItem(URI_ONLY_VIDEO)))
    }

    @Test
    fun startEdit_replacesSideLayerWithImagePicker_andBackEndsEditing() {
        click(listItem(BROWSER_VIDEO))
        compose.onNodeWithContentDescription(EDIT).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(ADD_TEXT).assertIsDisplayed()
        compose.onNodeWithText(BROWSER_VIDEO).assertDoesNotExist()
        click(pickerImage())
        compose.onNodeWithText(IMAGE_OVERLAY, substring = true).assertExists()

        pressBack()
        compose.waitForIdle()

        compose.onNodeWithText(ADD_TEXT).assertDoesNotExist()
        compose.onNode(listItem(BROWSER_VIDEO)).assertIsDisplayed()
        compose.onNodeWithContentDescription(EDIT).assertIsDisplayed()
    }

    @Test
    fun editorFullscreen_hidesRail_andFloatingPanelHoldsThePicker() {
        click(listItem(BROWSER_VIDEO))
        compose.onNodeWithContentDescription(EDIT).performClick()
        compose.onNodeWithContentDescription(EDITOR_FULLSCREEN).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("설정").assertDoesNotExist()
        compose.onNodeWithContentDescription(PANEL_OPEN).performClick()
        compose.onNodeWithContentDescription(PANEL_CLOSE).assertIsDisplayed()
        click(pickerImage())
        compose.onNodeWithText(IMAGE_OVERLAY, substring = true).assertExists()

        compose.onNodeWithContentDescription(EDITOR_EXIT_FULLSCREEN).performClick()
        compose.onNodeWithText("설정").assertIsDisplayed()
        compose.onNodeWithText(ADD_TEXT).assertIsDisplayed()
    }

    @Test
    fun playerFullscreen_hidesRailAndSideLayer_andBackRestoresThem() {
        click(listItem(BROWSER_VIDEO))
        compose.onNodeWithContentDescription(PLAYER_FULLSCREEN).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("설정").assertDoesNotExist()
        compose.onNode(listItem(BROWSER_VIDEO)).assertDoesNotExist()
        compose.onNodeWithContentDescription(EDIT).assertIsDisplayed()

        pressBack()
        compose.waitForIdle()

        compose.onNodeWithText("설정").assertIsDisplayed()
        compose.onNode(listItem(BROWSER_VIDEO)).assertIsDisplayed()
    }

    @Test
    fun startEditFromFullscreenPlayer_fillsTheWindowWithTheEditor_andBackStepsOutOneLayerAtATime() {
        click(listItem(BROWSER_VIDEO))
        compose.onNodeWithContentDescription(PLAYER_FULLSCREEN).performClick()
        compose.onNodeWithContentDescription(EDIT).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(ADD_TEXT).assertIsDisplayed()
        compose.onNodeWithText("설정").assertDoesNotExist()
        compose.onAllNodes(pickerImage()).assertCountEquals(0)

        pressBack()
        compose.onNodeWithText(ADD_TEXT).assertDoesNotExist()
        compose.onNodeWithContentDescription(EDIT).assertIsDisplayed()
        compose.onNodeWithText("설정").assertDoesNotExist()

        pressBack()
        compose.onNodeWithText("설정").assertIsDisplayed()
    }

    @Test
    fun trashRailItem_opensAndClosesTrashDialog() {
        clickRail("휴지통")

        compose.onNodeWithText("휴지통이 비어 있습니다").assertIsDisplayed()
        compose.onNodeWithText("닫기").performClick()

        compose.onNodeWithText("휴지통이 비어 있습니다").assertDoesNotExist()
    }

    @Test
    fun extensionTab_appearsAfterBuiltIns_andShowsItsContent() {
        val imagesTop = compose.onNode(railItem("이미지")).fetchSemanticsNode().positionInRoot.y
        val extensionTop = compose.onNode(railItem(TestTab.LABEL)).fetchSemanticsNode().positionInRoot.y
        val trashTop = compose.onNode(railItem("휴지통")).fetchSemanticsNode().positionInRoot.y
        assertTrue("rail order: $imagesTop, $extensionTop, $trashTop", imagesTop < extensionTop && extensionTop < trashTop)

        clickRail(TestTab.LABEL)

        compose.onNodeWithText(TestTab.CONTENT).assertIsDisplayed()
        compose.onNode(railItem(TestTab.LABEL)).assertIsSelected()
    }

    @Test
    fun builtInTabOverride_wrapsTheDefaultContent() {
        clickRail("이미지")

        compose.onNodeWithText(TestImagesOverride.MARKER).assertIsDisplayed()
        shows(IMAGE)

        clickRail("동영상")
        compose.onNodeWithText(TestImagesOverride.MARKER).assertDoesNotExist()
    }

    @Test
    fun openSettingsFromExtension_showsSettingsAtTheSection() {
        clickRail(TestTab.LABEL)

        compose.onNodeWithText(TestTab.OPEN_SETTINGS).performClick()
        compose.waitForIdle()

        compose.onNode(railItem("설정")).assertIsSelected()
        compose.onNodeWithText("hi").assertExists()
        compose.onNodeWithText(TestSection.LAST_TITLE, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun pathlessMediaDebugToggle_opensGridVideosWithPathInViewerScreen() {
        clickRail("설정")
        compose.onNodeWithText(PATHLESS_TOGGLE).assertIsDisplayed()
        compose.onNode(isToggleable()).performClick()
        clickRail("동영상")

        click(listItem(GRID_VIDEO))

        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodesWithText("_$GRID_VIDEO", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(BACK).assertIsDisplayed()
        compose.onNodeWithContentDescription(EDIT).assertDoesNotExist()
    }

    @Test
    fun settingsRailItem_replacesSideAndMainLayers() {
        clickRail("설정")

        compose.onNodeWithText("일반").assertIsDisplayed()
        compose.onNodeWithText(BROWSER_VIDEO).assertDoesNotExist()
        compose.onNodeWithText(PLAYER_EMPTY).assertDoesNotExist()
    }

    private fun click(matcher: SemanticsMatcher) {
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** An image cell of the editor's picker: its thumbnail cannot be decoded here, so it has no label. */
    private fun pickerImage(): SemanticsMatcher =
        hasClickAction() and hasAnyAncestor(hasScrollAction()) and SemanticsMatcher("has no label") {
            SemanticsProperties.Text !in it.config && SemanticsProperties.ContentDescription !in it.config
        }

    /** Lists load off the main thread, so wait for the text to appear before asserting it is shown. */
    private fun shows(text: String, substring: Boolean = false) {
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text, substring).assertIsDisplayed()
    }

    private fun clickRail(label: String) {
        compose.onNode(railItem(label)).performClick()
        compose.waitForIdle()
    }

    private fun railItem(label: String): SemanticsMatcher = hasText(label) and isSelectable()

    /** A browser row or media grid cell, as opposed to the same name in the player's title. */
    private fun listItem(name: String): SemanticsMatcher =
        hasText(name) and hasClickAction() and hasAnyAncestor(hasScrollAction())

    /** Color just inside the bottom-left corner of the node, where only its background is drawn. */
    private fun backgroundOf(matcher: SemanticsMatcher): Int {
        compose.waitUntil(TIMEOUT_MS) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        val bounds = compose.onNode(matcher).fetchSemanticsNode().boundsInWindow
        val root = compose.activity.window.decorView
        val screen = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(screen)) }
        return screen.getPixel(bounds.left.toInt() + 1, bounds.bottom.toInt() - 2)
    }

    object Fixture {
        val root: File get() = Environment.getExternalStorageDirectory()
        val mediaDir: File get() = File(root, MEDIA_DIR)
        fun path(name: String) = File(mediaDir, name).absolutePath
    }

    class TestMediaSource @Inject constructor() : MediaSource {
        override suspend fun query(query: MediaQuery): List<MediaEntry> = listOf(
            entry(GRID_VIDEO, MediaKind.VIDEO, withPath = true),
            entry(URI_ONLY_VIDEO, MediaKind.VIDEO, withPath = false),
            entry(AUDIO, MediaKind.AUDIO, withPath = true),
            entry(IMAGE, MediaKind.IMAGE, withPath = true),
        ).filter { it.kind in query.kinds }

        private fun entry(name: String, kind: MediaKind, withPath: Boolean) = MediaEntry(
            uri = Uri.fromFile(File(Fixture.path(name))).toString(),
            filePath = Fixture.path(name).takeIf { withPath },
            displayName = name,
            kind = kind,
            bucketName = "media",
            dateModifiedSeconds = 0,
            durationMs = null,
        )
    }

    class TestTab @Inject constructor() : TabExtension {
        override val id = "test-tab"
        override val icon: ImageVector = ImageVector.Builder("test", 24.dp, 24.dp, 24f, 24f).build()
        override val order = 0

        @Composable
        override fun label() = LABEL

        @Composable
        override fun Content(modifier: Modifier) {
            val navigator = LocalExtensionNavigator.current
            Column(modifier) {
                Text(CONTENT)
                Button(onClick = { navigator.openSettings(TestSection.LAST_ID) }) { Text(OPEN_SETTINGS) }
            }
        }

        companion object {
            const val LABEL = "테스트탭"
            const val CONTENT = "test-tab-content"
            const val OPEN_SETTINGS = "open-settings"
        }
    }

    class TestSection(override val id: String, override val order: Int) : SettingsSection {
        @Composable
        override fun title() = "section-$id"

        @Composable
        override fun Content() {
            Column { repeat(6) { Text("$id-line-$it") } }
        }

        companion object {
            const val COUNT = 12
            const val LAST_ID = "s$COUNT"
            const val LAST_TITLE = "section-$LAST_ID"
        }
    }

    class TestImagesOverride @Inject constructor() : BuiltInTabOverride {
        override val target = BuiltInTab.IMAGES

        @Composable
        override fun Content(modifier: Modifier, default: @Composable (Modifier) -> Unit) {
            Column(modifier) {
                Text(MARKER)
                default(Modifier)
            }
        }

        companion object {
            const val MARKER = "images-override"
        }
    }

    @Module
    @InstallIn(SingletonComponent::class)
    interface TestBindings {
        @Binds
        @IntoSet
        fun mediaSource(source: TestMediaSource): MediaSource

        @Binds
        @IntoSet
        fun tab(tab: TestTab): TabExtension

        @Binds
        @IntoSet
        fun imagesOverride(override: TestImagesOverride): BuiltInTabOverride
    }

    @Module
    @InstallIn(SingletonComponent::class)
    object TestSections {
        @dagger.Provides
        @dagger.multibindings.ElementsIntoSet
        fun sections(): Set<SettingsSection> = (1..TestSection.COUNT).map { TestSection("s$it", it) }.toSet()
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val BROWSER_VIDEO = "clip.mp4"
        const val MEDIA_DIR = "media"
        const val GRID_VIDEO = "grid-video.mp4"
        const val URI_ONLY_VIDEO = "uri-only.mp4"
        const val AUDIO = "song.mp3"
        const val IMAGE = "photo.png"
        const val PLAYER_EMPTY = "재생할 동영상을 선택하세요"
        const val OPEN_FAILED = "파일을 열 수 없습니다"
        const val EDIT = "편집"
        const val BACK = "뒤로"
        const val ADD_TEXT = "텍스트 추가"
        const val IMAGE_OVERLAY = "이미지 ("
        const val PLAYER_FULLSCREEN = "전체화면"
        const val EDITOR_FULLSCREEN = "전체화면"
        const val EDITOR_EXIT_FULLSCREEN = "전체화면 종료"
        const val PANEL_OPEN = "패널 열기"
        const val PANEL_CLOSE = "패널 닫기"
        const val PATHLESS_TOGGLE = "경로 없는 미디어로 취급"
    }
}
