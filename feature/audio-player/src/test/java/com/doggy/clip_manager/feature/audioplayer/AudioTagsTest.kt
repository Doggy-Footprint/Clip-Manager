package com.doggy.clip_manager.feature.audioplayer

import android.media.MediaMetadataRetriever
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioTagsTest {
    @Test
    fun readAudioTags_trimsTagsAndDropsBlankOnes() = runTest {
        val path = "/sdcard/test/audio/01_orange_tone.mp3"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_TITLE, "  Orange Tone ")
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_ARTIST, " ")
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_ALBUM, "Fixtures")

        assertEquals(AudioTags(title = "Orange Tone", album = "Fixtures"), readAudioTags(path))
    }

    @Test
    fun readAudioTags_fileTheExtractorRejects_hasNoTags() = runTest {
        val path = "/sdcard/test/audio/broken.mp3"
        ShadowMediaMetadataRetriever.addException(DataSource.toDataSource(path), RuntimeException("setDataSource failed"))

        assertEquals(AudioTags(), readAudioTags(path))
    }

    @Test
    fun artworkSampleSize_keepsTheLongSideAtLeastTheTarget() {
        assertEquals(1, artworkSampleSize(600, 600, maxPx = 1024))
        assertEquals(1, artworkSampleSize(2047, 1000, maxPx = 1024))
        assertEquals(2, artworkSampleSize(2048, 1000, maxPx = 1024))
        assertEquals(2, artworkSampleSize(3000, 3000, maxPx = 1024))
        assertEquals(4, artworkSampleSize(1000, 4096, maxPx = 1024))
        assertEquals(1, artworkSampleSize(-1, -1, maxPx = 1024))
    }
}
