package com.doggy.clip_manager.feature.fileinfo

import com.doggy.clip_manager.core.model.TagGender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelMatchingTest {
    private fun known(vararg names: String, starred: Set<String> = emptySet()) =
        names.mapIndexed { index, name -> StoredLabel(index.toLong(), checkNotNull(Label.parse(name)), name in starred, useCount = 0) }

    private fun List<StoredLabel>.names() = map { it.label.name.text }

    @Test
    fun matching_ignoresCaseAndTreatsUnderscoreAsSpace() {
        val known = known("Night_View", "nightview", "Day view")

        assertEquals(listOf("Night_View"), known.matching("NIGHT v").names())
        assertEquals(listOf("Night_View"), known.matching("night_v").names())
    }

    @Test
    fun matching_putsStarredFirstThenNamesThatStartWithTheInput() {
        val known = known("sunset sea", "sea", "deep sea", "red sea", starred = setOf("red sea"))

        assertEquals(listOf("red sea", "sea", "sunset sea", "deep sea"), known.matching("sea").names())
    }

    @Test
    fun matching_withoutInput_keepsEveryNameAndPutsStarredFirst() {
        assertEquals(listOf("b", "a", "c"), known("a", "b", "c", starred = setOf("b")).matching("  ").names())
    }

    @Test
    fun parse_dropsSpaceAroundTheNameAndRefusesNamesWithNothingInThem() {
        assertEquals("Big Cat", Label.parse("  Big Cat ")?.name?.text)
        assertNull(Label.parse(" _ "))
    }

    @Test
    fun key_separatesTheSameNameByGender() {
        val female = checkNotNull(Label.parse("Kim_A", TagGender.FEMALE))
        val male = checkNotNull(Label.parse("kim a", TagGender.MALE))

        assertEquals(female.key.name, male.key.name)
        assertEquals(false, female.key == male.key)
    }
}
