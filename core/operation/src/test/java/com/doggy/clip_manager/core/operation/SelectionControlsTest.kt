package com.doggy.clip_manager.core.operation

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isPopup
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.LocalSelectionActions
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

    private fun showAt(width: Dp, fontScale: Float = 1f, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                Box(Modifier.width(width).testTag(BAR)) { content() }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun showBottomBarAt(width: Dp, fontScale: Float = 1f, onMove: (() -> Unit)? = {}, onDelete: (() -> Unit)? = {}) {
        val photo = tempFolder.newFile("a.jpg")
        showAt(width, fontScale) {
            SelectionBottomBar(
                enabled = true,
                onCopy = {},
                onMove = onMove,
                onZip = {},
                onDelete = onDelete,
                onInfo = {},
                share = listOf(FileOperationSource.Local(photo)),
            )
        }
    }

    private fun labelOf(node: SemanticsNode): String =
        node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    private fun assertEveryButtonWholeInsideTheBar() {
        val bar = composeTestRule.onNodeWithTag(BAR).fetchSemanticsNode().boundsInRoot
        val smallest = with(composeTestRule.density) { SMALLEST_BUTTON_FACE.toPx() }
        composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { node ->
            val bounds = node.boundsInRoot
            assertTrue("${labelOf(node)} is ${bounds.width}px wide", bounds.width >= smallest - 0.5f)
            assertTrue("${labelOf(node)} leaves the bar: $bounds outside $bar", bounds.left >= bar.left - 0.5f && bounds.right <= bar.right + 0.5f)
        }
        assertEveryButtonLabelOnOneLine()
    }

    private fun assertEveryButtonLabelOnOneLine() {
        val labelled = hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        composeTestRule.onAllNodes(labelled).fetchSemanticsNodes().forEach { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            val natural = ceil(layout.multiParagraph.intrinsics.maxIntrinsicWidth).toInt()
            assertTrue("${layout.layoutInput.text} wraps or is cut", layout.lineCount == 1 && layout.size.width >= natural)
        }
    }

    private fun reachableLabels(): Set<String> {
        val shown = composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map(::labelOf).toSet()
        if (MORE !in shown) return shown
        composeTestRule.onNodeWithContentDescription(MORE).performClick()
        composeTestRule.waitForIdle()
        val inMenu = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).fetchSemanticsNodes().map(::labelOf)
        return shown - MORE + inMenu
    }

    private fun sharedStreams(): List<Uri> {
        composeTestRule.waitRunningMain(5_000) { shadowOf(app).peekNextStartedActivity() != null }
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
    fun selectionBar_whenOneSourceIsToggled_doesNotRecheckTheOthersOnDisk() {
        val stats = AtomicInteger()
        val photos = (1..300).map { FileOperationSource.Local(StatCountingFile(tempFolder.newFile("p$it.jpg").path, stats)) }
        var share by mutableStateOf(photos)
        composeTestRule.setContent { SelectionBottomBar(true, {}, {}, {}, {}, {}, share = share) }
        composeTestRule.onNodeWithText("공유").assertIsEnabled()
        stats.set(0)

        share = photos - photos[150]
        composeTestRule.waitForIdle()
        share = photos
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("공유").assertIsEnabled()
        assertEquals(0, stats.get())
    }

    @Test
    fun selectionBar_disablesShare_whenNothingIsSelected() {
        showBar(share = emptyList())

        composeTestRule.onNodeWithText("공유").assertIsNotEnabled()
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

    @Test
    fun selectionBar_inThePhoneLandscapeStrip_keepsEveryActionWholeAndReachable() {
        showBottomBarAt(96.dp)

        assertEveryButtonWholeInsideTheBar()
        assertEquals(BOTTOM_ACTIONS, reachableLabels())
    }

    @Test
    fun selectionBar_atAPhonePortraitSide_keepsEveryActionWholeAndReachable() {
        showBottomBarAt(311.dp)

        assertEveryButtonWholeInsideTheBar()
        assertEquals(BOTTOM_ACTIONS, reachableLabels())
    }

    @Test
    fun selectionBar_atAPhonePortraitSideWithLargeText_keepsEveryActionWholeAndReachable() {
        showBottomBarAt(311.dp, fontScale = 1.3f)

        assertEveryButtonWholeInsideTheBar()
        assertEquals(BOTTOM_ACTIONS, reachableLabels())
    }

    @Test
    fun selectionBar_atTheWideSide_showsEveryActionInTheBar() {
        showBottomBarAt(360.dp)

        assertEveryButtonWholeInsideTheBar()
        assertEquals(BOTTOM_ACTIONS, composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map(::labelOf).toSet())
    }

    @Test
    fun selectionBar_withoutMoveAndDelete_leavesThemOutOfTheOverflowMenu() {
        showBottomBarAt(96.dp, onMove = null, onDelete = null)

        composeTestRule.onNodeWithContentDescription(MORE).assertExists()
        assertEveryButtonWholeInsideTheBar()
        assertEquals(READ_ONLY_ACTIONS, reachableLabels())
    }

    @Test
    fun selectionBar_withoutMoveAndDelete_keepsTheOtherActionsInOrder() {
        showBottomBarAt(360.dp, onMove = null, onDelete = null)

        val inBar = composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }.map(::labelOf)
        assertEquals(listOf("공유", "복사", "ZIP", "정보"), inBar)
    }

    private fun showRegistered(width: Dp, actions: List<SelectionAction>, sources: () -> List<FileOperationSource>) = showAt(width) {
        CompositionLocalProvider(LocalSelectionActions provides actions) {
            SelectionBottomBar(enabled = true, onCopy = {}, onMove = {}, onZip = {}, onDelete = {}, onInfo = {}, share = sources())
        }
    }

    private fun video(name: String = "clip.mp4") = FileOperationSource.Local(tempFolder.newFile(name))

    private fun awaitButtons(condition: (List<String>) -> Boolean) = composeTestRule.waitRunningMain(TIMEOUT_MS) {
        condition(composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map(::labelOf))
    }

    @Test
    fun registeredActions_atThePhoneWidth_areAllReachableThroughTheOverflowMenu() {
        val clip = video()
        showRegistered(360.dp, REGISTERED_ACTIONS.map { TestSelectionAction(it) }) { listOf(clip) }
        awaitButtons { MORE in it }

        assertEveryButtonWholeInsideTheBar()
        assertEquals(BOTTOM_ACTIONS + REGISTERED_ACTIONS, reachableLabels())
        composeTestRule.onNodeWithText(REGISTERED_ACTIONS.last()).performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun registeredActions_atTheTabletWidth_areAllInTheBarAfterTheFileActions() {
        val clip = video()
        showRegistered(1280.dp, REGISTERED_ACTIONS.map { TestSelectionAction(it) }) { listOf(clip) }
        awaitButtons { REGISTERED_ACTIONS.last() in it }

        assertEveryButtonWholeInsideTheBar()
        val inBar = composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }.map(::labelOf)
        assertEquals(listOf("공유", "복사", "이동", "삭제", "ZIP", "정보") + REGISTERED_ACTIONS, inBar)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun registeredAction_showsOnlyWhileItAppliesToTheSelection_andReceivesThatSelection() {
        val clip = video()
        val inZip = FileOperationSource.Archived(File(tempFolder.root, "b.zip"), "c.mp4")
        var selection by mutableStateOf<List<FileOperationSource>>(listOf(clip))
        val received = mutableListOf<List<FileOperationSource>>()
        val onDisk = TestSelectionAction("태그", applies = { sources -> sources.none { it is FileOperationSource.Archived } }, onClick = { received += it })
        val anything = TestSelectionAction("배우")
        showRegistered(1280.dp, listOf(onDisk, anything)) { selection }
        awaitButtons { "태그" in it }

        composeTestRule.onNodeWithText("태그").performClick()
        assertEquals(listOf(listOf(clip)), received.toList())

        selection = listOf(clip, inZip)
        awaitButtons { "태그" !in it && "배우" in it }

        selection = emptyList()
        awaitButtons { "배우" !in it }
        composeTestRule.onNodeWithText("복사").assertExists()
    }

    @Test
    fun registeredAction_checksTheSelectionOffTheMainThread() {
        val clip = video()
        val checkedOnMain = CompletableDeferred<Boolean>()
        val readsDisk = TestSelectionAction("음성 추출", applies = { checkedOnMain.complete(Looper.myLooper() == Looper.getMainLooper()) })
        showRegistered(360.dp, listOf(readsDisk)) { listOf(clip) }

        assertFalse(runBlocking { withTimeout(TIMEOUT_MS) { checkedOnMain.await() } })
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun registeredAction_clickedBeforeTheNewSelectionIsChecked_doesNotRun() {
        val clip = video()
        val folder = FileOperationSource.Local(tempFolder.newFolder("album"))
        val checked = CompletableDeferred<Boolean>()
        var selection by mutableStateOf<List<FileOperationSource>>(listOf(clip))
        val received = mutableListOf<List<FileOperationSource>>()
        val slow = TestSelectionAction("태그", applies = { folder !in it || checked.await() }, onClick = { received += it })
        showRegistered(1280.dp, listOf(slow)) { selection }
        awaitButtons { "태그" in it }

        selection = listOf(clip, folder)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("태그").performClick()

        assertEquals(emptyList<List<FileOperationSource>>(), received.toList())
        checked.complete(false)
        awaitButtons { "태그" !in it }
    }

    @Test
    fun selectionTopBar_inThePhoneLandscapeStrip_keepsExitAndSelectAllWhole() {
        showAt(96.dp) { SelectionTopBar(selectionMode = true, count = 12, onSelect = {}, onExit = {}, onSelectAll = {}) }

        assertEveryButtonWholeInsideTheBar()
        assertEquals(setOf("전체 선택", "선택 해제 (12)"), reachableLabels())
    }

    @Test
    fun selectionTopBar_inThePhoneLandscapeStripWithoutSelectAll_keepsExitWhole() {
        showAt(96.dp) { SelectionTopBar(selectionMode = true, count = 12, onSelect = {}, onExit = {}) }

        assertEveryButtonWholeInsideTheBar()
        assertEquals(setOf("선택 해제 (12)"), reachableLabels())
    }

    private fun showInvertibleTopBarAt(width: Dp, fontScale: Float = 1f, onInvert: () -> Unit = {}) = showAt(width, fontScale) {
        SelectionTopBar(selectionMode = true, count = 12, onSelect = {}, onExit = {}, onSelectAll = {}, onInvert = onInvert)
    }

    @Test
    fun selectionTopBar_withInvert_showsItBetweenSelectAllAndExit() {
        var inverted = 0
        showInvertibleTopBarAt(360.dp) { inverted++ }

        assertEveryButtonWholeInsideTheBar()
        val inBar = composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }.map(::labelOf)
        assertEquals(listOf("전체 선택", "반전", "선택 해제 (12)"), inBar)
        composeTestRule.onNodeWithText("반전").performClick()
        assertEquals(1, inverted)
    }

    @Test
    fun selectionTopBar_withInvertInThePhoneLandscapeStrip_keepsAllThreeWhole() {
        showInvertibleTopBarAt(92.dp)

        assertEveryButtonWholeInsideTheBar()
        assertEquals(setOf("전체 선택", "반전", "선택 해제 (12)"), reachableLabels())
        val tops = composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot.top }
        assertEquals(2, tops.distinct().size)
    }

    @Test
    fun selectionTopBar_withInvertAndLargeText_keepsAllThreeWhole() {
        showInvertibleTopBarAt(200.dp, fontScale = 2f)

        assertEveryButtonWholeInsideTheBar()
        assertEquals(setOf("전체 선택", "반전", "선택 해제 (12)"), reachableLabels())
    }

    @Test
    fun transferBar_saysHowManyAreMovedOrCopied_andReportsTheChosenButton() {
        val chosen = mutableListOf<String>()
        showAt(360.dp) {
            Column {
                TransferBar(count = 2, move = true, onConfirm = { chosen += "move" }, onCancel = { chosen += "keep" })
                TransferBar(count = 3, move = false, onConfirm = { chosen += "copy" }, onCancel = {})
            }
        }

        composeTestRule.onNodeWithText("옮길 항목 2개").assertExists()
        composeTestRule.onNodeWithText("복사할 항목 3개").assertExists()
        composeTestRule.onNodeWithText("여기로 이동").performClick()
        composeTestRule.onNodeWithText("여기에 복사").performClick()
        composeTestRule.onAllNodesWithText("취소")[0].performClick()

        assertEquals(listOf("move", "copy", "keep"), chosen)
    }

    @Test
    fun transferBar_inThePhoneLandscapeStrip_keepsBothButtonsWhole() {
        showAt(96.dp, fontScale = 1.3f) { TransferBar(count = 12, move = true, onConfirm = {}, onCancel = {}) }

        assertEveryButtonWholeInsideTheBar()
        assertEquals(setOf("여기로 이동", "취소"), reachableLabels())
    }

    @Test
    fun aScreenCanSayWhatDeleteDeletes() {
        composeTestRule.setContent { SelectionBottomBar(true, {}, {}, {}, {}, {}, deleteLabel = "파일 삭제") }

        composeTestRule.onNodeWithText("파일 삭제").assertExists()
        composeTestRule.onNodeWithText("삭제").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w384dp-h854dp-480dpi")
    fun conflictDialog_saysWhatClashesAndWhatEachChoiceDoes() {
        composeTestRule.setContent {
            ConflictDialog(
                name = "many",
                applyRemaining = false,
                onApplyRemainingChange = {},
                onSkip = {},
                onAutoRename = {},
                onReplace = {},
                onCancel = {},
            )
        }

        composeTestRule.onNodeWithText("‘many’ 항목이 이 폴더에 이미 있습니다", substring = true).assertExists()
        listOf("건너뛰기:", "자동 이름 변경:", "덮어쓰기:", "취소:").forEach { choice ->
            composeTestRule.onNodeWithText(choice, substring = true).assertExists()
        }
    }

    @Test
    @Config(qualifiers = "w384dp-h854dp-480dpi")
    fun conflictDialog_onAPhone_keepsEveryChoiceWhole() {
        composeTestRule.setContent {
            ConflictDialog(
                name = "counter_720p.mp4",
                applyRemaining = false,
                onApplyRemainingChange = {},
                onSkip = {},
                onAutoRename = {},
                onReplace = {},
                onCancel = {},
            )
        }
        composeTestRule.waitForIdle()

        val smallest = with(composeTestRule.density) { SMALLEST_BUTTON_FACE.toPx() }
        val buttons = composeTestRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        buttons.forEach { node -> assertTrue("${labelOf(node)} is ${node.boundsInRoot.width}px wide", node.boundsInRoot.width >= smallest - 0.5f) }
        assertEveryButtonLabelOnOneLine()
        assertEquals(setOf("남은 충돌에 적용", "건너뛰기", "자동 이름 변경", "덮어쓰기", "취소"), buttons.map(::labelOf).toSet() - "")
    }

    @Test
    @Config(qualifiers = "w384dp-h854dp-480dpi")
    fun screenshot_selectionBarsInThePhoneLandscapeStrip() {
        showAt(96.dp) {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface {
                    Column {
                        SelectionTopBar(selectionMode = true, count = 12, onSelect = {}, onExit = {}, onSelectAll = {})
                        SelectionTopBar(selectionMode = true, count = 12, onSelect = {}, onExit = {})
                        SelectionTopBar(selectionMode = false, count = 0, onSelect = {}, onExit = {})
                        SelectionBottomBar(true, {}, {}, {}, {}, {}, share = emptyList())
                        TransferBar(count = 12, move = true, onConfirm = {}, onCancel = {})
                    }
                }
            }
        }
        composeTestRule.onNodeWithTag(BAR).captureRoboImage("src/test/screenshots/SelectionBars_phone_landscape_strip.png")
    }

    @Test
    @Config(qualifiers = "w384dp-h854dp-480dpi")
    fun screenshot_selectionBarOnAPhonePortraitSideWithItsMenuOpen() {
        val photo = tempFolder.newFile("a.jpg")
        showAt(311.dp) {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                Surface {
                    SelectionBottomBar(true, {}, {}, {}, {}, {}, share = listOf(FileOperationSource.Local(photo)))
                }
            }
        }
        composeTestRule.onNodeWithContentDescription(MORE).performClick()
        composeTestRule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/SelectionBottomBar_phone_portrait_more.png")
    }

    @Test
    @Config(qualifiers = "w384dp-h854dp-480dpi")
    fun screenshot_conflictDialogOnAPhone() = captureConflictDialog("src/test/screenshots/ConflictDialog_phone.png")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-240dpi")
    fun screenshot_conflictDialogOnATablet() = captureConflictDialog("src/test/screenshots/ConflictDialog_tablet.png")

    private fun captureConflictDialog(path: String) {
        composeTestRule.setContent {
            ClipTheme(darkTheme = false, dynamicColor = false) {
                ConflictDialog(
                    name = "counter_720p.mp4",
                    applyRemaining = true,
                    onApplyRemainingChange = {},
                    onSkip = {},
                    onAutoRename = {},
                    onReplace = {},
                    onCancel = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(path)
    }

}

private class TestSelectionAction(
    override val id: String,
    override val order: Int = 0,
    private val applies: suspend (List<FileOperationSource>) -> Boolean = { true },
    private val onClick: (List<FileOperationSource>) -> Unit = {},
) : SelectionAction {
    override val icon = ClipIcons.Tag

    @Composable
    override fun label() = id

    override suspend fun appliesTo(sources: List<FileOperationSource>) = applies(sources)

    @Composable
    override fun rememberOnClick() = onClick
}

private const val BAR = "bar"
private const val TIMEOUT_MS = 5_000L
private val REGISTERED_ACTIONS = listOf("태그", "배우", "이름 바꾸기", "압축에 추가", "GIF로 저장", "음성 추출", "병합")
private const val MORE = "더보기"
private val SMALLEST_BUTTON_FACE = 40.dp
private val BOTTOM_ACTIONS = setOf("공유", "복사", "이동", "ZIP", "삭제", "정보")
private val READ_ONLY_ACTIONS = setOf("공유", "복사", "ZIP", "정보")

private class StatCountingFile(path: String, private val stats: AtomicInteger) : File(path) {
    override fun isDirectory(): Boolean {
        stats.incrementAndGet()
        return super.isDirectory()
    }
}
