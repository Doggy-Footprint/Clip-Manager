package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.core.model.FileOperationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer

class VoiceWorkTest {
    private fun work(vararg paths: String) = VoiceWork(File("/v/work.zip"), paths.toList())

    private fun List<FileOperationSource>.paths() = map { (it as FileOperationSource.Archived).path }

    private fun VoiceWork.subtitlePaths(track: String) = subtitlesOf(track).map { it.path }

    @Test
    fun tracksAndPictures_followTheFolderThenTheNumberInTheName() {
        val work = work("disc2/1.mp3", "10.mp3", "2.wav", "art/2.png", "art/1.jpg", "disc10/1.mp3", "readme.txt")

        assertEquals(listOf("2.wav", "10.mp3", "disc2/1.mp3", "disc10/1.mp3"), work.tracks.map { it.source }.paths())
        assertEquals(listOf("art/1.jpg", "art/2.png"), work.pictures.paths())
    }

    @Test
    fun aSubtitleWithTheSameName_isFoundInAnyFolder() {
        val work = work("disc1/01_track.mp3", "자막/01_Track.SRT", "disc1/02_track.mp3")

        assertEquals(listOf("자막/01_Track.SRT"), work.subtitlePaths("disc1/01_track.mp3"))
        assertEquals(emptyList<String>(), work.subtitlePaths("disc1/02_track.mp3"))
    }

    @Test
    fun aLanguageAtTheEndOfTheName_stillBelongsToTheTrackAndKoreanComesFirst() {
        val work = work("01_track.mp3", "01_track.en.vtt", "01_track.ja.lrc", "01_track.ko.srt")

        assertEquals(
            listOf(Subtitle("01_track.ko.srt", "ko"), Subtitle("01_track.en.vtt", "en"), Subtitle("01_track.ja.lrc", "ja")),
            work.subtitlesOf("01_track.mp3"),
        )
    }

    @Test
    fun commonWaysToWriteALanguage_areUnderstood() {
        val names = listOf("a_KOR.srt", "a [한국어].srt", "a.ko-KR.srt", "a-korean.srt", "a.mp3.ko.srt", "a (kr).srt")
        val work = work("a.mp3", *names.toTypedArray())

        assertEquals(names.toSet(), work.subtitlePaths("a.mp3").toSet())
        assertEquals(setOf("ko"), work.subtitlesOf("a.mp3").map { it.language }.toSet())
        assertEquals(listOf(Subtitle("b.jpn.srt", "ja")), work("b.mp3", "b.jpn.srt").subtitlesOf("b.mp3"))
        assertEquals(listOf(Subtitle("c.mp3.vtt", null)), work("c.mp3", "c.mp3.vtt").subtitlesOf("c.mp3"))
    }

    @Test
    fun aNameThatOnlyEndsLikeALanguage_belongsToTheTrackWithThatWholeName() {
        val work = work("letter.mp3", "letter_en.mp3", "letter_en.srt")

        assertEquals(listOf("letter_en.srt"), work.subtitlePaths("letter_en.mp3"))
        assertEquals(emptyList<String>(), work.subtitlePaths("letter.mp3"))
    }

    @Test
    fun aSubtitleWithoutALanguage_comesBeforeOtherLanguagesAndAfterKorean() {
        val work = work("a.mp3", "a.ja.srt", "a.srt", "sub/a.ko.srt")

        assertEquals(listOf("sub/a.ko.srt", "a.srt", "a.ja.srt"), work.subtitlePaths("a.mp3"))
    }

    @Test
    fun theFolderName_canNameTheLanguage() {
        val work = work("a.mp3", "日本語/a.srt", "ko/a.srt")

        assertEquals(listOf(Subtitle("ko/a.srt", "ko"), Subtitle("日本語/a.srt", "ja")), work.subtitlesOf("a.mp3"))
    }

    @Test
    fun theSameFolder_winsOverOthersInTheSameLanguage() {
        val work = work("disc2/a.mp3", "a.srt", "disc2/a.srt", "z/a.srt")

        assertEquals("disc2/a.srt", work.subtitlePaths("disc2/a.mp3").first())
    }

    @Test
    fun tracksWithTheSameNameOnTwoDiscs_keepTheirOwnSubtitles() {
        val beside = work("disc1/01.mp3", "disc1/01.srt", "disc2/01.mp3", "disc2/01.srt")
        val apart = work("disc1/01.mp3", "disc2/01.mp3", "sub/disc1/01.srt", "sub/disc2/01.srt")

        assertEquals(listOf("disc2/01.srt"), beside.subtitlePaths("disc2/01.mp3"))
        assertEquals("sub/disc2/01.srt", apart.subtitlePaths("disc2/01.mp3").first())
    }

    @Test
    fun theSameWorkInTwoAudioFormats_sharesItsSubtitles() {
        val work = work("mp3/01.mp3", "mp3/01.srt", "wav/01.wav")

        assertEquals(listOf("mp3/01.srt"), work.subtitlePaths("wav/01.wav"))
    }

    @Test
    fun decomposedHangulNames_matchComposedOnes() {
        val decomposed = Normalizer.normalize("자막.srt", Normalizer.Form.NFD)

        assertEquals(listOf(decomposed), work("자막.mp3", decomposed).subtitlePaths("자막.mp3"))
    }

    @Test
    fun aTrackWithCountlessSubtitles_offersAFewOfThem() {
        val subtitles = (0 until 2_000).map { "f$it/a.srt" }

        assertEquals(20, work("a.mp3", *subtitles.toTypedArray()).subtitlesOf("a.mp3").size)
    }

    @Test
    fun onlyAZip_isAWork() {
        assertTrue(audio("work.ZIP").isWork)
        assertFalse(audio("zip.mp3").isWork)
    }

    @Test
    fun languageNames_areKorean() {
        assertEquals(listOf("한국어", "일본어", "영어"), listOf("ko", "ja", "en").map(::languageLabel))
    }
}
