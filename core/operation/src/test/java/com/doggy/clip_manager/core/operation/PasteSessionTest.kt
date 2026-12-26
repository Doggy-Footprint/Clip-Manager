package com.doggy.clip_manager.core.operation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasteSessionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository by lazy { FileOperationRepository(context, ArchiveRepository()) }
    private val updates = mutableListOf<TransferProgress>()

    private fun album(name: String): File = tempFolder.newFolder(name).also {
        File(it, "a.jpg").writeBytes(ByteArray(40))
        File(it, "b.jpg").writeBytes(ByteArray(60))
    }

    private fun session(destination: File, move: Boolean, vararg sources: File) = PasteSession(
        repository,
        sources.map { FileOperationSource.Local(it) },
        OperationDestination.Directory(destination),
        move,
    ) { updates += it }

    @Test
    fun renamedFolder_isCreditedSoProgressEndsAtTheMeasuredTotal() = runTest {
        val session = session(tempFolder.newFolder("dest"), move = true, album("album"))

        session.measure()
        session.transferNext(ConflictPolicy.ASK)

        assertEquals(TransferProgress(100L, 100L, 2, 2), updates.last().copy(currentName = null))
        assertEquals(null, session.next)
    }

    @Test
    fun skippedSource_isCreditedAndAConflictLeavesProgressWhereItWas() = runTest {
        val destination = tempFolder.newFolder("dest")
        File(destination, "album").mkdirs()
        val session = session(destination, move = false, album("album"))
        session.measure()
        val measured = updates.last()

        val conflict = session.transferNext(ConflictPolicy.ASK)
        val afterConflict = updates.last()
        session.transferNext(ConflictPolicy.SKIP)

        assertTrue(conflict.conflict)
        assertEquals(measured, afterConflict)
        assertEquals(TransferProgress(100L, 100L, 2, 2), updates.last().copy(currentName = null))
        assertEquals("건너뜀 1건", session.summary(cancelled = false))
    }

    @Test
    fun theSummary_namesTheFolderAndWhetherTheFilesWereMovedOrCopied() = runTest {
        val destination = tempFolder.newFolder("여행")
        val moving = session(destination, move = true, album("album"))
        val copying = session(destination, move = false, album("other"))

        moving.transferNext(ConflictPolicy.ASK)
        copying.transferNext(ConflictPolicy.ASK)

        assertEquals("‘여행’ 폴더로 1개를 옮겼습니다", moving.summary(cancelled = false))
        assertEquals("취소됨, ‘여행’ 폴더에 1개를 복사했습니다", copying.summary(cancelled = true))
    }

    @Test
    fun theSummary_leavesOutTheNameOfTheStorageItself() = runTest {
        val session = session(Environment.getExternalStorageDirectory(), move = true, album("album"))

        session.transferNext(ConflictPolicy.ASK)

        assertEquals("1개를 옮겼습니다", session.summary(cancelled = false))
    }
}
