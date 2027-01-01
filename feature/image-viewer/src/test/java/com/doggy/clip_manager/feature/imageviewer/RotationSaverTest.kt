package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteOrder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RotationSaverTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val camera by lazy { temp.newFolder("camera") }

    private val photo get() = File(camera, "photo.jpg")

    private fun stored(bytes: ByteArray): ByteArray {
        photo.writeBytes(bytes)
        assertTrue(photo.setLastModified(SHOT_AT))
        return bytes
    }

    private fun save(quarters: Int, saver: RotationSaver = RotationSaver(context)) = runBlocking { saver.save(photo, quarters) }

    private fun orientationOf(file: File) = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)

    private fun assertSamePixels(before: ByteArray) {
        val original = BitmapFactory.decodeByteArray(before, 0, before.size)
        assertTrue("pixels changed", original.sameAs(BitmapFactory.decodeFile(photo.path)))
    }

    private fun assertOnlyThePhotoIsThere() = assertEquals(listOf("photo.jpg"), camera.list().orEmpty().asList())

    private fun assertRefused(before: ByteArray, saver: RotationSaver = RotationSaver(context)) {
        assertThrows(IOException::class.java) { save(1, saver) }
        assertOnlyThePhotoIsThere()
        assertArrayEquals(before, photo.readBytes())
        assertEquals(SHOT_AT, photo.lastModified())
    }

    @Test
    fun aTurn_isAddedToEveryOrientationTheFileCanHave_mirroredOnesIncluded() {
        for (start in NEXT_CLOCKWISE.keys) {
            var expected = start
            for (quarters in 1..3) {
                expected = NEXT_CLOCKWISE.getValue(expected)
                val before = stored(cameraPhoto(start))

                save(quarters)

                assertEquals("$quarters quarters from $start", expected, orientationOf(photo))
                assertSamePixels(before)
                assertOnlyThePhotoIsThere()
            }
        }
    }

    @Test
    fun aTurn_changesNothingButTheOrientationValue_andTurningBackRestoresTheFile() {
        for (order in listOf(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)) {
            val before = stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL, order))

            save(1)

            val after = photo.readBytes()
            assertEquals(before.size, after.size)
            assertEquals("$order", 1, before.indices.count { before[it] != after[it] })
            assertEquals("$order", ExifInterface.ORIENTATION_ROTATE_90, orientationOf(photo))

            save(3)

            assertArrayEquals("$order", before, photo.readBytes())
        }
    }

    @Test
    fun aPhotoWhoseTagsNameNoOrientation_getsOne_andKeepsTheRest() {
        for (order in listOf(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)) {
            val before = stored(cameraPhoto(orientation = null, order))

            save(1)

            val tags = ExifInterface(photo.path)
            assertEquals(ExifInterface.ORIENTATION_ROTATE_90, orientationOf(photo))
            assertEquals(PHOTO_TAKEN_AT, tags.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            assertEquals(PHOTO_MAKE, tags.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals(PHOTO_MODEL, tags.getAttribute(ExifInterface.TAG_MODEL))
            val place = FloatArray(2)
            assertTrue(tags.getLatLong(place))
            assertEquals(PHOTO_LATITUDE, place[0].toDouble(), 0.001)
            assertEquals(PHOTO_LONGITUDE, place[1].toDouble(), 0.001)
            assertArrayEquals(PHOTO_MAKER_NOTE, tags.getAttributeBytes(ExifInterface.TAG_MAKER_NOTE))
            assertTrue(photo.readBytes().toString(Charsets.ISO_8859_1).contains(PHOTO_LENS))
            assertSamePixels(before)
        }
    }

    @Test
    fun aPhotoWithoutTags_getsTheOrientationAfterItsJfifHeader_andKeepsEveryByte() {
        val before = stored(plainJpeg())

        save(1)

        val after = photo.readBytes().asList()
        val jfif = before.endOfJfif()
        assertEquals(ExifInterface.ORIENTATION_ROTATE_90, orientationOf(photo))
        assertEquals(before.asList().take(jfif), after.take(jfif))
        assertEquals(before.asList().drop(jfif), after.takeLast(before.size - jfif))
        assertSamePixels(before)
    }

    @Test
    fun aSavedPhoto_isStampedLaterThanBefore_evenWhenItsClockRanAhead() {
        stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))
        val ahead = System.currentTimeMillis() / 1_000 * 1_000 + 3_600_000
        assertTrue(photo.setLastModified(ahead))

        save(1)
        val first = photo.lastModified()
        save(1)

        assertTrue(first > ahead)
        assertTrue(photo.lastModified() > first)
    }

    @Test
    fun whenTheStorageFillsUp_thePhotoStaysAndNothingIsLeft() {
        val before = stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))

        for (room in listOf(0, 10, 400, before.size / 2, before.size - 1)) {
            val full = saverWriting { target ->
                AlteringOutput(target) { written, bytes -> if (written + bytes.size > room) throw IOException("no space left") else bytes }
            }
            assertRefused(before, full)
        }
    }

    @Test
    fun whenTheTagsAreDamaged_thePhotoStaysAndNothingIsLeft() {
        val beyondTheEnd = cameraTiff(ByteOrder.LITTLE_ENDIAN, listOf(1)).also { it[6] = 0x7F }
        val noByteOrder = cameraTiff(ByteOrder.LITTLE_ENDIAN, listOf(1)).also { it[0] = 0 }
        for (damaged in listOf(beyondTheEnd, noByteOrder, ByteArray(3))) {
            assertRefused(stored(plainJpeg().withExif(damaged)))
        }
    }

    @Test
    fun whenTheTagsHaveNoRoomForAnOrientation_thePhotoStaysAndNothingIsLeft() {
        val full = cameraTiff(ByteOrder.LITTLE_ENDIAN, emptyList()).copyOf(65_535 - 8)

        assertRefused(stored(plainJpeg().withExif(full)))
    }

    @Test
    fun whenTheFileIsNoJpeg_itStaysAndNothingIsLeft() {
        assertRefused(stored("GIF89a and more".toByteArray()))
    }

    @Test
    fun whenTheCopyReadsBackWrong_thePhotoStaysAndNothingIsLeft() {
        val before = stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))

        assertRefused(before, saverWritingPixels { bytes -> bytes.also { it[it.size - 20] = (it[it.size - 20] + 1).toByte() } })
        assertRefused(before, saverWritingPixels { bytes -> bytes.copyOf(bytes.size - 100) })
    }

    @Test
    fun whenReadersWouldStillSeeTheOldOrientation_thePhotoStaysAndNothingIsLeft() {
        assertRefused(stored(plainJpeg().withExif(cameraTiff(ByteOrder.LITTLE_ENDIAN, listOf(1, 1)))))
    }

    @Test
    fun whenThePhotoIsChangedMeanwhile_theOtherChangeStays() {
        stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))
        val edited = plainJpeg(width = 64, height = 64)
        val saver = saverWriting { target ->
            object : FileOutputStream(target) {
                override fun close() {
                    super.close()
                    photo.writeBytes(edited)
                }
            }
        }

        assertThrows(IOException::class.java) { save(1, saver) }

        assertArrayEquals(edited, photo.readBytes())
        assertOnlyThePhotoIsThere()
    }

    @Test
    fun whenTheCopyCannotTakeThePlaceOfThePhoto_thePhotoStaysAndNothingIsLeft() {
        val before = stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))

        assertRefused(before, RotationSaver(context, ::FileOutputStream) { _, _ -> false })
    }

    @Test
    fun aCopyLeftByAKilledApp_isDeletedOnTheNextStart_andThePhotoStays() {
        val before = stored(cameraPhoto(ExifInterface.ORIENTATION_NORMAL))
        val killed = RotationSaver(context, ::FileOutputStream) { _, _ ->
            assertEquals(2, camera.list().orEmpty().size)
            runBlocking { RotationSaver(context).discardLeftovers() }
            assertOnlyThePhotoIsThere()
            false
        }

        assertThrows(IOException::class.java) { save(1, killed) }

        assertArrayEquals(before, photo.readBytes())
    }

    private fun saverWriting(open: (File) -> FileOutputStream) = RotationSaver(context, open, File::renameTo)

    private fun saverWritingPixels(alter: (ByteArray) -> ByteArray) =
        saverWriting { target -> AlteringOutput(target) { written, bytes -> if (written == 0) bytes else alter(bytes) } }

    private class AlteringOutput(target: File, private val alter: (written: Int, bytes: ByteArray) -> ByteArray) : FileOutputStream(target) {
        private var written = 0

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            val altered = alter(written, bytes.copyOfRange(offset, offset + length))
            written += length
            super.write(altered, 0, altered.size)
        }
    }

    private companion object {
        const val SHOT_AT = 1_700_000_000_000L

        val NEXT_CLOCKWISE = mapOf(1 to 6, 6 to 3, 3 to 8, 8 to 1, 2 to 7, 7 to 4, 4 to 5, 5 to 2)
    }
}
