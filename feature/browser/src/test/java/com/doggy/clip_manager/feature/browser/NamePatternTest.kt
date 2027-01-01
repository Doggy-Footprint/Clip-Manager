package com.doggy.clip_manager.feature.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class NamePatternTest {
    private fun matching(query: String, vararg names: String): List<String> = names.filter(nameMatcher(query))

    @Test
    fun withoutAWildcard_theQueryMayStandAnywhereInTheName() {
        assertEquals(listOf("My Trip.mp4", "trip"), matching("TRIP", "My Trip.mp4", "trip", "tri.p"))
    }

    @Test
    fun aStar_standsForAnyTextAndThePatternCoversTheWholeName() {
        assertEquals(listOf("a.mp4", "B.MP4", ".mp4"), matching("*.mp4", "a.mp4", "B.MP4", ".mp4", "a.mp4.part", "amp4"))
        assertEquals(listOf("trip", "trip-2025.txt"), matching("trip*", "trip", "trip-2025.txt", "my trip"))
        assertEquals(listOf("2025-여행-서울.jpg"), matching("*여행*", "2025-여행-서울.jpg", "서울.jpg"))
    }

    @Test
    fun aQuestionMark_standsForExactlyOneCharacter() {
        assertEquals(listOf("IMG_1.jpg", "img_가.jpg"), matching("img_?.jpg", "IMG_1.jpg", "img_가.jpg", "img_.jpg", "img_12.jpg"))
    }

    @Test
    fun dotsAndBracketsAreNotSpecial() {
        assertEquals(listOf("[a]+.txt"), matching("[a]+.*", "[a]+.txt", "aa.txt", "[a]+xtxt"))
    }

    @Test
    fun aStarGoesBackWhenALaterPartDoesNotFit() {
        assertEquals(listOf("abcabd"), matching("*ab?", "abcabd", "abcabde"))
    }

    @Test
    fun aSpaceTheKeyboardAddedAfterAWildcardPattern_isIgnored() {
        assertEquals(listOf("a.mp4"), matching("*.mp4 ", "a.mp4"))
    }

    @Test
    fun manyStarsInALongName_finishQuickly() {
        val query = "*a".repeat(40) + "*b"

        assertEquals(emptyList<String>(), matching(query, "a".repeat(255)))
    }
}
