package com.doggy.clip_manager.feature.backup

import android.net.Uri
import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.data.backup.MetadataImport
import com.doggy.clip_manager.core.data.operation.UserFacingException
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupImportTest {
    private lateinit var documents: TestDocuments
    private val old = Install(TestPart("browser", "browser settings"), TestPart("gallery", "gallery records")).apply {
        metadata.exported = FILLED_METADATA
        settings.themeMode.value = ThemeMode.DARK
        settings.viewerBackground.value = ViewerBackground.COOL_SLATE
        settings.voiceFolders.value = listOf("/voices/old")
        settings.lastTabId.value = "audio"
    }
    private val browser = TestPart("browser", "untouched")
    private val gallery = TestPart("gallery", "untouched")

    @Before
    fun installDocuments() {
        documents = TestDocuments.install()
    }

    private suspend fun exported(): Uri = documents.create("backup.json").also { old.exporter.export(it) }

    private suspend fun Install.ready(document: Uri) = importer.check(document) as CheckResult.Ready

    private suspend fun Install.import(document: Uri) = importer.merge(ready(document).backup)

    private fun Install.everything() = listOf(metadata.imported.toList(), settings.snapshot()) + parts.map { it.content }

    private fun TestAppSettingsRepository.snapshot() = listOf(themeMode.value, viewerBackground.value, voiceFolders.value, lastTabId.value)

    private fun List<PartFailure>.asPairs() = map { it.partId to it.reason }

    @Test
    fun aFullBackup_fillsAnEmptyInstall() = runBlocking {
        val new = Install(browser, gallery)

        val result = new.import(exported()) as MergeResult.Merged

        assertEquals(emptyList<PartFailure>() to emptyList<String>(), result.failures to result.unknownParts)
        assertEquals(listOf(FILLED_METADATA), new.metadata.imported)
        assertEquals("browser settings" to "gallery records", browser.content to gallery.content)
        assertEquals(listOf(ThemeMode.DARK, ViewerBackground.COOL_SLATE, listOf("/voices/old"), null), new.settings.snapshot())
    }

    @Test
    fun checkingABackup_tellsWhatItHoldsAndChangesNothing() = runBlocking {
        val new = Install(browser)
        val before = new.everything()

        val ready = new.ready(exported())

        assertEquals(2 to 3, ready.counts[Holding.TAGS] to ready.counts[Holding.BOOKMARKS])
        assertEquals(1 to listOf("gallery"), ready.knownParts to ready.unknownParts)
        assertEquals(before, new.everything())
    }

    @Test
    fun importingTwice_endsInTheSameState() = runBlocking {
        val new = Install(browser, gallery)
        val document = exported()
        new.import(document)
        val once = new.settings.snapshot() to listOf(browser.content, gallery.content)

        val second = new.import(document) as MergeResult.Merged

        assertEquals(emptyList<PartFailure>(), second.failures)
        assertEquals(once, new.settings.snapshot() to listOf(browser.content, gallery.content))
    }

    @Test
    fun voiceFoldersAlreadyChosen_areKeptNextToTheOnesInTheBackup() = runBlocking {
        val new = Install()
        new.settings.addVoiceFolder("/voices/new")

        new.import(exported())

        assertEquals(listOf("/voices/new", "/voices/old"), new.settings.voiceFolders.value)
    }

    @Test
    fun aPartOfAnAppThatIsNotInstalled_isReportedAndTheRestIsMerged() = runBlocking {
        val new = Install(browser)

        val result = new.import(exported()) as MergeResult.Merged

        assertEquals(emptyList<PartFailure>() to listOf("gallery"), result.failures to result.unknownParts)
        assertEquals("browser settings", browser.content)
    }

    @Test
    fun aPartThatFails_isNamedWithItsReasonAndTheOthersAreMerged() = runBlocking {
        val new = Install(browser, gallery)
        browser.importFailure = IllegalArgumentException("not json")
        val result = new.import(exported()) as MergeResult.Merged
        assertEquals(listOf("browser" to "알 수 없는 오류가 발생했습니다"), result.failures.asPairs())
        assertEquals("gallery records", gallery.content)

        browser.importFailure = null
        gallery.importFailure = UserFacingException("갤러리 백업이 아닌 내용입니다")
        val again = new.import(exported()) as MergeResult.Merged
        assertEquals(listOf("gallery" to "갤러리 백업이 아닌 내용입니다"), again.failures.asPairs())
        assertEquals("browser settings", browser.content)
    }

    @Test
    fun leavingTheScreenDuringAnImport_stillMergesEveryPart() = runBlocking {
        val new = Install(browser, gallery)
        val backup = new.ready(exported()).backup
        val reached = CompletableDeferred<Unit>()
        val mayContinue = CompletableDeferred<Unit>()
        browser.beforeImport = {
            reached.complete(Unit)
            mayContinue.await()
        }
        val merge = launch(Dispatchers.Default) { new.importer.merge(backup) }
        reached.await()

        merge.cancel()
        mayContinue.complete(Unit)
        merge.join()

        assertEquals("browser settings" to "gallery records", browser.content to gallery.content)
    }

    @Test
    fun fileInformationThatCannotBeStored_isReportedAndTheRestIsMerged() = runBlocking {
        val new = Install(browser, metadataBackup = FullDatabase)

        val result = new.import(exported()) as MergeResult.Merged

        assertEquals(listOf(null to "저장할 수 없습니다"), result.failures.asPairs())
        assertEquals("browser settings", browser.content)
        assertEquals(ThemeMode.DARK, new.settings.themeMode.value)
    }

    @Test
    fun fileInformationThatIsRefused_changesNothingAndSaysWhy() = runBlocking {
        val refusals = mapOf(
            MetadataImport.Unreadable to "백업 파일이 잘렸거나 손상됐습니다",
            MetadataImport.UnsupportedVersion(9) to "더 새로운 앱에서 만든 백업입니다. 앱을 업데이트한 뒤 다시 가져오세요",
        )

        refusals.forEach { (refusal, reason) ->
            val new = Install(browser, gallery)
            new.metadata.importResult = refusal
            val before = new.settings.snapshot() to listOf(browser.content, gallery.content)

            assertEquals(reason, (new.import(exported()) as ImportRefused).reason)
            assertEquals(before, new.settings.snapshot() to listOf(browser.content, gallery.content))
        }
    }

    @Test
    fun aFileThatIsNotAWholeBackupOfThisVersion_isRefusedWithTheReason() = runBlocking {
        val new = Install(browser, gallery)
        val before = new.everything()
        exported()
        val whole = documents.file("backup.json").readText()
        val refused = mapOf(
            whole.dropLast(50) to "백업 파일이 잘렸거나 손상됐습니다",
            "" to "백업 파일이 잘렸거나 손상됐습니다",
            "a shopping list" to "이 앱에서 만든 백업 파일이 아닙니다",
            whole.replace("\"version\":1,", "\"version\":2,") to "더 새로운 앱에서 만든 백업입니다. 앱을 업데이트한 뒤 다시 가져오세요",
        )

        val reasons = refused.mapValues { (text, _) -> (new.importer.check(documents.create("chosen", text)) as ImportRefused).reason }

        assertEquals(refused, reasons)
        assertEquals(before, new.everything())
    }

    @Test
    fun aFileThatCannotBeOpened_saysSo() = runBlocking {
        val document = documents.create("gone.json")
        documents.file("gone.json").delete()

        assertEquals("고른 파일을 읽지 못했습니다", (Install().importer.check(document) as ImportRefused).reason)
    }

    private object FullDatabase : MetadataBackup {
        override suspend fun export(): String = "{}"

        override suspend fun import(json: String): MetadataImport = throw UserFacingException("저장할 수 없습니다")
    }
}
