package com.doggy.clip_manager.feature.pickdocument

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.testing.compose.createEmptyComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.io.FileNotFoundException
import java.util.concurrent.CountDownLatch

private const val TIMEOUT_MS = 5_000L
private const val BUTTON = "외부 파일"
private const val OPENING = "파일 여는 중"
private const val CANCEL = "취소"
private const val UNSUPPORTED = "이 앱이 열 수 없는 형식의 파일입니다"
private const val UNREADABLE = "파일을 읽지 못했습니다. 저장소 앱이나 인터넷 연결을 확인하세요"
private const val NO_PICKER = "파일을 고를 수 있는 앱이 없습니다"

internal class AppWithPicker : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val documents = viewModel { PickedDocumentViewModel(application, createSavedStateHandle(), DocumentChecker(application)) }
            ClipTheme(dynamicColor = false) {
                Button(onClick = rememberDocumentPicker(documents)) { Text(PickDocumentAction().label()) }
                PickedDocument(documents)
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class PickDocumentTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var cloud: CloudDocuments
    private lateinit var app: ActivityController<AppWithPicker>
    private val answer = CountDownLatch(1)

    @Before
    fun setUp() {
        cloud = CloudDocuments.install()
        launch()
    }

    @After
    fun finish() {
        answer.countDown()
        leave()
    }

    private fun launch(saved: Bundle? = null) {
        app = Robolectric.buildActivity(AppWithPicker::class.java)
        if (saved == null) app.setup() else app.setup(saved)
        compose.waitForIdle()
    }

    private fun leave() {
        app.pause().stop().destroy()
    }

    private fun restartAfterProcessDeath() {
        val saved = Bundle().also(app::saveInstanceState)
        leave()
        launch(saved)
    }

    private fun tapButton(): Int {
        compose.onNodeWithText(BUTTON).performClick()
        compose.waitForIdle()
        return shadowOf(app.get()).nextStartedActivityForResult.requestCode
    }

    private fun answerPicker(request: Int, document: Uri?) {
        val result = if (document == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        compose.runOnUiThread { app.get().activityResultRegistry.dispatchResult(request, result, document?.let { Intent().setData(it) }) }
    }

    private fun pick(document: Uri?) = answerPicker(tapButton(), document)

    private fun nextOpened(): Intent? =
        generateSequence { shadowOf(app.get()).nextStartedActivity }.firstOrNull { it.action != Intent.ACTION_OPEN_DOCUMENT }

    private fun assertHandedOver(document: Uri) {
        var started: Intent? = null
        compose.waitRunningMain(TIMEOUT_MS) { nextOpened()?.also { started = it } != null }
        val view = checkNotNull(started)
        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals(document, view.data)
        assertEquals(app.get().componentName, view.component)
        compose.onAllNodesWithText(OPENING).assertCountEquals(0)
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    private fun assertRefused(reason: String) {
        compose.waitRunningMain(TIMEOUT_MS) { ShadowToast.getTextOfLatestToast() == reason }
        compose.waitForIdle()
        assertNull(nextOpened())
        compose.onAllNodesWithText(OPENING).assertCountEquals(0)
    }

    private fun awaitOpeningDialog(shown: Boolean = true) =
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodesWithText(OPENING).fetchSemanticsNodes().isNotEmpty() == shown }

    @Test
    fun button_asksAndroidForOneReadableFileOfAnyType() {
        compose.onNodeWithText(BUTTON).performClick()
        compose.waitForIdle()

        val asked = shadowOf(app.get()).nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, asked.action)
        assertEquals("*/*", asked.type)
        assertArrayEquals(arrayOf("*/*"), asked.getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
        assertTrue(asked.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals(0, asked.flags)
    }

    @Test
    fun pickedFile_isOpenedLikeAFileFromAnotherApp() {
        val document = cloud.hold("보고서.pdf", "application/pdf")

        pick(document)

        assertHandedOver(document)
    }

    @Test
    fun leavingThePicker_opensNothing() {
        pick(null)
        compose.waitForIdle()

        assertNull(nextOpened())
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun noAppAnswers_saysSo() {
        shadowOf(app.get().application).checkActivities(true)

        compose.onNodeWithText(BUTTON).performClick()

        assertRefused(NO_PICKER)
    }

    @Test
    fun unsupportedType_isRefusedWithoutFetchingTheFile() {
        pick(cloud.hold("setup.exe", "application/octet-stream"))

        assertRefused(UNSUPPORTED)
        assertEquals(0, cloud.opened.size)
    }

    @Test
    fun fileWithoutAUsefulType_isRecognisedByItsNameWithForbiddenCharacters() {
        val document = cloud.hold("강의 1/2: \"요약\"?.MKV", "application/octet-stream")

        pick(document)

        assertHandedOver(document)
    }

    @Test
    fun fileWithoutAName_isRecognisedByItsType() {
        val document = cloud.hold(null, "image/png")

        pick(document)

        assertHandedOver(document)
    }

    @Test
    fun fileThatIsGone_saysThatItCannotBeRead() {
        cloud.beforeOpening = { throw FileNotFoundException("gone") }

        pick(cloud.hold("trip.mp4", "video/mp4"))

        assertRefused(UNREADABLE)
    }

    @Test
    fun storageAppThatBreaks_saysThatItCannotBeReadInsteadOfCrashing() {
        cloud.beforeOpening = { throw IllegalStateException("signed out") }

        pick(cloud.hold("trip.mp4", "video/mp4"))

        assertRefused(UNREADABLE)
    }

    @Test
    fun slowFile_showsThatItIsOpeningUntilItAnswers() {
        cloud.beforeOpening = answer::await
        val document = cloud.hold("trip.mp4", "video/mp4")

        pick(document)
        awaitOpeningDialog()
        answer.countDown()

        assertHandedOver(document)
    }

    @Test
    fun cancelledSlowFile_staysClosedWhenTheAnswerComesLater() {
        cloud.beforeOpening = answer::await
        pick(cloud.hold("trip.mp4", "video/mp4"))
        awaitOpeningDialog()

        compose.onNodeWithText(CANCEL).performClick()

        awaitOpeningDialog(shown = false)
        assertTrue(cloud.opened.single()?.isCanceled == true)
        answer.countDown()
        cloud.beforeOpening = {}
        val next = cloud.hold("notes.txt", "text/plain")
        pick(next)
        assertHandedOver(next)
        assertNull(nextOpened())
    }

    @Test
    fun fileChosenAfterTheAppWasKilledBehindThePicker_opens() {
        val document = cloud.hold("보고서.pdf", "application/pdf")
        val request = tapButton()

        restartAfterProcessDeath()
        answerPicker(request, document)

        assertHandedOver(document)
    }

    @Test
    fun slowFile_isAskedForAgainAfterTheAppWasKilled() {
        cloud.beforeOpening = answer::await
        val document = cloud.hold("trip.mp4", "video/mp4")
        pick(document)
        awaitOpeningDialog()

        restartAfterProcessDeath()
        answer.countDown()

        assertHandedOver(document)
    }

    @Test
    fun openedFile_isNotOpenedAgainAfterTheAppWasKilled() {
        val document = cloud.hold("보고서.pdf", "application/pdf")
        pick(document)
        assertHandedOver(document)

        restartAfterProcessDeath()

        assertNull(nextOpened())
        assertEquals(1, cloud.opened.size)
    }
}
