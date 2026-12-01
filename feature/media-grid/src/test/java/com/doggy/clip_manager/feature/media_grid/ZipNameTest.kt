package com.doggy.clip_manager.feature.media_grid

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipNameTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parse_addsTheSuffixOnlyWhenItIsMissing() {
        val dir = tempFolder.root
        assertEquals(ZipName.Valid(File(dir, "trip.zip")), parseZipName(" trip ", dir))
        assertEquals(ZipName.Valid(File(dir, "trip.ZIP")), parseZipName("trip.ZIP", dir))
    }

    @Test
    fun parse_namesTheReasonForEveryRejectedName() {
        val dir = tempFolder.root
        File(dir, "taken.zip").writeBytes(ByteArray(1))
        val cases = mapOf(
            "" to R.string.feature_media_grid_zip_name_empty,
            ".zip" to R.string.feature_media_grid_zip_name_empty,
            "a/b" to R.string.feature_media_grid_zip_name_illegal_character,
            "a\u0000b" to R.string.feature_media_grid_zip_name_illegal_character,
            "가".repeat(84) to R.string.feature_media_grid_zip_name_too_long,
            "taken" to R.string.feature_media_grid_zip_name_taken,
        )
        assertEquals(cases.mapValues { ZipName.Invalid(it.value) }, cases.mapValues { parseZipName(it.key, dir) })
    }

    @Test
    fun defaultName_skipsNamesAlreadyTaken() {
        val dir = tempFolder.root
        assertEquals("동영상.zip", defaultZipName("동영상", dir))
        File(dir, "동영상.zip").writeBytes(ByteArray(1))
        File(dir, "동영상 (2).zip").writeBytes(ByteArray(1))
        assertEquals("동영상 (3).zip", defaultZipName("동영상", dir))
    }
}
