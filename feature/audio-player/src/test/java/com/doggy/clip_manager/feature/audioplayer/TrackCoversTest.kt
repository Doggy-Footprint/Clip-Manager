package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

internal fun picture(color: Int, width: Int = 32, height: Int = 32): ByteArray = ByteArrayOutputStream().also { out ->
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, out)
}.toByteArray()

internal fun fileOf(name: String, bytes: ByteArray) = File(appContext.cacheDir, name).apply { writeBytes(bytes) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TrackCoversTest {
    private val bed = AudioTestBed()
    private val covers = bed.covers
    private val fingerprint = bed.identified(audio("lesson.mp3"))

    private fun choose(file: File, target: String = fingerprint) {
        covers.choose(target, FileOperationSource.Local(file))
        awaitUntil { covers.change.value != CoverChange.RUNNING }
    }

    private fun coverPath(target: String = fingerprint) = runBlocking { bed.fileInfo.observe(target).first().coverPath }

    private fun colors(): List<Int> = runBlocking { covers.imagesOf(coverPath()) }.map { BitmapFactory.decodeFile(it.path).getPixel(0, 0) }

    @Test
    fun choosingAnImage_keepsItsOwnCopyAsTheCover() {
        val image = fileOf("red.png", picture(Color.RED))

        choose(image)
        image.delete()

        assertEquals(listOf(Color.RED), colors())
        assertEquals(CoverChange.NONE, covers.change.value)
    }

    @Test
    fun choosingAZip_keepsEveryImageInNaturalOrderAcrossFolders() {
        choose(
            zipOf(
                "covers.zip",
                "10.png" to picture(Color.BLUE),
                "2.png" to picture(Color.GREEN),
                "1/front.png" to picture(Color.RED),
                "readme.txt" to "not an image".toByteArray(),
            ),
        )

        assertEquals(listOf(Color.RED, Color.GREEN, Color.BLUE), colors())
    }

    @Test
    fun aLargePicture_isKeptSmaller() {
        choose(fileOf("large.png", picture(Color.RED, width = 3000, height = 1500)))

        val kept = BitmapFactory.decodeFile(coverPath())
        assertEquals(1500 to 750, kept.width to kept.height)
    }

    @Test
    fun aFileWithoutAnyImage_failsAndKeepsTheCover() {
        choose(fileOf("red.png", picture(Color.RED)))
        val before = coverPath()

        listOf(
            fileOf("text.png", "text".toByteArray()),
            fileOf("broken.zip", "text".toByteArray()),
            zipOf("texts.zip", "readme.txt" to "text".toByteArray()),
        ).forEach {
            choose(it)

            assertEquals(it.name, CoverChange.FAILED, covers.change.value)
            assertEquals(before, coverPath())
            covers.failureShown()
            assertEquals(CoverChange.NONE, covers.change.value)
        }
    }

    @Test
    fun aNewCover_removesTheOldPictures() {
        choose(fileOf("red.png", picture(Color.RED)))
        val old = File(checkNotNull(coverPath()))

        choose(fileOf("blue.png", picture(Color.BLUE)))

        assertEquals(listOf(Color.BLUE), colors())
        assertFalse(old.exists())
    }

    @Test
    fun picturesAnotherFileStillUses_stay() {
        choose(fileOf("red.png", picture(Color.RED)))
        val shared = checkNotNull(coverPath())
        val copy = bed.identified(audio("copy.mp3"))
        runBlocking { bed.fileInfo.setCover(copy, shared) }

        choose(fileOf("blue.png", picture(Color.BLUE)))

        assertTrue(File(shared).exists())
        assertEquals(shared, coverPath(copy))
    }

    @Test
    fun clearing_removesTheCoverAndItsPictures() {
        choose(fileOf("red.png", picture(Color.RED)))
        val old = File(checkNotNull(coverPath()))

        covers.clear(fingerprint)
        awaitUntil { covers.change.value == CoverChange.NONE && !old.exists() }

        assertNull(coverPath())
    }

    @Test
    fun aCoverSetElsewhere_showsAsOnePictureAndIsNeverDeleted() {
        val folder = File(appContext.cacheDir, "pictures").apply { mkdirs() }
        val chosen = File(folder, "chosen.png").apply { writeBytes(picture(Color.RED)) }
        File(folder, "other.png").writeBytes(picture(Color.BLUE))
        runBlocking { bed.fileInfo.setCover(fingerprint, chosen.path) }
        assertEquals(listOf(Color.RED), colors())

        choose(fileOf("green.png", picture(Color.GREEN)))

        assertTrue(chosen.exists())
    }

    @Test
    fun aCoverFileThatIsGone_showsNothing() {
        runBlocking { bed.fileInfo.setCover(fingerprint, "/sdcard/gone.png") }

        assertEquals(emptyList<Int>(), colors())
    }

    private fun clearCoverStoredAs(path: String) {
        runBlocking { bed.fileInfo.setCover(fingerprint, path) }
        covers.clear(fingerprint)
        awaitUntil { covers.change.value != CoverChange.RUNNING }
        assertNull(coverPath())
    }

    private fun coverOfAnotherTrack(): File {
        val other = bed.identified(audio("other.mp3"))
        choose(fileOf("red.png", picture(Color.RED)), target = other)
        return File(checkNotNull(coverPath(other)))
    }

    @Test
    fun clearingACoverWhosePathClimbsOutOfTheCoverFolder_keepsTheOtherCovers() {
        val other = coverOfAnotherTrack()

        clearCoverStoredAs(File(appContext.noBackupFilesDir, "audio_covers/../cover.png").path)

        assertTrue(other.exists())
    }

    @Test
    fun clearingACoverThatNamesAnotherTracksFolderDifferently_keepsThatCover() {
        val other = coverOfAnotherTrack()

        clearCoverStoredAs("${other.parent}/./missing.png")
        clearCoverStoredAs("${other.parent}/missing.png")

        assertTrue(other.exists())
    }

    @Test
    fun clearingACoverWithAnImpossiblePath_onlyForgetsIt() {
        clearCoverStoredAs("${appContext.noBackupFilesDir}/audio_covers/a\u0000b/cover.png")

        assertEquals(CoverChange.NONE, covers.change.value)
    }
}
