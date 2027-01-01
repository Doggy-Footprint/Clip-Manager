package com.doggy.clip_manager.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

private fun hex(digits: String): ByteArray = digits.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

class SubtitleTextTest {
    private fun reads(expected: String, vararg samples: String) = samples.forEach { assertEquals(expected, decodeSubtitle(hex(it))) }

    @Test
    fun utf8_isReadWithAndWithoutAByteOrderMark() {
        reads("안녕하세요, 今日は", "ec9588eb8595ed9598ec84b8ec9a942c20e4bb8ae697a5e381af", "efbbbfec9588eb8595ed9598ec84b8ec9a942c20e4bb8ae697a5e381af")
    }

    @Test
    fun utf16_isReadInBothByteOrdersWithAMark() {
        reads("안녕, 今日は", "fffe48c555b12c002000ca4ee5656f30", "feffc548b155002c00204eca65e5306f")
    }

    @Test
    fun utf16WithoutAMark_isRecognizedByTheTimeTags() {
        reads("[00:01.00]안녕하세요\n", "5b00300030003a00300031002e00300030005d0048c555b158d538c194c60a00")
        reads("[00:01.00]안", "005b00300030003a00300031002e00300030005dc548")
    }

    @Test
    fun zerosPaddedAfterTheText_doNotTurnItIntoUtf16() {
        val padding = "00".repeat(64)
        reads("[00:01.00]café" + "\u0000".repeat(64), "5b30303a30312e30305d636166c3a9$padding")
        assertEquals("안녕하세요", decodeSubtitle(hex("bec8b3e7c7cfbcbcbfe4$padding")).trimEnd('\u0000'))
    }

    @Test
    fun koreanCp949Files_areRead() {
        reads(
            "1\n00:00:01,000 --> 00:00:03,000\n어서 와, 기다렸어.\n",
            "310a30303a30303a30312c303030202d2d3e2030303a30303a30332c3030300abeeebcad20bfcd2c20b1e2b4d9b7c8beee2e0a",
        )
    }

    @Test
    fun japaneseShiftJisFiles_areRead() {
        reads(
            "[00:01.00]こんばんは\n[00:03.50]今日は雨ですね。\n",
            "5b30303a30312e30305d82b182f182ce82f182cd0a5b30303a30332e35305d8da193fa82cd894a82c582b782cb81420a",
        )
    }

    @Test
    fun shortKoreanCp949Lines_areNotTakenForJapanese() {
        reads("네.", "b3d72e")
        reads("응, 알았어", "c0c02c20becbbed2beee")
        reads("괜찮아?", "b1a6c2fabec63f")
        reads("♪ 노래 ♪", "a2dc20b3ebb7a120a2dc")
        reads("똠방각하", "8c63b9e6b0a2c7cf")
    }

    @Test
    fun shortJapaneseShiftJisLines_areNotTakenForKorean() {
        reads("はい", "82cd82a2")
        reads("うん、わかった", "82a482f1814182ed82a982c182bd")
        reads("表示", "955c8ea6")
        reads("第一章", "91e688ea8fcd")
        reads("ソファで寝る", "835c8374834082c5905182e9")
        reads("ｱｲｽ食べる？", "b1b2bd904882d782e98148")
    }

    @Test
    fun plainEnglishAndAccents_stayUtf8() {
        reads("café", "636166c3a9")
    }

    @Test
    fun aTruncatedCharacterAtTheEnd_keepsTheTextBeforeIt() {
        assertEquals("네.", decodeSubtitle(hex("b3d72eb3")).take(2))
    }

    @Test
    fun anEmptyFile_isEmptyText() {
        reads("", "", "efbbbf", "fffe")
    }
}
