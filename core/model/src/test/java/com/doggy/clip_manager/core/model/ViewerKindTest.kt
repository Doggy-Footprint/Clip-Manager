package com.doggy.clip_manager.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerKindTest {

    @Test
    fun commonTextFormats_openAsText() {
        val names = listOf(
            "notes.txt", "README.md", "guide.markdown", "data.json", "layout.xml", "table.csv", "table.tsv",
            "app.log", "setup.ini", "nginx.conf", "setup.cfg", "ci.yaml", "ci.yml", "local.properties",
            "Cargo.toml", "movie.srt", "movie.vtt", "movie.ass", "index.html", "index.htm", "site.css",
            "app.js", "Main.kt", "Main.java", "run.py", "run.sh", "main.c", "main.cpp", "main.h",
            "build.gradle", "schema.sql",
        )

        assertEquals(names.associateWith { ViewerKind.TEXT }, names.associateWith(ViewerKind::of))
    }

    @Test
    fun heifAndAvifPhotos_openAsImages() {
        val names = listOf("IMG_0001.HEIC", "burst.heif", "sticker.avif")

        assertEquals(names.associateWith { ViewerKind.IMAGE }, names.associateWith(ViewerKind::of))
    }

    @Test
    fun transportStream_staysVideo() {
        assertEquals(ViewerKind.VIDEO, ViewerKind.of("clip.ts"))
        assertEquals(ViewerKind.VIDEO, ViewerKind.of("CLIP.TS"))
    }

    @Test
    fun extensionCase_doesNotMatter() {
        assertEquals(ViewerKind.TEXT, ViewerKind.of("CHANGELOG.MD"))
    }

    @Test
    fun unknownOrMissingExtension_isUnsupported() {
        assertEquals(ViewerKind.UNSUPPORTED, ViewerKind.of("archive.bin"))
        assertEquals(ViewerKind.UNSUPPORTED, ViewerKind.of("Makefile"))
        assertEquals(ViewerKind.UNSUPPORTED, ViewerKind.of("json"))
    }

    @Test
    fun everyDeclaredExtension_resolvesToItsOwnKind() {
        val declared = ViewerKind.entries.flatMap { kind -> kind.extensions.map { "file.$it" to kind } }

        assertEquals(declared, declared.map { (name, _) -> name to ViewerKind.of(name) })
    }

    @Test
    fun mediaKind_isSetOnlyForVideoAudioAndImages() {
        val expected = mapOf("clip.mp4" to MediaKind.VIDEO, "song.FLAC" to MediaKind.AUDIO, "photo.heic" to MediaKind.IMAGE) +
            listOf("book.pdf", "notes.txt", "comic.cbz", "archive.bin", "Makefile").associateWith { null }

        assertEquals(expected, expected.mapValues { (name, _) -> ViewerKind.of(name).mediaKind })
    }
}
