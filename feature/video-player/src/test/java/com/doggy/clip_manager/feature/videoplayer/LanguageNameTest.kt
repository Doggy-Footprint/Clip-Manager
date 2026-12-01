package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageNameTest {
    @Test
    fun isoCodes_readAsKoreanLanguageNames() {
        assertEquals("영어", languageName("eng"))
        assertEquals("한국어", languageName("kor"))
        assertEquals("일본어", languageName("ja"))
    }

    @Test
    fun bibliographicCodes_matchTheirTerminologyTwins() {
        assertEquals(languageName("deu"), languageName("ger"))
        assertEquals(languageName("fra"), languageName("fre"))
        assertEquals(languageName("zho"), languageName("chi"))
        assertEquals("독일어", languageName("GER"))
    }

    @Test
    fun undeterminedOrMissing_hasNoName() {
        assertNull(languageName("und"))
        assertNull(languageName(""))
        assertNull(languageName(null))
    }

    @Test
    fun unknownCode_isShownAsWritten() {
        assertEquals("qaa", languageName("qaa"))
    }
}
