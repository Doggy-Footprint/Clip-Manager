package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.feature.videoplayer.FakeExporter
import com.doggy.clip_manager.feature.videoplayer.contentsOf
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus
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
import org.robolectric.shadows.ShadowToast
import java.io.File

private const val TIMEOUT_MS = 5_000L
private const val RUNNING = "MP3 저장 중"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-480dpi")
class ExportFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val exporter = FakeExporter()
    private val pending = PendingFiles(context)
    private val jobs = ExportJobs(exporter, pending) {}
    private val messages = mutableListOf<String>()
    private lateinit var start: (ExportRequest) -> Boolean

    @After
    fun stopTheWork() = jobs.cancel()

    private fun show() {
        val exports = ExportViewModel(jobs, pending, context)
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                start = rememberStartExport(exports)
                ExportFlow(exports) { messages += it }
            }
        }
        rule.waitForIdle()
    }

    private fun video(name: String): File = temp.newFile(name).apply { writeText("video") }

    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun startMp3(vararg sources: File): Boolean = rule.runOnIdle { start(ExportRequest(ExportFormat.MP3, sources.toList())) }

    private fun awaitMessage(): String {
        rule.waitRunningMain(TIMEOUT_MS) { messages.isNotEmpty() && !shows(RUNNING) }
        return messages.single()
    }

    @Test
    fun aSavedFile_isNamedInTheMessage() {
        show()

        assertTrue(startMp3(video("clip.mp4")))

        assertEquals("clip.mp3 파일을 저장했습니다", awaitMessage())
        assertEquals(ExportService::class.java.name, shadowOf(rule.activity.application).nextStartedService.component?.className)
    }

    @Test
    fun aVideoWithoutSound_saysSo() {
        exporter.write = FakeExporter.saveHalfAndEndWith(ExportStatus.NOTHING_TO_EXPORT)
        show()

        startMp3(video("silent.mp4"))

        assertEquals("소리가 없는 동영상입니다", awaitMessage())
    }

    @Test
    fun aScene_isSavedWithoutADialogOverTheVideo_andNamedInTheMessage() {
        exporter.write = FakeExporter::saveHalfUntilStopped
        show()

        rule.runOnIdle { start(ExportRequest(ExportFormat.JPG, listOf(video("clip.mp4")), positionMs = 65_000)) }
        rule.waitRunningMain(TIMEOUT_MS) { jobs.progress.value?.fraction == 0.5f }
        rule.waitForIdle()
        assertFalse(shows("장면 저장 중"))
        jobs.cancel()
        assertEquals("취소했습니다", awaitMessage())

        messages.clear()
        exporter.write = FakeExporter::saveEverything
        rule.runOnIdle { start(ExportRequest(ExportFormat.JPG, listOf(File(temp.root, "clip.mp4")), positionMs = 65_000)) }
        assertEquals("clip_00-01-05.jpg 파일을 저장했습니다", awaitMessage())
    }

    @Test
    fun aSceneThatCannotBeRead_saysSo() {
        exporter.write = FakeExporter.saveHalfAndEndWith(ExportStatus.UNREADABLE)
        show()

        rule.runOnIdle { start(ExportRequest(ExportFormat.JPG, listOf(video("clip.mp4")))) }

        assertEquals("파일을 읽을 수 없습니다", awaitMessage())
    }

    @Test
    fun aFolder_reportsHowManyWereSavedSkippedAndFailed() {
        val folder = temp.newFolder("album")
        listOf("1.wav", "2.wav", "3.mp4", "4.mp4", "4.mp3").forEach { File(folder, it).writeText("x") }
        exporter.write = { source, target, monitor ->
            if (source.name == "3.mp4") ExportStatus.UNREADABLE else FakeExporter.saveEverything(source, target, monitor)
        }
        show()

        startMp3(folder)

        assertEquals("MP3 2개 저장, 이미 있는 1개 건너뜀, 1개 실패", awaitMessage())
    }

    @Test
    fun cancel_stopsTheWorkAndLeavesTheFolderAsItWas() {
        exporter.write = FakeExporter::saveHalfUntilStopped
        show()
        startMp3(video("clip.mp4"))
        rule.waitRunningMain(TIMEOUT_MS) { shows("clip.mp4") }

        rule.onNodeWithText("취소").performClick()

        assertEquals("취소했습니다", awaitMessage())
        assertEquals(mapOf("clip.mp4" to "video"), contentsOf(temp.root))
    }

    @Test
    fun continuingInTheBackground_hidesTheDialog_andAnotherRequestBringsItBack() {
        exporter.write = FakeExporter::saveHalfUntilStopped
        show()
        startMp3(video("clip.mp4"))
        rule.waitRunningMain(TIMEOUT_MS) { shows(RUNNING) }

        rule.onNodeWithText("백그라운드에서 계속").performClick()
        rule.waitRunningMain(TIMEOUT_MS) { !shows(RUNNING) }
        assertEquals(emptyList<String>(), messages)

        assertEquals(false, startMp3(video("other.mp4")))
        rule.waitRunningMain(TIMEOUT_MS) { shows(RUNNING) }
        assertEquals("다른 파일을 저장하고 있습니다. 끝난 뒤에 다시 하세요", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun openingTheApp_deletesWhatAKilledExportLeftBehind() {
        video("clip.mp4")
        PendingFiles(context).use(temp.root) { leftover ->
            leftover.writeText("half")

            show()

            rule.waitRunningMain(TIMEOUT_MS) { !leftover.exists() }
        }
        assertEquals(mapOf("clip.mp4" to "video"), contentsOf(temp.root))
    }
}
