package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Test

private const val AVC = "video/avc"
private const val HEVC = "video/hevc"
private const val MPEG4 = "video/mp4v-es"
private const val H263 = "video/3gpp"
private const val VP8 = "video/x-vnd.on2.vp8"
private const val VP9 = "video/x-vnd.on2.vp9"
private const val AV1 = "video/av01"
private const val DOLBY_VISION = "video/dolby-vision"
private const val AAC = "audio/mp4a-latm"
private const val AMR_NB = "audio/3gpp"
private const val AMR_WB = "audio/amr-wb"
private const val MP3 = "audio/mpeg"
private const val OPUS = "audio/opus"
private const val VORBIS = "audio/vorbis"

private const val NOUGAT = 24
private const val OREO = 26
private const val PIE = 28
private const val TEN = 29
private const val TIRAMISU = 33
private const val UPSIDE_DOWN_CAKE = 34
private const val BAKLAVA = 36

class StreamCopyTest {

    @Test
    fun everySupportedCombination_isCopiedIntoTheListedContainerFromItsFirstRelease() {
        val table = listOf(
            Combination("clip.mp4", AVC, AAC, NOUGAT, CopyContainer.MP4),
            Combination("clip.mp4", HEVC, AAC, NOUGAT, CopyContainer.MP4),
            Combination("clip.mp4", MPEG4, AAC, NOUGAT, CopyContainer.MP4),
            Combination("clip.mp4", H263, AMR_NB, NOUGAT, CopyContainer.MP4),
            Combination("clip.mp4", AVC, AMR_WB, NOUGAT, CopyContainer.MP4),
            Combination("clip.mp4", AV1, AAC, UPSIDE_DOWN_CAKE, CopyContainer.MP4),
            Combination("clip.mp4", AVC, null, NOUGAT, CopyContainer.MP4),
            Combination("clip.mov", HEVC, AAC, NOUGAT, CopyContainer.MP4),
            Combination("clip.ts", AVC, AAC, NOUGAT, CopyContainer.MP4),
            Combination("clip.mkv", AVC, AAC, NOUGAT, CopyContainer.MP4),
            Combination("clip.3gp", H263, AMR_NB, OREO, CopyContainer.THREE_GP),
            Combination("clip.3gp", MPEG4, AMR_WB, OREO, CopyContainer.THREE_GP),
            Combination("clip.3gp", AVC, AAC, OREO, CopyContainer.THREE_GP),
            Combination("clip.webm", VP8, VORBIS, NOUGAT, CopyContainer.WEBM),
            Combination("clip.webm", VP9, VORBIS, NOUGAT, CopyContainer.WEBM),
            Combination("clip.webm", VP8, OPUS, TEN, CopyContainer.WEBM),
            Combination("clip.webm", VP9, OPUS, TEN, CopyContainer.WEBM),
            Combination("clip.webm", VP9, null, NOUGAT, CopyContainer.WEBM),
            Combination("clip.mkv", VP9, OPUS, TEN, CopyContainer.WEBM),
        )

        val planned = table.map { it to plan(it.name, it.video, listOfNotNull(it.audio), it.sinceSdk) }

        assertEquals(table.map { it to StreamCopy.Possible(it.container) }, planned)
    }

    @Test
    fun theFileExtensionInAnyCase_picksTheContainerOfTheSource() {
        assertEquals(StreamCopy.Possible(CopyContainer.THREE_GP), plan("CLIP.3GP", AVC, listOf(AAC), BAKLAVA))
    }

    @Test
    fun aThreeGpFileOnAReleaseThatCannotWriteThreeGp_isCopiedIntoMp4() {
        assertEquals(StreamCopy.Possible(CopyContainer.MP4), plan("clip.3gp", H263, listOf(AMR_NB), OREO - 1))
    }

    @Test
    fun aCodecNoContainerCanWrite_isNamedAsTheReason() {
        assertEquals(blockedVideo("video/mpeg2"), plan("clip.mp4", "video/mpeg2", listOf(AAC), BAKLAVA))
        assertEquals(blockedVideo(DOLBY_VISION), plan("clip.mp4", DOLBY_VISION, listOf(AAC), BAKLAVA))
        assertEquals(blockedAudio(MP3), plan("clip.mp4", AVC, listOf(MP3), BAKLAVA))
        assertEquals(blockedVideo(AV1), plan("clip.webm", AV1, listOf(OPUS), BAKLAVA))
    }

    @Test
    fun codecsThatNeverShareAContainer_areBlockedByTheOneTheSourceContainerLacks() {
        assertEquals(blockedAudio(OPUS), plan("clip.mkv", AVC, listOf(OPUS), BAKLAVA))
        assertEquals(blockedAudio(AAC), plan("clip.webm", VP9, listOf(AAC), BAKLAVA))
        assertEquals(blockedVideo(VP9), plan("clip.mp4", VP9, listOf(AAC), BAKLAVA))
    }

    @Test
    fun aCodecTheWriterLearnedLater_isBlockedOnOlderReleases() {
        assertEquals(blockedVideo(AV1), plan("clip.mp4", AV1, listOf(AAC), TIRAMISU))
        assertEquals(blockedAudio(OPUS), plan("clip.webm", VP9, listOf(OPUS), PIE))
    }

