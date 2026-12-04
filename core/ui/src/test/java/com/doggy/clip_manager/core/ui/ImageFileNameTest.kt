package com.doggy.clip_manager.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageFileNameTest {

    @Test
    fun photoNames_getAnImageThumbnail() {
        val names = listOf("a.jpg", "b.PNG", "c.webp", "IMG_0001.HEIC", "burst.heif", "sticker.avif")

        assertEquals(names.associateWith { true }, names.associateWith(::isImageFileName))
    }

    @Test
    fun videoAndOtherNames_doNotGetAnImageThumbnail() {
        val names = listOf("clip.mp4", "notes.txt", "heic")

        assertEquals(names.associateWith { false }, names.associateWith(::isImageFileName))
    }
}
