package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.core.data.operation.ArchiveListing
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

private class CountingArchives : ArchiveRepository() {
    val opened = CopyOnWriteArrayList<String>()
    var stopAt: String? = null

    override suspend fun list(archive: File, path: String, password: CharArray?): ArchiveListing {
        opened += archive.name
        if (archive.name == stopAt) throw CancellationException("the tab was left")
        return super.list(archive, path, password)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceArchiveSourceTest {
    private val archives = CountingArchives()
    private val settings = TestAppSettingsRepository()
    private val root = File(appContext.cacheDir, "voice").apply { mkdirs() }
    private val sound = "sound".toByteArray()

    private fun source() = VoiceArchiveSource(appContext, settings, AudioTestBed(archives = archives).voices)

    private fun put(path: String, vararg entries: Pair<String, ByteArray>): File = File(root, path).also {
        it.parentFile?.mkdirs()
        zipOf("made.zip", *entries).renameTo(it)
    }

    private fun VoiceArchiveSource.audio(kind: MediaKind = MediaKind.AUDIO): List<MediaEntry> = runBlocking { query(MediaQuery(setOf(kind))) }

    private fun names(source: VoiceArchiveSource = source()) = source.audio().map { it.displayName }

    private fun chooseRoot() = runBlocking { settings.addVoiceFolder(root.path) }

    @Test
    fun onlyZipsWithAudioBelowTheVoiceFolders_areListed() {
        put("a/work.zip", "disc/01.mp3" to sound)
        put("not_voice.zip", "readme.txt" to sound)
        put(".hidden/secret.zip", "01.mp3" to sound)
        put("a/.clip_trash/gone.zip", "01.mp3" to sound)
        File(root, "plain.mp3").writeBytes(sound)

        assertEquals(emptyList<String>(), names())
        chooseRoot()

        assertEquals(listOf("work.zip"), names())
        assertEquals(emptyList<MediaEntry>(), source().audio(MediaKind.VIDEO))
    }

    @Test
    fun aListedZip_opensInTheAudioViewer() {
        val zip = put("work.zip", "01.mp3" to sound)
        chooseRoot()

        val entry = source().audio().single()

        assertEquals(zip.path, entry.filePath)
        assertEquals(MediaKind.AUDIO, entry.kind)
        assertEquals(ViewerKind.AUDIO, entry.opensAs)
        assertEquals(zip.length(), entry.sizeBytes)
        assertEquals(zip.lastModified() / 1_000, entry.dateModifiedSeconds)
        assertEquals("voice", entry.bucketName)
    }

    @Test
    fun foldersInsideEachOther_listAZipOnce() {
        put("a/work.zip", "01.mp3" to sound)
        chooseRoot()
        runBlocking { settings.addVoiceFolder(File(root, "a").path) }

        assertEquals(listOf("work.zip"), names())
    }

    @Test
    fun unchangedZips_areNotOpenedAgainEvenAfterARestart() {
        put("work.zip", "01.mp3" to sound)
        put("not_voice.zip", "readme.txt" to sound)
        chooseRoot()
        val source = source()
        names(source)
        archives.opened.clear()

        assertEquals(listOf("work.zip"), names(source))
        assertEquals(listOf("work.zip"), names(source()))

        assertEquals(emptyList<String>(), archives.opened)
    }

    @Test
    fun aChangedZip_isOpenedAgain() {
        put("work.zip", "readme.txt" to sound)
        chooseRoot()
        assertEquals(emptyList<String>(), names())

        put("work.zip", "readme.txt" to sound, "01.mp3" to sound)

        assertEquals(listOf("work.zip"), names())
    }

    @Test
    fun aDamagedZip_isNotListedAndIsOnlyTriedAgainAfterARestart() {
        put("work.zip", "01.mp3" to sound)
        File(root, "broken.zip").writeBytes(zipOf("whole.zip", "01.mp3" to sound).readBytes().also { it[it.size - 74] = 0 })
        withEntriesMarkedEncrypted(put("locked.zip", "01.mp3" to sound))
        chooseRoot()
        val source = source()

        assertEquals(listOf("work.zip"), names(source))
        archives.opened.clear()
        names(source)

        assertEquals(emptyList<String>(), archives.opened)
    }

    @Test
    fun aScanThatIsLeft_keepsWhatItAlreadyRead() {
        put("a/first.zip", "01.mp3" to sound)
        put("b/second.zip", "01.mp3" to sound)
        listOf("a", "b").forEach { runBlocking { settings.addVoiceFolder(File(root, it).path) } }
        val source = source()
        archives.stopAt = "second.zip"
        assertThrows(CancellationException::class.java) { names(source) }
        archives.stopAt = null
        archives.opened.clear()

        assertEquals(listOf("first.zip", "second.zip"), names(source))

        assertEquals(setOf("second.zip"), archives.opened.toSet())
    }

    @Test
    fun aFolderThatIsGone_listsNothing() {
        runBlocking { settings.addVoiceFolder(File(root, "gone").path) }

        assertTrue(names().isEmpty())
    }
}
