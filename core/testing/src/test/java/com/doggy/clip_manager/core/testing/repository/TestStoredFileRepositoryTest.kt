package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileOrder.LARGEST
import com.doggy.clip_manager.core.model.StoredFileOrder.NEWEST
import com.doggy.clip_manager.core.model.StoredFileQuery
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.File
import java.io.IOException

class TestStoredFileRepositoryTest {
    private val comic = StoredFile(File("/s/Download/a.CBZ"), sizeBytes = 10, modifiedMillis = 1)
    private val document = StoredFile(File("/s/Download/b.pdf"), sizeBytes = 30, modifiedMillis = 2)
    private val video = StoredFile(File("/s/Downloads/c.mp4"), sizeBytes = 20, modifiedMillis = 3)
    private val repository = TestStoredFileRepository(listOf(comic, document, video))

    @Test
    fun find_answersTheQueryTheWayTheDeviceDoes() = runTest {
        assertEquals(listOf(video, document, comic), repository.find(StoredFileQuery(NEWEST)).getOrThrow())
        assertEquals(listOf(document), repository.find(StoredFileQuery(LARGEST, limit = 1)).getOrThrow())
        assertEquals(listOf(document, video), repository.find(StoredFileQuery(LARGEST, minBytes = 20)).getOrThrow())
        assertEquals(listOf(comic), repository.find(StoredFileQuery(NEWEST, extensions = setOf("cbz"))).getOrThrow())
        assertEquals(listOf(document, comic), repository.find(StoredFileQuery(NEWEST, under = File("/s/Download"))).getOrThrow())
    }

    @Test
    fun find_reportsTheFailureItWasSetTo() = runTest {
        repository.failure = IOException("no index")

        assertSame(repository.failure, repository.find(StoredFileQuery(NEWEST)).exceptionOrNull())
    }
}
