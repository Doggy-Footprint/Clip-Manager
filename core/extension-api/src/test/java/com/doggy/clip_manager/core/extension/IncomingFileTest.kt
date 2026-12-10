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

        assertEquals(Incoming.View(OpenRequest.Video("/sdcard/a.mp4")), incoming.route())
    }

    @Test
    fun unreadableVideo_opensTheUriAsAFile() {
        val incoming = IncomingFile("content://chat/7", "clip.mp4", "video/mp4", null)

        assertEquals(view(content("content://chat/7", "clip.mp4")), incoming.route())
    }

    @Test
    fun readableDocument_opensTheLocalFile() {
        val incoming = IncomingFile("content://files/9", "notes.txt", "text/plain", "/sdcard/notes.txt")

        assertEquals(view(FileOperationSource.Local(File("/sdcard/notes.txt"))), incoming.route())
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

        val opened = expected.mapValues { (type, _) -> (IncomingFile("content://x/1", "1", type, null).route() as? Incoming.View)?.request?.kind }

        assertEquals(expected, opened)
    }

    @Test
    fun nameWithoutTheTypesExtension_getsOne() {
        assertEquals(view(content("content://media/42", "IMG_1.png")), IncomingFile("content://media/42", "IMG_1", "image/png", null).route())
        assertEquals(view(content("content://dl/3", "readme.txt")), IncomingFile("content://dl/3", "readme", "text/plain", null).route())
    }

    @Test
    fun zip_browsesTheArchiveButAComicSentAsZipStillOpensByItsName() {
        assertEquals(browse(content("content://dl/4", "photos.zip")), IncomingFile("content://dl/4", "photos.zip", "application/zip", null).route())
        assertEquals(
            browse(FileOperationSource.Local(File("/sdcard/docs.zip"))),
            IncomingFile("file:///sdcard/docs.zip", "docs.zip", "application/zip", "/sdcard/docs.zip").route(),
        )
        assertEquals(view(content("content://dl/6", "issue 1.cbz")), IncomingFile("content://dl/6", "issue 1.cbz", "application/zip", null).route())
    }

    @Test
    fun zipTypeWithoutTheExtension_browsesTheUriUnderAZipName() {
        assertEquals(browse(content("content://mail/8", "attachment.zip")), IncomingFile("content://mail/8", "attachment", "application/x-zip-compressed", null).route())
        assertEquals(
            browse(content("content://dl/9", "backup.zip")),
            IncomingFile("content://dl/9", "backup", "application/zip", "/sdcard/Download/backup").route(),
        )
    }

    @Test
    fun readablePathWithTheWrongExtension_opensTheUriUnderTheTypesName() {
        val incoming = IncomingFile("content://dl/5", "report", "application/pdf", "/sdcard/Download/report")

        assertEquals(view(content("content://dl/5", "report.pdf")), incoming.route())
    }

    @Test
    fun missingOrWildcardType_fallsBackToTheName() {
        assertEquals(view(content("content://x/1", "song.flac")), IncomingFile("content://x/1", "song.flac", null, null).route())
        assertEquals(view(content("content://x/2", "book.cbz")), IncomingFile("content://x/2", "book.cbz", "*/*", null).route())
        assertEquals(browse(content("content://x/3", "pages.zip")), IncomingFile("content://x/3", "pages.zip", "*/*", null).route())
        assertEquals(browse(content("content://x/4", "PAGES.ZIP")), IncomingFile("content://x/4", "PAGES.ZIP", null, null).route())
    }

    @Test
    fun unknownTypeAndName_opensNothing() {
        assertNull(IncomingFile("content://x/1", "blob.bin", "application/octet-stream", null).route())
        assertNull(IncomingFile("content://x/2", "setup.apk", null, "/sdcard/setup.apk").route())
    }

    private fun content(uri: String, name: String) = FileOperationSource.Content(uri, name)

    private fun view(source: FileOperationSource) = Incoming.View(OpenRequest.File(source))

    private fun browse(archive: FileOperationSource) = Incoming.Browse(archive)
}
