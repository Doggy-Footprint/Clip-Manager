package com.doggy.clip_manager.feature.network

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SIDE = "side"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class NetworkScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val zone = TimeZone.getDefault()
    private val longName = "2023년 가을 제주도 가족 여행에서 드론으로 찍은 아주 긴 이름의 영상 원본.mp4"
    private val entries = listOf(
        RemoteEntry("여름 휴가", isFolder = true, modifiedMillis = 1_705_248_000_000L),
        RemoteEntry("IMG_0001.jpg", isFolder = false, sizeBytes = 3_400_000L, modifiedMillis = 1_705_248_000_000L),
        RemoteEntry(longName, isFolder = false, sizeBytes = 4_800_000_000L, modifiedMillis = 1_705_248_000_000L),
        RemoteEntry("녹음.m4a", isFolder = false, sizeBytes = 920_000L, modifiedMillis = 1_705_248_000_000L),
        RemoteEntry("계약서.pdf", isFolder = false, sizeBytes = 120_000L, modifiedMillis = 1_705_248_000_000L),
    )

    @Before
    fun readDatesInOneZone() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private fun sourceOf(entry: RemoteEntry) = FileOperationSource.Content("content://com.example.network/nas-id/${entry.name}", entry.name)

    private fun show(width: Dp, height: Dp, dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) { Surface(Modifier.size(width, height).testTag(SIDE), content = content) }
        }
        compose.waitForIdle()
    }

    private fun save(name: String) = compose.onNodeWithTag(SIDE).captureRoboImage("src/test/screenshots/Network_$name.png")

    private fun captureServers(name: String, width: Dp, height: Dp, saved: SavedServers, dark: Boolean = false) {
        show(width, height, dark) { ServerListScreen(saved, compact = width < COMPACT_BELOW, {}, {}, {}, {}, {}) }
        save(name)
    }

    private fun captureFolder(
        name: String,
        width: Dp,
        height: Dp,
        folder: FolderState,
        dark: Boolean = false,
        open: RemoteEntry? = null,
        selected: List<RemoteEntry> = emptyList(),
    ) {
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
        val gridState = LazyGridState()
        show(width, height, dark) {
            FolderScreen(
                title = "사진",
                location = "거실 NAS",
                folder = folder,
                sourceOf = ::sourceOf,
                gridState = gridState,
                compact = width < COMPACT_BELOW,
                openRequest = open?.let { OpenRequest.File(sourceOf(it)) },
                operations = operations,
                actions = FolderActions({}, {}, {}, {}, {}, {}, {}),
            )
        }
        if (selected.isNotEmpty()) compose.runOnUiThread { operations.selectAll(selected.map(::sourceOf)) }
        compose.waitForIdle()
        save(name)
    }

    private val servers = SavedServers.Readable(listOf(nasServer(), nasServer(id = "pc", name = "서재에 있는 아주 긴 이름의 Windows 데스크톱 공유 폴더", user = null)))

    @Test
    fun servers_onAPhone() = captureServers("servers", 287.dp, 320.dp, servers)

    @Test
    fun servers_inTheNarrowStrip() = captureServers("servers_strip", 96.dp, 240.dp, servers)

    @Test
    fun noServers_onAPhone() = captureServers("empty", 287.dp, 320.dp, SavedServers.Readable(emptyList()))

    @Test
    fun unreadableServers_inTheDark() = captureServers("unreadable_dark", 287.dp, 360.dp, SavedServers.Unreadable, dark = true)

    @Test
    fun folder_onAPhone() = captureFolder("folder", 287.dp, 400.dp, FolderState.Shown(entries))

    @Test
    fun selection_onAPhoneInTheDark() =
        captureFolder("selection_dark", 287.dp, 400.dp, FolderState.Shown(entries, truncated = true), dark = true, selected = entries.drop(1).take(2))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun folder_onALandscapeTabletMarksTheOpenFile() = captureFolder("tablet", 720.dp, 776.dp, FolderState.Shown(entries), open = entries[1])

    @Test
    fun folder_inTheNarrowStrip() = captureFolder("strip", 96.dp, 352.dp, FolderState.Shown(entries))

    @Test
    fun failedConnection_onAPhone() = captureFolder("failed", 287.dp, 400.dp, FolderState.Failed(RemoteFailure.LOGIN_REFUSED))

    @OptIn(ExperimentalRoborazziApi::class)
    private fun captureDialog(name: String, draft: ServerDraft, dark: Boolean = false) {
        compose.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) { Surface(Modifier.fillMaxSize()) { ServerDialog(draft, {}, {}, {}) } }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/Network_$name.png")
    }

    @Test
    fun accountForm_withAProblem() = captureDialog("form", ServerDraft(host = "192.0.2.10", problem = DraftProblem.SHARE))

    @Test
    fun guestForm_inTheDark() = captureDialog("form_guest_dark", ServerDraft(nasServer(user = null)), dark = true)

    private companion object {
        val COMPACT_BELOW = 120.dp
    }
}
