package com.doggy.clip_manager.feature.backup

import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.data.backup.MetadataImport
import com.doggy.clip_manager.core.data.operation.UserFacingException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupExportTest {
    private lateinit var documents: TestDocuments
    private val browser = TestPart("browser", "browser settings")
    private val gallery = TestPart("gallery", "gallery records")
    private val install = Install(browser, gallery).apply { metadata.exported = FILLED_METADATA }
    private val withoutMetadata = Install(browser, metadataBackup = UnreadableMetadata)

    @Before
    fun installDocuments() {
        documents = TestDocuments.install()
    }

    private fun backupIn(name: String) = BackupJson.read(documents.file(name).inputStream())

    private fun savedIn(name: String) = (backupIn(name) as ReadBackup.Readable).backup

    private fun cachedFiles() = RuntimeEnvironment.getApplication().cacheDir.walk().filter { it.isFile }.map { it.name }.toList()

    @Test
    fun aPartThatFails_isNamedInTheResultAndInTheFile() = runBlocking {
        gallery.exportFailure = UserFacingException("갤러리를 읽을 수 없습니다")
        browser.exportFailure = IllegalStateException("closed")

        val result = install.exporter.export(documents.create("new.json")) as ExportResult.Saved

        assertEquals(
            listOf("browser" to "알 수 없는 오류가 발생했습니다", "gallery" to "갤러리를 읽을 수 없습니다"),
            result.failures.map { it.partId to it.reason },
        )
        assertEquals(FILLED_METADATA, savedIn("new.json").metadata)
        assertEquals(emptyMap<String, String>(), savedIn("new.json").parts)
        assertEquals(listOf("browser", "gallery"), savedIn("new.json").missingParts)
    }

    @Test
    fun aShorterBackupOverALongerFile_replacesAllOfIt() = runBlocking {
        val document = documents.create("old.json", "x".repeat(100_000))

        install.exporter.export(document)

        assertEquals(FILLED_METADATA, savedIn("old.json").metadata)
        assertEquals(emptyList<String>(), cachedFiles())
    }

    @Test
    fun informationThatCannotBeRead_removesTheEmptyNewFile() = runBlocking {
        val result = withoutMetadata.exporter.export(documents.create("new.json")) as ExportResult.NotSaved

        assertEquals("정보를 읽을 수 없습니다" to false, result.reason to result.leavesBrokenFile)
        assertFalse(documents.file("new.json").exists())
        assertEquals(emptyList<String>(), cachedFiles())
    }

    @Test
    fun informationThatCannotBeRead_leavesTheChosenFileAsItWas() = runBlocking {
        val result = withoutMetadata.exporter.export(documents.create("old.json", "an earlier backup")) as ExportResult.NotSaved

        assertFalse(result.leavesBrokenFile)
        assertEquals("an earlier backup", documents.file("old.json").readText())
    }

    @Test
    fun aDiskThatFillsUp_removesTheHalfWrittenNewFile() = runBlocking {
        val document = documents.create("new.json")
        documents.runOutOfSpace("new.json", afterBytes = 100)

        val result = install.exporter.export(document) as ExportResult.NotSaved

        assertEquals("저장 공간이 부족합니다" to false, result.reason to result.leavesBrokenFile)
        assertFalse(documents.file("new.json").exists())
        assertEquals(emptyList<String>(), cachedFiles())
    }

    @Test
    fun aDiskThatFillsUp_putsTheEarlierContentBack() = runBlocking {
        val document = documents.create("old.json", "an earlier backup")
        documents.runOutOfSpace("old.json", afterBytes = 100)

        val result = install.exporter.export(document) as ExportResult.NotSaved

        assertFalse(result.leavesBrokenFile)
        assertEquals("an earlier backup", documents.file("old.json").readText())
    }

    @Test
    fun aHalfWrittenNewFileThatCannotBeRemoved_isEmptied() = runBlocking {
        val document = documents.create("new.json")
        documents.deletable = false
        documents.runOutOfSpace("new.json", afterBytes = 100)

        val result = install.exporter.export(document) as ExportResult.NotSaved

        assertFalse(result.leavesBrokenFile)
        assertEquals(0L, documents.file("new.json").length())
    }

    @Test
    fun aFileThatCannotBePutBack_isReportedAsBrokenAndIsNotImportable() = runBlocking {
        val document = documents.create("old.json", "an earlier backup")
        documents.runOutOfSpace("old.json", afterBytes = 10, times = 2)

        val result = install.exporter.export(document) as ExportResult.NotSaved

        assertTrue(result.leavesBrokenFile)
        assertTrue(backupIn("old.json") is ReadBackup.Refused)
    }

    @Test
    fun aDocumentThatCannotBeRead_isNotTouched() = runBlocking {
        val document = documents.create("gone.json")
        documents.file("gone.json").delete()

        val result = install.exporter.export(document) as ExportResult.NotSaved

        assertEquals("고른 파일을 읽지 못했습니다" to false, result.reason to result.leavesBrokenFile)
        assertFalse(documents.file("gone.json").exists())
    }

    @Test
    fun leavingTheScreenDuringAnExport_stillWritesTheWholeFile() = runBlocking {
        val document = documents.create("new.json")
        val reached = CompletableDeferred<Unit>()
        val mayContinue = CompletableDeferred<Unit>()
        gallery.beforeExport = {
            reached.complete(Unit)
            mayContinue.await()
        }
        val export = launch(Dispatchers.Default) { install.exporter.export(document) }
        reached.await()

        export.cancel()
        mayContinue.complete(Unit)
        export.join()

        assertEquals(mapOf("browser" to "browser settings", "gallery" to "gallery records"), savedIn("new.json").parts)
        assertEquals(emptyList<String>(), savedIn("new.json").missingParts)
    }

    @Test
    fun twoPartsWithOneId_areRefusedInsteadOfLosingOne() {
        assertThrows(IllegalStateException::class.java) { Install(TestPart("same"), TestPart("same")).exporter }
    }

    private object UnreadableMetadata : MetadataBackup {
        override suspend fun export(): String = throw UserFacingException("정보를 읽을 수 없습니다")

        override suspend fun import(json: String): MetadataImport = throw UserFacingException("정보를 저장할 수 없습니다")
    }
}
