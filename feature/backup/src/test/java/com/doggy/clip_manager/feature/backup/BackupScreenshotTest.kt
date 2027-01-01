package com.doggy.clip_manager.feature.backup

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.UserFacingException
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class BackupScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val deviceZone = TimeZone.getDefault()
    private val browser = TestPart("browser")
    private val gallery = TestPart("gallery")
    private val viewModel = Install(browser, gallery).viewModel()
    private lateinit var documents: TestDocuments

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"))
        documents = TestDocuments.install()
    }

    @After
    fun restoreZone() = TimeZone.setDefault(deviceZone)

    private fun check(parts: Map<String, String>, missingParts: List<String> = emptyList()) {
        val document = documents.create("backup.json")
        val backup = Backup(1_766_732_400_000, FILLED_METADATA, SavedSettings(), parts, missingParts)
        documents.file("backup.json").outputStream().use { BackupJson.write(backup, it) }
        viewModel.check(document)
        rule.waitRunningMain(5_000) { viewModel.state.value !is BackupState.Working }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, dark: Boolean = false) {
        rule.setContent {
            ClipTheme(darkTheme = dark, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) { BackupControls(viewModel) }
                    BackupDialogs(viewModel, onMerged = {})
                }
            }
        }
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/Backup_$name.png")
    }

    @Test
    fun section_portrait() = capture("section")

    @Test
    fun confirmation_portrait() {
        check(mapOf("browser" to "", "gallery" to ""))
        capture("confirmation")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun confirmationWithSkippedAndMissingParts_landscapeDark() {
        check(mapOf("browser" to "", "later-feature" to ""), missingParts = listOf("gallery"))
        capture("confirmation_landscape_dark", dark = true)
    }

    @Test
    fun resultWithAFailedPart_portraitDark() {
        gallery.importFailure = UserFacingException("갤러리 백업을 읽을 수 없습니다. 파일이 잘렸거나 손상됐습니다.")
        check(mapOf("browser" to "", "gallery" to ""))
        viewModel.merge((viewModel.state.value as CheckResult.Ready).backup)
        rule.waitRunningMain(5_000) { viewModel.state.value !is BackupState.Working }
        capture("result_dark", dark = true)
    }
}
