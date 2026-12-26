package com.doggy.clip_manager.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class LabelNameTest {

    @Test
    fun matchKey_ignoresCaseUnderscoresRepeatedSpacesAndOuterSpaces() {
        for (same in listOf("blue sky", "Blue_Sky", "BLUE   SKY", "  blue _ sky ", "blue\u3000sky", "_blue\tsky_")) {
            assertEquals("input=[$same]", "blue sky", matchKeyOf(same))
        }
    }

    @Test
    fun matchKey_keepsNamesApartThatDifferInMoreThanCaseOrSpacing() {
        assertNotEquals(matchKeyOf("bluesky"), matchKeyOf("blue sky"))
        assertNotEquals(matchKeyOf("blue-sky"), matchKeyOf("blue sky"))
    }

    @Test
    fun matchKey_isTheSameUnderATurkishDefaultLocale() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"))
            assertEquals("title", matchKeyOf("TITLE"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun parse_keepsTheNameExactlyAsTyped() {
        assertEquals("Blue_Sky", LabelName.parse("Blue_Sky")?.text)
    }

    @Test
    fun parse_rejectsNamesWithNothingToMatchOn() {
        for (blank in listOf("", "   ", "\t\n", "___", " _ ")) assertNull("input=[$blank]", LabelName.parse(blank))
    }
}
