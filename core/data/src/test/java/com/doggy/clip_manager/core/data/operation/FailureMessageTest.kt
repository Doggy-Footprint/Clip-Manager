package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FailureMessageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()

    @Before
    fun registerProvider() {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
    }

    @After
    fun resetProvider() {
        TestMediaContentProvider.reset()
    }

    private fun androidWriteFailure(errno: Int): IOException =
        IOException("write failed: errno $errno", ErrnoException("write", errno))

    private suspend fun copyErrorWhenWritingThrows(error: Exception): String? {
        val failing = object : FileOperationRepository(context, archives) {
            override suspend fun verify(source: FileOperationSource, destination: File): Boolean = throw error
        }
        val source = tempFolder.newFile().apply { writeText("bytes") }
        return failing.copyOrMove(listOf(FileOperationSource.Local(source)), OperationDestination.Directory(tempFolder.newFolder()))
            .single().error
    }

    @Test
    fun copy_thatTheVolumeRefuses_namesTheReasonInKorean() = runTest {
        val expected = mapOf(
            OsConstants.ENOSPC to "저장 공간이 부족합니다",
            OsConstants.EROFS to "읽기 전용 저장소에는 쓸 수 없습니다",
            OsConstants.EACCES to "권한이 없어 파일에 접근할 수 없습니다",
            OsConstants.ENAMETOOLONG to "이름이 너무 깁니다",
        )

        val shown = expected.keys.associateWith { copyErrorWhenWritingThrows(androidWriteFailure(it)) }

        assertEquals(expected, shown)
    }

    @Test
    fun copy_failingForAReasonWithNoKoreanSentence_showsTheGenericSentenceInsteadOfTheRawText() = runTest {
        assertEquals("알 수 없는 오류가 발생했습니다", copyErrorWhenWritingThrows(IllegalStateException("unexpected native failure")))
    }

    @Test
    fun copy_ofContentTheAppMayNotRead_saysPermissionIsMissing() = runTest {
        val uri = TestMediaContentProvider.registerPermissionDenied("denied-copy")

        val outcome = FileOperationRepository(context, archives).copyOrMove(
            listOf(FileOperationSource.Content(uri.toString(), "denied.bin")),
            OperationDestination.Directory(tempFolder.newFolder()),
        ).single()

        assertEquals("권한이 없어 파일에 접근할 수 없습니다", outcome.error)
    }

    @Test
    fun trash_ofContentTheAppMayNotRead_saysPermissionIsMissing() = runTest {
        val uri = TestMediaContentProvider.registerPermissionDenied("denied-trash")

        val outcome = TrashRepository(context, archives) { 0L }
            .delete(listOf(FileOperationSource.Content(uri.toString(), "denied.bin"))).single()

        assertEquals("권한이 없어 파일에 접근할 수 없습니다", (outcome as TrashOutcome.Failed).error)
    }

    @Test
    fun zip_thatCannotBeWritten_failsWithAKoreanSentence() = runTest {
        val notAFolder = tempFolder.newFile("plain.txt")
        val source = tempFolder.newFile("a.txt").apply { writeText("bytes") }

        val failure = FileOperationRepository(context, archives)
            .zip(listOf(FileOperationSource.Local(source)), File(notAFolder, "out.zip")).exceptionOrNull()

        assertEquals("ZIP 파일을 만들지 못했습니다", failure?.message)
    }
}
