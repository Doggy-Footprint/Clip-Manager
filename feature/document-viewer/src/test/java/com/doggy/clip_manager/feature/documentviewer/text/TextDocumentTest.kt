package com.doggy.clip_manager.feature.documentviewer.text

import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TextDocumentTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun indexing_publishesTheIndexOnTheCallersThread() = runTest {
        val file = tempFolder.newFile("big.log").apply { writeText((0 until 1_000).joinToString("\n") { "line $it" }) }
        val document = TextDocument(file, detectEncoding(file), backgroundScope)
        val writers = ConcurrentHashMap.newKeySet<Thread>()
        val observer = Snapshot.registerGlobalWriteObserver { writers += Thread.currentThread() }
        try {
            document.indexAll()
        } finally {
            observer.dispose()
        }
        assertEquals(1_000, document.index.lineCount)
        assertEquals(setOf(Thread.currentThread()), writers)
    }
}
