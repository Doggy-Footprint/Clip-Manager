package com.doggy.clip_manager.core.data.media

import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import com.doggy.clip_manager.core.model.ViewerKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefaultMediaRepositoryTest {

    private class ThrowingMediaSource : MediaSource {
        override suspend fun query(query: MediaQuery): List<MediaEntry> =
            throw IllegalStateException("source failure")
    }

    private class HealthyMediaSource(private val entries: List<MediaEntry>) : MediaSource {
        override suspend fun query(query: MediaQuery): List<MediaEntry> = entries
    }

    @Test
    fun query_exceptionFromOneSourceIsAbsorbedAndHealthySourceResultsReturned() = runBlocking {
        val entry1 = MediaEntry(
            uri = "v1",
            filePath = "/storage/emulated/0/Movies/a.mp4",
            displayName = "A",
            kind = MediaKind.VIDEO,
            bucketName = null,
            dateModifiedSeconds = 200,
            durationMs = null,
        )
        val entry2 = MediaEntry(
            uri = "v2",
            filePath = "/storage/emulated/0/Movies/b.mp4",
            displayName = "B",
            kind = MediaKind.VIDEO,
            bucketName = null,
            dateModifiedSeconds = 100,
            durationMs = null,
        )
        val repository = DefaultMediaRepository(
            sources = setOf(ThrowingMediaSource(), HealthyMediaSource(listOf(entry1, entry2))),
            filters = emptySet(),
        )

        val result = repository.query(MediaQuery(setOf(MediaKind.VIDEO)))

        assertEquals(listOf(entry1, entry2), result)
        assertEquals(listOf("source failure"), ShadowLog.getLogsForTag("MediaRepository").map { it.throwable.message })
    }

    @Test
    fun query_cancelledWhileASourceRuns_isNotReportedAsAFailedSource() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val waiting = object : MediaSource {
            override suspend fun query(query: MediaQuery): List<MediaEntry> {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        val listing = launch { DefaultMediaRepository(setOf(waiting), emptySet()).query(MediaQuery(setOf(MediaKind.VIDEO))) }
        started.await()

        listing.cancelAndJoin()

        assertTrue(ShadowLog.getLogsForTag("MediaRepository").isEmpty())
    }

    @Test
    fun query_injectedFiltersAreAppliedToAggregatedResult() = runBlocking {
        val keptA = entry(uri = "v1", filePath = "/keep/a.mp4", displayName = "A", dateModifiedSeconds = 400)
        val rejectedA = entry(uri = "v2", filePath = "/reject/b.mp4", displayName = "B", dateModifiedSeconds = 300)
        val keptB = entry(uri = "v3", filePath = "/keep/c.mp4", displayName = "C", dateModifiedSeconds = 200)
        val rejectedB = entry(uri = "v4", filePath = "/reject/d.mp4", displayName = "D", dateModifiedSeconds = 100)
        val filter = MediaFilter { !(it.filePath ?: "").startsWith("/reject/") }
        val repository = DefaultMediaRepository(
            sources = setOf(
                HealthyMediaSource(listOf(keptA, rejectedA)),
                HealthyMediaSource(listOf(keptB, rejectedB)),
            ),
            filters = setOf(filter),
        )

        val result = repository.query(MediaQuery(setOf(MediaKind.VIDEO)))

        assertEquals(listOf(keptA, keptB), result)
    }

    @Test
    fun query_entryFromASecondSource_keepsItsViewerAndSize() = runBlocking {
        val song = entry(uri = "content://media/1", filePath = "/music/song.mp3", displayName = "song.mp3", dateModifiedSeconds = 200)
        val drama = entry(uri = "file:///voice/drama.zip", filePath = "/voice/drama.zip", displayName = "drama.zip", dateModifiedSeconds = 100)
            .copy(kind = MediaKind.AUDIO, sizeBytes = 7_000, opensAs = ViewerKind.AUDIO)
        val repository = DefaultMediaRepository(
            sources = setOf(HealthyMediaSource(listOf(song)), HealthyMediaSource(listOf(drama))),
            filters = emptySet(),
        )

        val result = repository.query(MediaQuery(setOf(MediaKind.AUDIO)))

        assertEquals(listOf("song.mp3" to null, "drama.zip" to ViewerKind.AUDIO), result.map { it.displayName to it.opensAs })
        assertEquals(listOf(0L, 7_000L), result.map { it.sizeBytes })
    }

    private fun entry(
        uri: String,
        filePath: String?,
        displayName: String,
        dateModifiedSeconds: Long,
    ) = MediaEntry(
        uri = uri,
        filePath = filePath,
        displayName = displayName,
        kind = MediaKind.VIDEO,
        bucketName = null,
        dateModifiedSeconds = dateModifiedSeconds,
        durationMs = null,
    )
}