    @Test
    fun surroundOpus_isBlockedBecauseTheWebmWriterDescribesItsStreamsWrongly() {
        val surround = SourceTrack(OPUS, channels = 6)
        val stereo = SourceTrack(OPUS, channels = 2)

        assertEquals(blockedAudio(OPUS), planStreamCopy("clip.webm", SourceTrack(VP9), listOf(surround), BAKLAVA))
        assertEquals(
            StreamCopy.Possible(CopyContainer.WEBM),
            planStreamCopy("clip.webm", SourceTrack(VP9), listOf(stereo), BAKLAVA),
        )
    }

    @Test
    fun severalAudioTracks_areCopiedOnlyByTheMp4WriterFromOreo() {
        assertEquals(StreamCopy.Possible(CopyContainer.MP4), plan("clip.mp4", AVC, listOf(AAC, AAC), OREO))
        assertEquals(StreamCopy.Blocked(CopyBlock.SeveralAudioTracks), plan("clip.mp4", AVC, listOf(AAC, AAC), OREO - 1))
        assertEquals(StreamCopy.Blocked(CopyBlock.SeveralAudioTracks), plan("clip.webm", VP9, listOf(OPUS, OPUS), BAKLAVA))
    }

    @Test
    fun oneUncopyableAudioTrackAmongSeveral_blocksTheFileInsteadOfBeingDropped() {
        assertEquals(blockedAudio("audio/ac3"), plan("clip.mp4", AVC, listOf(AAC, "audio/ac3"), BAKLAVA))
    }

    @Test
    fun withoutItsSound_aFileIsJudgedByItsPictureOnly() {
        val mp3InMp4 = ReadableSource("/sdcard/clip.mp4", SourceTrack(AVC), listOf(SourceTrack(MP3)))
        val aacInWebm = ReadableSource("/sdcard/clip.webm", SourceTrack(VP9), listOf(SourceTrack(AAC)))
        val mpeg2 = ReadableSource("/sdcard/clip.mp4", SourceTrack("video/mpeg2"), listOf(SourceTrack(AAC)))

        assertEquals(blockedAudio(MP3), mp3InMp4.streamCopy(removeAudio = false, sdk = BAKLAVA))
        assertEquals(StreamCopy.Possible(CopyContainer.MP4), mp3InMp4.streamCopy(removeAudio = true, sdk = BAKLAVA))
        assertEquals(StreamCopy.Possible(CopyContainer.WEBM), aacInWebm.streamCopy(removeAudio = true, sdk = BAKLAVA))
        assertEquals(blockedVideo("video/mpeg2"), mpeg2.streamCopy(removeAudio = true, sdk = BAKLAVA))
    }

    @Test
    fun aTurnedFile_isCopiedOnlyIntoAContainerThatStoresTheTurn() {
        val mp4 = ReadableSource("/sdcard/clip.mp4", SourceTrack(AVC), listOf(SourceTrack(AAC)))
        val threeGp = ReadableSource("/sdcard/clip.3gp", SourceTrack(H263), listOf(SourceTrack(AMR_NB)))
        val webm = ReadableSource("/sdcard/clip.webm", SourceTrack(VP9), listOf(SourceTrack(VORBIS)))
        val mp3 = ReadableSource("/sdcard/clip.mp4", SourceTrack(AVC), listOf(SourceTrack(MP3)))

        val turned = listOf(mp4, threeGp, webm, mp3).map { it.streamCopy(removeAudio = false, QuarterTurn.RIGHT, BAKLAVA) }

        assertEquals(
            listOf(
                StreamCopy.Possible(CopyContainer.MP4),
                StreamCopy.Possible(CopyContainer.THREE_GP),
                StreamCopy.LosesTurn,
                blockedAudio(MP3),
            ),
            turned,
        )
    }

    @Test
    fun aLargeVideoConfig_isBlockedOnReleasesWhoseMp4WriterAbortsOnIt() {
        val largest = SourceTrack(HEVC, configBytes = 78)
        val tooLarge = SourceTrack(HEVC, configBytes = 79)

        assertEquals(StreamCopy.Possible(CopyContainer.MP4), planStreamCopy("clip.mp4", largest, emptyList(), PIE))
        assertEquals(blockedVideo(HEVC), planStreamCopy("clip.mp4", tooLarge, emptyList(), PIE))
        assertEquals(StreamCopy.Possible(CopyContainer.MP4), planStreamCopy("clip.mp4", tooLarge, emptyList(), TEN))
    }

    @Test
    fun reorderedFrames_areWrittenByMp4FromTheReleaseAfterNougat() {
        assertEquals(false, CopyContainer.MP4.writesReorderedFrames(NOUGAT))
        assertEquals(true, CopyContainer.MP4.writesReorderedFrames(NOUGAT + 1))
    }

    private data class Combination(
        val name: String,
        val video: String,
        val audio: String?,
        val sinceSdk: Int,
        val container: CopyContainer,
    )

    private fun plan(name: String, video: String, audio: List<String>, sdk: Int): StreamCopy =
        planStreamCopy("/sdcard/$name", SourceTrack(video), audio.map { SourceTrack(it, channels = 2) }, sdk)

    private fun blockedVideo(mime: String) = StreamCopy.Blocked(CopyBlock.Video(mime))

    private fun blockedAudio(mime: String) = StreamCopy.Blocked(CopyBlock.Audio(mime))
}
