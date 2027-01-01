package com.doggy.clip_manager.feature.backup

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.doggy.clip_manager.core.data.operation.UserFacingException
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class BackupScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val browser = TestPart("browser", "browser settings")
    private val gallery = TestPart("gallery", "gallery records")
    private val install = Install(browser, gallery).apply { metadata.exported = FILLED_METADATA }
    private lateinit var documents: TestDocuments
    private var picked: Uri? = null
    private val asked = mutableListOf<Pair<Any, Any?>>()
    private var reloads = 0

    private val pickerOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                asked += contract to input
                dispatchResult(requestCode, picked)
            }
        }
    }

    @Before
    fun installDocuments() {
        documents = TestDocuments.install()
    }

    private fun show(shown: Install = install) {
        val viewModel = shown.viewModel()
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickerOwner) {
                ClipTheme(dynamicColor = false) {
                    Column { BackupControls(viewModel) }
                    BackupDialogs(viewModel, onMerged = { reloads++ })
                }
            }
        }
    }

    private fun choose(button: String, document: Uri?) {
        picked = document
        rule.onNodeWithText(button).performClick()
    }

    private fun awaitText(text: String) {
        rule.waitRunningMain(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun assertRow(label: String, amount: String) = rule.onNode(hasText(label) and hasText(amount)).assertExists()

    @Test
    fun export_asksForAJsonFileNamedAfterTodayAndSaysThatItIsSaved() {
        show()
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

        choose("내보내기", documents.create("new.json"))

        awaitText("백업 파일을 저장했습니다")
        assertEquals("clip-manager-backup-$today.json", asked.single().second)
        assertTrue(asked.single().first is ActivityResultContracts.CreateDocument)
        assertTrue(BackupJson.read(documents.file("new.json").inputStream()) is ReadBackup.Readable)
        rule.onNodeWithText("확인").performClick()
        rule.onAllNodesWithText("백업 파일을 저장했습니다").assertCountEquals(0)
    }

    @Test
    fun leavingThePicker_doesNothing() {
        show()

        choose("내보내기", null)
        choose("가져오기", null)
        rule.waitForIdle()

        rule.onNodeWithText("내보내기").assertIsEnabled()
        rule.onAllNodesWithText("확인").assertCountEquals(0)
    }

    @Test
    fun whileExporting_theButtonsAreOffAndTheProgressIsShown() {
        val mayContinue = CompletableDeferred<Unit>()
        gallery.beforeExport = { mayContinue.await() }
        show()

        choose("내보내기", documents.create("new.json"))

        awaitText("내보내는 중…")
        rule.onNodeWithText("내보내기").assertIsNotEnabled()
        rule.onNodeWithText("가져오기").assertIsNotEnabled()
        mayContinue.complete(Unit)
        awaitText("백업 파일을 저장했습니다")
        rule.onAllNodesWithText("내보내는 중…").assertCountEquals(0)
    }

    @Test
    fun anExportWithoutOnePart_namesThePartAndTheReason() {
        gallery.exportFailure = UserFacingException("갤러리를 읽을 수 없습니다")
        show()

        choose("내보내기", documents.create("new.json"))

        awaitText("백업 파일을 저장했지만 아래 정보는 담지 못했습니다")
        rule.onNodeWithText("gallery: 갤러리를 읽을 수 없습니다").assertIsDisplayed()
    }

    @Test
    fun anExportThatFails_saysWhyAndWarnsAboutABrokenFile() {
        val document = documents.create("old.json", "an earlier backup")
        documents.runOutOfSpace("old.json", afterBytes = 10, times = 2)
        show()

        choose("내보내기", document)

        awaitText("백업 파일을 저장하지 못했습니다")
        rule.onNodeWithText("저장 공간이 부족합니다").assertIsDisplayed()
        rule.onNodeWithText("고른 파일은 쓰다가 멈춰 백업으로 쓸 수 없습니다. 지우고 다시 내보내세요").assertIsDisplayed()
    }

    @Test
    fun import_showsWhatTheBackupHoldsAndMergesAfterTheUserConfirms() {
        val document = documents.create("backup.json")
        runBlocking { install.exporter.export(document) }
        val new = Install(TestPart("browser", "untouched"))
        show(new)

        choose("가져오기", document)

        awaitText("앱 설정")
        assertRow("태그", "2개")
        assertRow("북마크", "3개")
        assertRow("기능별 설정과 정보", "1개")
        rule.onAllNodesWithText("병합 그룹").assertCountEquals(0)
        rule.onNodeWithText("이 앱에 없는 기능의 정보는 건너뜁니다: gallery").assertExists()
        assertEquals(emptyList<String>(), new.metadata.imported)
        assertEquals(0, reloads)

        rule.onAllNodesWithText("가져오기")[1].performClick()

        awaitText("백업을 가져왔습니다")
        rule.onNodeWithText("파일에 붙은 정보는 목록을 열어 파일을 다시 확인한 뒤에 보입니다").assertExists()
        rule.onNodeWithText("이 앱에 없는 기능의 정보는 건너뜁니다: gallery").assertExists()
        assertEquals(listOf(FILLED_METADATA), new.metadata.imported)
        rule.waitRunningMain(5_000) { reloads == 1 }
    }

    @Test
    fun cancellingTheConfirmation_mergesNothing() {
        val document = documents.create("backup.json")
        runBlocking { install.exporter.export(document) }
        show()

        choose("가져오기", document)
        awaitText("취소")
        rule.onNodeWithText("취소").performClick()
        rule.waitForIdle()

        rule.onAllNodesWithText("취소").assertCountEquals(0)
        assertEquals(emptyList<String>(), install.metadata.imported)
        assertEquals(emptyList<String>(), browser.imported)
        assertEquals(0, reloads)
    }

    @Test
    fun aBackupThatMissesAPart_saysSoBeforeTheImport() {
        gallery.exportFailure = UserFacingException("갤러리를 읽을 수 없습니다")
        val document = documents.create("backup.json")
        runBlocking { install.exporter.export(document) }
        show()

        choose("가져오기", document)

        awaitText("백업할 때 담지 못한 정보가 있습니다: gallery")
    }

    @Test
    fun anImportWithAFailedPart_namesItNextToTheReason() {
        val document = documents.create("backup.json")
        runBlocking { install.exporter.export(document) }
        gallery.importFailure = UserFacingException("갤러리 백업이 아닌 내용입니다")
        show()

        choose("가져오기", document)
        awaitText("취소")
        rule.onAllNodesWithText("가져오기")[1].performClick()

        awaitText("백업을 가져왔지만 아래 정보는 합치지 못했습니다")
        rule.onNodeWithText("gallery: 갤러리 백업이 아닌 내용입니다").assertIsDisplayed()
        assertEquals(listOf("browser settings"), browser.imported)
    }

    @Test
    fun aFileThatIsNotABackup_isRefusedWithoutAConfirmation() {
        show()

        choose("가져오기", documents.create("list.json", "[\"milk\"]"))

        awaitText("이 앱에서 만든 백업 파일이 아닙니다")
        rule.onNodeWithText("아무것도 바꾸지 않았습니다").assertIsDisplayed()
        rule.onAllNodesWithText("취소").assertCountEquals(0)
        assertFalse(install.metadata.imported.isNotEmpty())
        assertEquals(0, reloads)
    }
}
