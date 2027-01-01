package com.doggy.clip_manager.ui

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.extension.IncomingFile
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.ui.fakes.SharedFilesProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [29],
    qualifiers = "w1280dp-h800dp-land-mdpi",
    shadows = [ShadowNativePlayer::class],
)
@OptIn(ExperimentalTestApi::class)
class OpenFromOtherAppsTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule(effectContext = StandardTestDispatcher())

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val activities = mutableListOf<ActivityController<MainActivity>>()

    @Before
    fun setUp() {
        ShadowNativePlayer.playing = false
        ShadowNativePlayer.openedPaths.clear()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        Robolectric.buildContentProvider(SharedFilesProvider::class.java).create(SharedFilesProvider.AUTHORITY)
        SharedFilesProvider.revokeAll()
    }

    @After
    fun finish() {
        activities.forEach { it.pause().stop().destroy() }
    }

    @Test
    fun chatAttachment_opensInTheTextViewer() {
        val notes = SharedFilesProvider.share("notes.txt", "text/plain", "hello from a chat app".toByteArray())

        launch(view(notes, "text/plain"))

        shows("hello from a chat app")
    }

    @Test
    fun attachmentFromAnAppThatAnswersNoQueries_opensInTheTextViewer() {
        val notes = SharedFilesProvider.share("notes.txt", "text/plain", "hello from a bare provider".toByteArray(), answersQueries = false)

        launch(view(notes, "text/plain"))

        shows("hello from a bare provider")
    }

    @Test
    fun attachmentThatDoesNotArrive_doesNotBlockTheNextOne() {
        val arrival = CountDownLatch(1)
        val stuck = SharedFilesProvider.share("stuck.txt", "text/plain", "stuck attachment".toByteArray(), opensAfter = arrival)
        val next = SharedFilesProvider.share("next.txt", "text/plain", "next attachment".toByteArray())
        val activity = launch(view(stuck, "text/plain"))
        compose.waitRunningMain(TIMEOUT_MS) { "stuck.txt" in SharedFilesProvider.filesOpened }
        try {
            activity.newIntent(view(next, "text/plain"))

            shows("next attachment")
        } finally {
            arrival.countDown()
            compose.waitRunningMain(TIMEOUT_MS) { "stuck.txt" in SharedFilesProvider.namesRead }
        }
    }

    @Test
    fun chatVideo_playsTheSharedBytes() {
        val bytes = ByteArray(4096) { it.toByte() }
        val clip = SharedFilesProvider.share("clip.mp4", "video/mp4", bytes)

        launch(view(clip, "video/mp4"))

        compose.waitRunningMain(TIMEOUT_MS) { ShadowNativePlayer.openedPaths.isNotEmpty() }
        assertArrayEquals(bytes, File(ShadowNativePlayer.openedPaths.single()).readBytes())
    }

    @Test
    fun filePath_playsThatPath() {
        val video = File(Environment.getExternalStorageDirectory().apply { mkdirs() }, "counter_720p.mp4").apply { writeBytes(ByteArray(1)) }

        launch(view(Uri.fromFile(video), "video/mp4"))

        compose.waitRunningMain(TIMEOUT_MS) { ShadowNativePlayer.openedPaths.isNotEmpty() }
        assertEquals(listOf(video.canonicalPath), ShadowNativePlayer.openedPaths)
    }

    @Test
    fun filePathIntoTheAppsPrivateFiles_isRefused() {
        val secret = privateFile()

        launch(view(Uri.fromFile(secret), "text/plain"))

        refuses()
    }

    @Test
    fun filePathClimbingOutOfStorage_isRefused() {
        val secret = privateFile()
        val storage = Environment.getExternalStorageDirectory().apply { mkdirs() }.canonicalFile
        val climb = generateSequence(storage) { it.parentFile }.count() - 1
        val escape = File(storage, "../".repeat(climb) + secret.canonicalPath.removePrefix("/"))

        launch(view(Uri.fromFile(escape), "text/plain"))

        refuses()
    }

    @Test
    fun ourOwnHandoffUriPointingAtPrivateFiles_isRefused() {
        val secret = privateFile()

        launch(view(Uri.parse("content://${app.packageName}.handoff/root${secret.canonicalPath}"), "text/plain"))

        refuses()
    }

    @Test
    fun secondIntent_replacesTheOpenViewer() {
        val first = SharedFilesProvider.share("first.txt", "text/plain", "first attachment".toByteArray())
        val second = SharedFilesProvider.share("second.txt", "text/plain", "second attachment".toByteArray())
        val activity = launch(view(first, "text/plain"))
        shows("first attachment")

        activity.newIntent(view(second, "text/plain"))

        shows("second attachment")
        compose.onNode(hasText("first attachment")).assertDoesNotExist()
    }

    @Test
    fun intentOverSettings_showsTheViewer() {
        val activity = launch(Intent(app, MainActivity::class.java))
        compose.onNode(hasText(SETTINGS) and isSelectable()).performClick()
        compose.waitForIdle()

        activity.newIntent(view(SharedFilesProvider.share("notes.txt", "text/plain", "opened over settings".toByteArray()), "text/plain"))

        shows("opened over settings")
    }

    @Test
    fun zipNamedDirectly_switchesToTheFilesTabInsteadOfToasting() {
        val activity = launch(Intent(app, MainActivity::class.java))
        compose.onNode(hasText(VIDEOS) and isSelectable()).performClick()
        compose.waitForIdle()

        activity.newIntent(view(SharedFilesProvider.share("photos.zip", "application/zip", ByteArray(8)), "application/zip"))

        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasText(FILES) and isSelectable() and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun unsupportedType_toastsAndOpensNothing() {
        val blob = SharedFilesProvider.share("blob.bin", "application/octet-stream", ByteArray(8))

        launch(view(blob, "application/octet-stream"))

        toasts(OPEN_FAILED)
        compose.onNodeWithContentDescription(CLOSE).assertDoesNotExist()
    }

    @Test
    fun revokedAttachment_toastsInsteadOfCrashing() {
        launch(view(SharedFilesProvider.uri("attachment-gone"), "video/mp4"))

        toasts(OPEN_FAILED)
        assertEquals(emptyList<String>(), ShadowNativePlayer.openedPaths)
    }

    @Test
    fun restoredActivity_doesNotReopenTheIntent() {
        val notes = SharedFilesProvider.share("notes.txt", "text/plain", "before process death".toByteArray())
        val intent = view(notes, "text/plain")
        val first = launch(intent)
        shows("before process death")
        val saved = Bundle().also(first::saveInstanceState)
        first.pause().stop().destroy()
        activities.remove(first)
        SharedFilesProvider.revokeAll()

        val restored = launch(intent, saved)
        restored.newIntent(view(SharedFilesProvider.share("later.txt", "text/plain", "later attachment".toByteArray()), "text/plain"))

        shows("later attachment")
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun manifest_claimsTheMimeTypesThatOpenAViewer() {
        val filters = Shadows.shadowOf(app.packageManager)
            .getIntentFiltersForActivity(ComponentName(app, MainActivity::class.java))
            .filter { it.hasAction(Intent.ACTION_VIEW) }

        val types = filters.flatMap { filter -> (0 until filter.countDataTypes()).map(filter::getDataType) }.toSet()
        val schemes = filters.flatMap { filter -> (0 until filter.countDataSchemes()).map(filter::getDataScheme) }.toSet()

        assertEquals((IncomingFile.MIME_TYPES.keys.map { it.removeSuffix("/*") } + IncomingFile.ZIP_MIME_TYPES).toSet(), types)
        assertEquals(setOf("content", "file"), schemes)
    }

    @Test
    fun zipSentWithoutNamingTheApp_resolvesHereAndOpensTheFilesTab() {
        val shared = SharedFilesProvider.share("photos.zip", "application/zip", ByteArray(8))
        val onDisk = Uri.fromFile(File(Environment.getExternalStorageDirectory(), "photos.zip"))
        val handlers = IncomingFile.ZIP_MIME_TYPES.flatMap { type -> listOf(shared, onDisk).map { uri -> chooser(uri, type) } }

        assertEquals(List(handlers.size) { listOf(MainActivity::class.java.name) }, handlers)

        val implicit = Intent(Intent.ACTION_VIEW).setDataAndType(shared, "application/zip").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val resolved = app.packageManager.resolveActivity(implicit, 0)!!.activityInfo
        launch(implicit.setClassName(resolved.packageName, resolved.name))

        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasText(FILES) and isSelectable() and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    private fun chooser(uri: Uri, type: String): List<String> =
        app.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type), 0).map { it.activityInfo.name }

    private fun view(uri: Uri, type: String): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).setClass(app, MainActivity::class.java)

    private fun launch(intent: Intent, saved: Bundle? = null): ActivityController<MainActivity> {
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent)
        return (if (saved == null) controller.setup() else controller.setup(saved)).also(activities::add)
    }

    private fun shows(text: String) {
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText(text, substring = true)).assertIsDisplayed()
    }

    private fun privateFile(): File = File(app.filesDir, "secret.txt").apply { writeText(SECRET) }

    private fun refuses() {
        toasts(OPEN_FAILED)
        compose.waitForIdle()
        compose.onNode(hasText(SECRET, substring = true)).assertDoesNotExist()
    }

    private fun toasts(text: String) {
        compose.waitRunningMain(TIMEOUT_MS) { ShadowToast.getTextOfLatestToast() == text }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val SETTINGS = "설정"
        const val FILES = "파일"
        const val VIDEOS = "동영상"
        const val CLOSE = "뒤로"
        const val OPEN_FAILED = "이 파일을 열 수 없습니다"
        const val SECRET = "app private settings"
    }
}
