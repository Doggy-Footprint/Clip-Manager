package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.feature.videoplayer.contentsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PendingFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pending = PendingFiles(context)

    private fun nextStartOfTheApp() = PendingFiles(context)

    private fun movies(): File = temp.newFolder("movies").also { File(it, "clip.mp4").writeText("video") }

    private val untouched = mapOf("clip.mp4" to "video")

    @Test
    fun workThatThrows_leavesOnlyTheSource() {
        val movies = movies()

        assertThrows(IOException::class.java) {
            pending.use(movies) { unfinished ->
                unfinished.writeText("half")
                throw IOException("disk went away")
            }
        }

        assertEquals(untouched, contentsOf(movies))
    }

    @Test
    fun aFileLeftByAKilledApp_isDeletedOnTheNextStart() {
        val movies = movies()

        pending.use(movies) { unfinished ->
            unfinished.writeText("half")
            nextStartOfTheApp().discardLeftovers()
            assertEquals(untouched, contentsOf(movies))
        }
    }

    @Test
    fun aFileThatIsBeingWritten_survivesTheCleanup() {
        val movies = movies()

        pending.use(movies) { unfinished ->
            unfinished.writeText("half")
            pending.discardLeftovers()
            assertTrue(unfinished.exists())
        }
    }

    @Test
    fun aLeftoverOnAMissingCard_isDeletedOnceTheCardIsBack() {
        val movies = movies()
        val away = File(temp.root, "away")

        pending.use(movies) { unfinished ->
            unfinished.writeText("half")
            assertTrue(movies.renameTo(away))
            nextStartOfTheApp().discardLeftovers()
            assertEquals(2, contentsOf(away).size)

            assertTrue(away.renameTo(movies))
            nextStartOfTheApp().discardLeftovers()
            assertEquals(untouched, contentsOf(movies))
        }
    }

    @Test
    fun aDamagedRecordThatNamesAUserFile_deletesNothing() {
        val movies = movies()
        pending.use(movies) {}
        val journal = File(context.noBackupFilesDir, "pending-exports")
        assertEquals(emptyMap<String, String>(), contentsOf(journal))
        File(journal, "record").writeText(File(movies, "clip.mp4").path)

        nextStartOfTheApp().discardLeftovers()

        assertEquals(untouched, contentsOf(movies))
        assertEquals(emptyMap<String, String>(), contentsOf(journal))
    }

    @Test
    fun aTakenName_getsANumber_evenWhenOnlyTheLetterCaseDiffers() {
        val movies = movies()
        File(movies, "Clip.MP3").writeText("old")
        val finished = File(movies, "finished").apply { writeText("new") }

        val saved = saveUnderFreeName(finished, movies, "clip.mp3", skipIfTaken = false)

        assertEquals("clip (2).mp3", saved?.name)
        assertEquals(untouched + mapOf("Clip.MP3" to "old", "clip (2).mp3" to "new"), contentsOf(movies))
    }

    @Test
    fun aFileThatAppearsAfterTheFolderWasListed_isNeverOverwritten() {
        val movies = movies()
        val finished = File(movies, "finished").apply { writeText("new") }
        val listedBefore = namesIn(movies)
        File(movies, "clip.mp3").writeText("from another app")

        assertEquals(null, saveUnderFreeName(finished, movies, "clip.mp3", skipIfTaken = true, taken = listedBefore.toMutableSet()))
        assertEquals("from another app", File(movies, "clip.mp3").readText())

        val saved = saveUnderFreeName(finished, movies, "clip.mp3", skipIfTaken = false, taken = listedBefore)

        assertEquals("clip (2).mp3", saved?.name)
        assertEquals(untouched + mapOf("clip.mp3" to "from another app", "clip (2).mp3" to "new"), contentsOf(movies))
    }

    @Test
    fun aTakenName_isSkippedOnRequest() {
        val movies = movies()
        File(movies, "clip.mp3").writeText("old")
        val finished = File(movies, "finished").apply { writeText("new") }

        assertEquals(null, saveUnderFreeName(finished, movies, "clip.mp3", skipIfTaken = true))

        assertEquals("old", File(movies, "clip.mp3").readText())
        assertFalse(File(movies, "clip (2).mp3").exists())
    }
}
