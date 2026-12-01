package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V8 (F5/C8): onMoved(from,to) only after a successful move; never on failed move or copy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileOperationRepositoryIdentityTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()

    private class RecordingIdentity : MediaIdentityRepository {
        val moves = mutableListOf<Pair<String, String>>()
        override suspend fun resolve(path: String): String? = null
        override suspend fun onMoved(from: String, to: String) { moves += from to to }
    }

    @Test
    fun copyOrMove_V8_moveSuccess_C8_onMovedCalledOnceWithSourceAndDestinationPaths() = runTest {
        val identity = RecordingIdentity()
        val repository = FileOperationRepository(context, archives, identity)
        val source = tmp.newFile("m.bin").apply { writeBytes("move".toByteArray()) }
        val destDir = tmp.newFolder("dest-move")

        val outcome = repository.copyOrMove(
            sources = listOf(FileOperationSource.Local(source)),
            destination = OperationDestination.Directory(destDir),
            move = true,
        ).single()

        assertTrue(outcome.succeeded)
        val dest = File(destDir, outcome.destinationName ?: source.name)
        assertEquals(listOf(source.absolutePath to dest.absolutePath), identity.moves)
    }

    @Test
    fun copyOrMove_V8_moveFailure_noOnMovedCall() = runTest {
        val identity = RecordingIdentity()
        val repository = object : FileOperationRepository(context, archives, identity) {
            public override fun verify(source: FileOperationSource, destination: File): Boolean = false
        }
        val source = tmp.newFile("f.bin").apply { writeBytes("fail".toByteArray()) }
        val destDir = tmp.newFolder("dest-fail")

        val outcome = repository.copyOrMove(
            sources = listOf(FileOperationSource.Local(source)),
            destination = OperationDestination.Directory(destDir),
            move = true,
        ).single()

        assertFalse(outcome.succeeded)
        assertTrue(source.exists())
        assertEquals(emptyList<Pair<String, String>>(), identity.moves)
    }

    @Test
    fun copyOrMove_V8_copy_noOnMovedCall() = runTest {
        val identity = RecordingIdentity()
        val repository = FileOperationRepository(context, archives, identity)
        val source = tmp.newFile("c.bin").apply { writeBytes("copy".toByteArray()) }
        val destDir = tmp.newFolder("dest-copy")

        val outcome = repository.copyOrMove(
            sources = listOf(FileOperationSource.Local(source)),
            destination = OperationDestination.Directory(destDir),
            move = false,
        ).single()

        assertTrue(outcome.succeeded)
        assertEquals(emptyList<Pair<String, String>>(), identity.moves)
    }
}
