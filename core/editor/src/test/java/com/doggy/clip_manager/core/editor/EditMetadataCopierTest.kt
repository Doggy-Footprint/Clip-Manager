package com.doggy.clip_manager.core.editor

import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val S = 1_000_000L

/**
 * V16 (F18, C23, C24, C21 for the mapping). The copier is assumed to be a collaborator that EditService
 * delegates to on EditState transitions; EditState construction is isolated in the three helpers below.
 */
class EditMetadataCopierTest {

    private fun completed(outputPath: String): EditState = EditState.Completed(outputPath, elapsedMs = 0L)
    private fun failed(): EditState = EditState.Failed(InvalidEffectException("boom"))
    private fun cancelled(): EditState = EditState.Cancelled

    private class FakeIdentity(private val fps: Map<String, String>) : MediaIdentityRepository {
        override suspend fun resolve(path: String): String? = fps[path]
        override suspend fun onMoved(from: String, to: String) = Unit
    }

    private class FakeMetadata : MediaMetadataRepository {
        data class Copy(val from: String, val to: String, val map: (Long) -> Long?)
        val copies = mutableListOf<Copy>()
        var otherCalls = 0

        override fun observeFavorite(fp: String): Flow<Boolean> = flowOf(false).also { otherCalls++ }
        override suspend fun toggleFavorite(fp: String, kind: MediaKind) { otherCalls++ }
        override fun observeBookmarks(fp: String): Flow<List<Bookmark>> = flowOf(emptyList<Bookmark>()).also { otherCalls++ }
        override suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long { otherCalls++; return 0 }
        override suspend fun removeBookmark(id: Long) { otherCalls++ }
        override fun observeAllFavorites(): Flow<List<Favorite>> = flowOf(emptyList<Favorite>()).also { otherCalls++ }
        override fun observeAllBookmarks(): Flow<List<Bookmark>> = flowOf(emptyList<Bookmark>()).also { otherCalls++ }
        override suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?) {
            copies += Copy(fromFp, toFp, mapPosition)
        }
    }

    private val cutSpec = EditSpec(
        inputPath = "/in.mp4",
        keepRanges = listOf(TimeRange(0, 10 * S)),
        cutMode = CutMode.PRECISE,
        effects = EditEffects(),
    )

    private val ids = FakeIdentity(mapOf("/in.mp4" to "fpSrc", "/out.mp4" to "fpDst"))

    @Test
    fun copier_V16_completedWithFingerprint_C23_callsCopyToOnceAndMapperDropsCutPositions() = runTest {
        val meta = FakeMetadata()

        EditMetadataCopier(ids, meta).onStateChanged(cutSpec, completed("/out.mp4"))

        val copy = meta.copies.single()
        assertEquals("fpSrc", copy.from)
        assertEquals("fpDst", copy.to)
        assertEquals(1_000L, copy.map(1_000))
        assertNull(copy.map(15_000))
    }

    @Test
    fun copier_V16_mapperScalesMsThroughUsMappingAndFloorsToMs() = runTest {
        val meta = FakeMetadata()
        val spec = cutSpec.copy(effects = EditEffects(speeds = listOf(SpeedRange(TimeRange(2 * S, 4 * S), 2f))))

        EditMetadataCopier(ids, meta).onStateChanged(spec, completed("/out.mp4"))

        val map = meta.copies.single().map
        assertEquals(0L, map(0))
        assertEquals(2_500L, map(3_000)) // C21: 3s -> 2.5s
        assertEquals(5_000L, map(6_000)) // C21: 6s -> 5s
        assertEquals(2_499L, map(2_999)) // 2_999_000us -> 2_499_500us -> floor ms
        assertNull(map(10_000)) // keep end exclusive
    }

    @Test
    fun copier_V16_completedWithoutSourceFingerprint_doesNothing() = runTest {
        val meta = FakeMetadata()

        EditMetadataCopier(FakeIdentity(mapOf("/out.mp4" to "fpDst")), meta)
            .onStateChanged(cutSpec, completed("/out.mp4"))

        assertEquals(0, meta.copies.size)
        assertEquals(0, meta.otherCalls)
    }

    @Test
    fun copier_V16_C24_failedDoesNotCopy() = runTest {
        val meta = FakeMetadata()
        EditMetadataCopier(ids, meta).onStateChanged(cutSpec, failed())
        assertEquals(0, meta.copies.size)
    }

    @Test
    fun copier_V16_C24_cancelledDoesNotCopy() = runTest {
        val meta = FakeMetadata()
        EditMetadataCopier(ids, meta).onStateChanged(cutSpec, cancelled())
        assertEquals(0, meta.copies.size)
    }
}
