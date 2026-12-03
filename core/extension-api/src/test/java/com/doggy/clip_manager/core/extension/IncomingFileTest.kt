package com.doggy.clip_manager.core.extension

import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncomingFileTest {

    @Test
    fun readableVideo_opensItsPathInThePlayer() {
        val incoming = IncomingFile("file:///sdcard/a.mp4", "a.mp4", "video/mp4", "/sdcard/a.mp4")

        assertEquals(OpenRequest.Video("/sdcard/a.mp4"), incoming.openRequest())
    }

    @Test
    fun unreadableVideo_opensTheUriAsAFile() {
        val incoming = IncomingFile("content://chat/7", "clip.mp4", "video/mp4", null)

        assertEquals(content("content://chat/7", "clip.mp4"), incoming.openRequest())
    }

    @Test
    fun readableDocument_opensTheLocalFile() {
        val incoming = IncomingFile("content://files/9", "notes.txt", "text/plain", "/sdcard/notes.txt")

        assertEquals(OpenRequest.File(FileOperationSource.Local(File("/sdcard/notes.txt"))), incoming.openRequest())
    }

    @Test
    fun eachMimeType_opensItsViewer() {
        val expected = mapOf(
            "video/x-matroska" to ViewerKind.VIDEO,
            "video/*" to ViewerKind.VIDEO,
            "audio/mpeg" to ViewerKind.AUDIO,
            "image/png" to ViewerKind.IMAGE,
            "IMAGE/JPEG" to ViewerKind.IMAGE,
            "text/plain" to ViewerKind.TEXT,
            "application/pdf" to ViewerKind.PDF,
            "application/x-cbz" to ViewerKind.CBZ,
            "application/vnd.comicbook+zip" to ViewerKind.CBZ,
        )

        val opened = expected.mapValues { (type, _) -> IncomingFile("content://x/1", "1", type, null).openRequest()?.kind }

        assertEquals(expected, opened)
    }

    @Test
    fun nameWithoutTheTypesExtension_getsOne() {
        assertEquals(content("content://media/42", "IMG_1.png"), IncomingFile("content://media/42", "IMG_1", "image/png", null).openRequest())
        assertEquals(content("content://dl/3", "readme.txt"), IncomingFile("content://dl/3", "readme", "text/plain", null).openRequest())
    }

    @Test
    fun plainZip_opensNothingButAComicSentAsZipStillOpensByItsName() {
        assertNull(IncomingFile("content://dl/4", "photos.zip", "application/zip", null).openRequest())
        assertNull(IncomingFile("file:///sdcard/docs.zip", "docs.zip", "application/zip", "/sdcard/docs.zip").openRequest())
        assertEquals(content("content://dl/6", "issue 1.cbz"), IncomingFile("content://dl/6", "issue 1.cbz", "application/zip", null).openRequest())
    }

    @Test
    fun readablePathWithTheWrongExtension_opensTheUriUnderTheTypesName() {
        val incoming = IncomingFile("content://dl/5", "report", "application/pdf", "/sdcard/Download/report")

        assertEquals(content("content://dl/5", "report.pdf"), incoming.openRequest())
    }

    @Test
    fun missingOrWildcardType_fallsBackToTheName() {
        assertEquals(content("content://x/1", "song.flac"), IncomingFile("content://x/1", "song.flac", null, null).openRequest())
        assertEquals(content("content://x/2", "book.cbz"), IncomingFile("content://x/2", "book.cbz", "*/*", null).openRequest())
    }

    @Test
    fun unknownTypeAndName_opensNothing() {
        assertNull(IncomingFile("content://x/1", "blob.bin", "application/octet-stream", null).openRequest())
        assertNull(IncomingFile("content://x/2", "setup.apk", null, "/sdcard/setup.apk").openRequest())
    }

    private fun content(uri: String, name: String) = OpenRequest.File(FileOperationSource.Content(uri, name))
}
