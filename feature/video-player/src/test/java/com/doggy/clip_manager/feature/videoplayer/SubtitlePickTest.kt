package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack
import com.doggy.clip_manager.feature.videoplayer.engine.TrackKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitlePickTest {
    private fun sub(
        streamIndex: Int,
        language: String? = null,
        isDefault: Boolean = false,
        forced: Boolean = false,
        playable: Boolean = true,
    ) = MediaTrack(streamIndex, TrackKind.SUBTITLE, language, title = null, playable = playable, isDefault = isDefault, forced = forced)

    private val englishThenKoreanDefault = listOf(sub(2, "eng"), sub(3, "kor", isDefault = true))

    @Test
    fun theIssueFile_onAKoreanDevice_showsKorean() {
        assertEquals(SubtitleChoice.Embedded(3), preferredSubtitle(englishThenKoreanDefault, deviceLanguage = "ko"))
    }

    @Test
    fun theIssueFile_onAFrenchDevice_showsTheDefaultTrack_notTheFirst() {
        assertEquals(SubtitleChoice.Embedded(3), preferredSubtitle(englishThenKoreanDefault, deviceLanguage = "fr"))
    }

    @Test
    fun aTrackInTheDeviceLanguage_beatsTheDefaultTrack() {
        assertEquals(SubtitleChoice.Embedded(2), preferredSubtitle(englishThenKoreanDefault, deviceLanguage = "en"))
    }

    @Test
    fun aForcedTrack_beatsTheDeviceLanguageAndTheDefault() {
        val tracks = englishThenKoreanDefault + sub(4, "jpn", forced = true)

        assertEquals(SubtitleChoice.Embedded(4), preferredSubtitle(tracks, deviceLanguage = "ko"))
    }

    @Test
    fun noForcedNoDefaultNoLanguageMatch_turnsSubtitlesOff() {
        val tracks = listOf(sub(2, "eng"), sub(3, "jpn"), sub(4))

        assertEquals(SubtitleChoice.Off, preferredSubtitle(tracks, deviceLanguage = "ko"))
    }

    @Test
    fun anUnplayableTrack_isNeverPicked() {
        val tracks = listOf(sub(2, "kor", forced = true, isDefault = true, playable = false), sub(3, "eng", isDefault = true))

        assertEquals(SubtitleChoice.Embedded(3), preferredSubtitle(tracks, deviceLanguage = "ko"))
    }

    @Test
    fun bibliographicAndRegionalCodes_matchTheDeviceLanguage() {
        assertEquals(SubtitleChoice.Embedded(5), preferredSubtitle(listOf(sub(4, "eng"), sub(5, "ger")), deviceLanguage = "de"))
        assertEquals(SubtitleChoice.Embedded(5), preferredSubtitle(listOf(sub(4, "eng"), sub(5, "pt-BR")), deviceLanguage = "pt"))
    }

    @Test
    fun noSubtitles_isOff() {
        assertEquals(SubtitleChoice.Off, preferredSubtitle(emptyList(), deviceLanguage = "ko"))
    }
}
