package com.doggy.clip_manager.feature.cleanup

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SIDE = "side"
private const val STORAGE = "/storage/emulated/0"
private const val NOON_OF_2026_12_03 = 1_796_266_800_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class DuplicatesScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val trip = group(
        1_250,
        "DCIM/Camera/VID_20261203.mp4",
        "Movies/여행/2026년 여름 제주도 가족 여행 원본 영상 편집 전 최종본.mp4",
        "Download/VID_20261203 (1).mp4",
    )
    private val comic = group(140, "Comics/전집 1권.cbz", "전집 1권.cbz")
    private val found = DuplicatesState(phase = ScanPhase.Finished, found = listOf(trip, comic), unreadable = 2)

    private fun group(megabytes: Long, vararg paths: String) =
        GroupChoice(DuplicateGroup(paths.map { FileCopy(File(STORAGE, it), megabytes * MEGABYTE, NOON_OF_2026_12_03, identity = it) }))

    private fun DuplicatesState.marked(): DuplicatesState = changing { if (it.group === trip.group) it.markAllButSuggested() else it }

    private fun capture(name: String, width: Dp, height: Dp, state: DuplicatesState, dark: Boolean = false) {
        compose.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                CompositionLocalProvider(LocalThumbnailLoader provides shadedThumbnails) {
                    Surface(Modifier.size(width, height).testTag(SIDE)) {
                        DuplicatesScreen(
                            state = state,
                            onBack = {},
                            onScan = {},
                            onStop = {},
                            onToggle = {},
                            onMarkAllButSuggested = {},
                            onUnmarkAll = {},
                            onDelete = {},
                            onOpen = {},
                            folderOf = { it.parent.orEmpty().removePrefix(STORAGE).trim('/') },
                            openFile = null,
                            compact = width < COMPACT_BELOW,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/Duplicates_$name.png")
    }

    @Test
    fun foundCopies_onAPhone() = capture("phone", 287.dp, 720.dp, found)

    @Test
    fun markedCopies_onAPhoneInTheDark() = capture("marked_dark", 287.dp, 720.dp, found.marked(), dark = true)

    @Test
    fun markedCopies_inTheNarrowStrip() = capture("strip_marked", 96.dp, 720.dp, found.marked())

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun markedCopies_overTheWholeTablet() = capture("tablet_full", 1180.dp, 776.dp, found.marked())

    @Test
    fun scanUnderWay_onAPhone() =
        capture("scanning", 287.dp, 420.dp, DuplicatesState(phase = ScanPhase.Running(percent = 37), found = listOf(comic)))

    @Test
    fun nothingFound_onAPhone() = capture("none", 287.dp, 320.dp, DuplicatesState(phase = ScanPhase.Finished))

    private companion object {
        val COMPACT_BELOW = 120.dp
    }
}
