package com.doggy.clip_manager.core.handoff

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileHandoffTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val handoff by lazy { FileHandoff(activity) }

    private fun startedChooser(): Intent {
        val started = checkNotNull(shadowOf(activity).nextStartedActivity) { "no activity was started" }
        assertEquals(Intent.ACTION_CHOOSER, started.action)
        return started
    }

    private fun Intent.target(): Intent = checkNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_INTENT, Intent::class.java))

    private fun Intent.stream(): Uri = checkNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))

    private fun Intent.grantsRead(): Boolean = flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0

    private fun Intent.clipUris(): List<Uri> = clipData?.let { clip -> (0 until clip.itemCount).map { clip.getItemAt(it).uri } }.orEmpty()

    private fun read(uri: Uri): ByteArray = checkNotNull(app.contentResolver.openInputStream(uri)).use { it.readBytes() }

    private fun opens(uri: Uri): Boolean = try {
        read(uri)
        true
    } catch (e: FileNotFoundException) {
        false
    }

    private fun column(uri: Uri, name: String): String? =
        app.contentResolver.query(uri, arrayOf(name), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    private fun displayName(uri: Uri): String? = column(uri, OpenableColumns.DISPLAY_NAME)

    private fun zipOf(vararg entries: Pair<String, ByteArray>): File = tempFolder.newFile("entries.zip").also { archive ->
        ZipOutputStream(archive.outputStream()).use { zip ->
            entries.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    @Test
    fun share_oneLocalFile_sendsItsContentUriWithTheExtensionsMimeType_andGrantsRead() = runTest {
        val clip = tempFolder.newFile("clip.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        handoff.share(listOf(FileOperationSource.Local(clip)))

        val chooser = startedChooser()
        val target = chooser.target()
        assertEquals(Intent.ACTION_SEND, target.action)
        assertEquals("video/mp4", target.type)
        val stream = target.stream()
        assertEquals("content", stream.scheme)
        assertEquals("${app.packageName}.handoff", stream.authority)
        assertArrayEquals(byteArrayOf(1, 2, 3), read(stream))
        assertTrue(target.grantsRead())
        assertTrue(chooser.grantsRead())
        assertEquals(listOf(stream), target.clipUris())
        assertEquals("공유", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE).toString())
    }

    @Test
    fun share_severalFiles_sendsThemAllInOneMultipleIntent_typedByWhatTheyShare() = runTest {
        val photo = tempFolder.newFile("a.jpg").apply { writeBytes(byteArrayOf(1)) }
        val drawing = tempFolder.newFile("b.png").apply { writeBytes(byteArrayOf(2)) }
        val song = tempFolder.newFile("c.mp3").apply { writeBytes(byteArrayOf(3)) }

        handoff.share(listOf(FileOperationSource.Local(photo), FileOperationSource.Local(drawing)))
        val images = startedChooser().target()
        handoff.share(listOf(FileOperationSource.Local(photo), FileOperationSource.Local(song)))
        val mixed = startedChooser().target()

        assertEquals(Intent.ACTION_SEND_MULTIPLE, images.action)
        assertEquals("image/*", images.type)
        val streams = checkNotNull(IntentCompat.getParcelableArrayListExtra(images, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(listOf(byteArrayOf(1).toList(), byteArrayOf(2).toList()), streams.map { read(it).toList() })
        assertEquals(streams, images.clipUris())
        assertTrue(images.grantsRead())
        assertEquals("*/*", mixed.type)
    }

    @Test
    fun share_aMediaStoreUri_passesItThroughUnchanged() = runTest {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_0042.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        }
        val uri = checkNotNull(app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))

        handoff.share(listOf(FileOperationSource.Content(uri.toString(), "IMG_0042.jpg")))

        val target = startedChooser().target()
        assertEquals(uri, target.stream())
        assertEquals("image/jpeg", target.type)
        assertTrue(target.grantsRead())
    }

    @Test
    fun share_anEntryInsideAnArchive_extractsItUnderItsOwnName() = runTest {
        val archive = tempFolder.newFile("comics.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("vol1/page.png"))
            zip.write(byteArrayOf(9, 8, 7))
            zip.closeEntry()
        }

        handoff.share(listOf(FileOperationSource.Archived(archive, "vol1/page.png")))

        val target = startedChooser().target()
        assertEquals("image/png", target.type)
        assertArrayEquals(byteArrayOf(9, 8, 7), read(target.stream()))
        assertEquals("page.png", displayName(target.stream()))
    }

    @Test
    fun openWith_viewsTheFileThroughAChooser_withReadGranted() = runTest {
        val book = tempFolder.newFile("manual.pdf").apply { writeBytes(byteArrayOf(5)) }

        handoff.openWith(FileOperationSource.Local(book))

        val chooser = startedChooser()
        val target = chooser.target()
        assertEquals(Intent.ACTION_VIEW, target.action)
        assertEquals("application/pdf", target.type)
        assertArrayEquals(byteArrayOf(5), read(checkNotNull(target.data)))
        assertTrue(target.grantsRead())
        assertTrue(chooser.grantsRead())
        assertEquals("다른 앱으로 열기", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE).toString())
    }

    @Test
    fun openWith_aFileTheDeviceHasNoTypeFor_fallsBackToItsViewerKind() = runTest {
        val script = tempFolder.newFile("build.gradle")

        handoff.openWith(FileOperationSource.Local(script))

        assertEquals("text/plain", startedChooser().target().type)
    }

    @Test
    fun theApp_declaresThatItMayAskForInstalls_soAPackageInstallerAcceptsAnApkItOpens() {
        val requested = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()

        assertTrue(Manifest.permission.REQUEST_INSTALL_PACKAGES in requested)
    }

    @Test
    fun openWith_anApk_offersItToInstallersAsAPackageArchive() = runTest {
        val apk = tempFolder.newFile("probe.apk")

        handoff.openWith(FileOperationSource.Local(apk))

        assertEquals("application/vnd.android.package-archive", startedChooser().target().type)
    }

    @Test
    fun share_moreFilesThanOneHandoffCanCarry_showsAToastAndStartsNothing() = runTest {
        val folder = tempFolder.newFolder("a folder whose name is long enough to make every shared path a realistic length")
        val many = (1..1500).map { FileOperationSource.Local(File(folder, "VID_20240101_120000_$it.mp4")) }

        handoff.share(many)

        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("파일이 너무 많아 한 번에 공유할 수 없습니다", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun share_aFewHundredFiles_stillOpensTheShareSheet() = runTest {
        val folder = tempFolder.newFolder("a folder whose name is long enough to make every shared path a realistic length")
        val some = (1..300).map { FileOperationSource.Local(File(folder, "VID_20240101_120000_$it.mp4")) }

        handoff.share(some)

        val streams = IntentCompat.getParcelableArrayListExtra(startedChooser().target(), Intent.EXTRA_STREAM, Uri::class.java)
        assertEquals(300, streams?.size)
        assertFalse(ShadowToast.shownToastCount() > 0)
    }

    @Test
    fun noAppToHandleIt_showsAToastInsteadOfCrashing() = runTest {
        shadowOf(app).checkActivities(true)
        val clip = tempFolder.newFile("clip.mp4")

        handoff.openWith(FileOperationSource.Local(clip))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("이 파일을 열 수 있는 앱이 없습니다", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun anArchiveEntryThatCannotBeRead_showsAToastAndStartsNothing() = runTest {
        val notAnArchive = File(tempFolder.root, "broken.zip").apply { writeText("not a zip") }

        handoff.share(listOf(FileOperationSource.Archived(notAnArchive, "page.png")))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("파일을 다른 앱에 넘길 수 없습니다", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun anArchiveCopyThatFailsWithARuntimeException_showsAToastInsteadOfCrashing() = runTest {
        val archive = zipOf("a.png" to byteArrayOf(1), "b.png" to byteArrayOf(2))

        handoff.share(listOf(FileOperationSource.Archived(archive, "")))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("파일을 다른 앱에 넘길 수 없습니다", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun aCancelledHandoff_staysCancelledWithoutAToast() = runTest {
        val archive = zipOf("a.png" to byteArrayOf(1))

        val sharing = launch {
            cancel()
            handoff.share(listOf(FileOperationSource.Archived(archive, "a.png")))
        }
        sharing.join()

        assertTrue(sharing.isCancelled)
        assertNull(ShadowToast.getTextOfLatestToast())
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun share_anArchiveEntryLargerThanTheHeap_streamsItIntoTheCopy() = runTest {
        val size = Runtime.getRuntime().maxMemory() + MIB
        val archive = tempFolder.newFile("movies.zip")
        ZipOutputStream(archive.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("movie.mp4"))
            val chunk = ByteArray(MIB.toInt())
            var left = size
            while (left > 0) {
                val count = minOf(left, MIB).toInt()
                zip.write(chunk, 0, count)
                left -= count
            }
            zip.closeEntry()
        }

        handoff.share(listOf(FileOperationSource.Archived(archive, "movie.mp4")))

        assertEquals(size.toString(), column(startedChooser().target().stream(), OpenableColumns.SIZE))
    }

    @Test
    fun aHandoff_removesArchiveCopiesPastTheirLifetime_andKeepsRecentOnesAnotherAppMayStillRead() = runTest {
        val archive = zipOf("a.png" to byteArrayOf(1), "b.png" to byteArrayOf(2), "c.png" to byteArrayOf(3))
        handoff.share(listOf(FileOperationSource.Archived(archive, "a.png"), FileOperationSource.Archived(archive, "b.png")))
        val old = checkNotNull(IntentCompat.getParcelableArrayListExtra(startedChooser().target(), Intent.EXTRA_STREAM, Uri::class.java))
        val dayAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        File(app.cacheDir, "handoff").walk().forEach { it.setLastModified(dayAgo) }

        handoff.openWith(FileOperationSource.Archived(archive, "c.png"))
        val recent = checkNotNull(startedChooser().target().data)
        handoff.openWith(FileOperationSource.Archived(archive, "a.png"))
        val current = checkNotNull(startedChooser().target().data)

        assertEquals(listOf(false, false), old.map(::opens))
        assertArrayEquals(byteArrayOf(3), read(recent))
        assertArrayEquals(byteArrayOf(1), read(current))
    }

    private companion object {
        const val MIB = 1024L * 1024L
    }
}
