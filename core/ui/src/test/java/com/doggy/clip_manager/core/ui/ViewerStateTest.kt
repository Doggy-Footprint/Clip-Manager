package com.doggy.clip_manager.core.ui

import android.system.ErrnoException
import android.system.OsConstants
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ViewerStateTest {

    private fun openFailure(errno: Int, text: String): FileNotFoundException =
        FileNotFoundException("/storage/emulated/0/test/a.jpg: open failed: $text").apply { initCause(ErrnoException("open", errno)) }

    private fun failedWith(error: Exception): ViewerState<Unit> = runBlocking { loadViewerState<Unit> { throw error } }

    @Test
    fun openingADeletedFile_saysTheFileIsGone_notTheRawErrno() {
        val shown = failedWith(openFailure(OsConstants.ENOENT, "ENOENT (No such file or directory)"))

        assertEquals(ViewerState.Failed("파일을 찾을 수 없습니다"), shown)
    }

    @Test
    fun openingAFileTheAppMayNotRead_saysPermissionIsMissing() {
        val shown = failedWith(openFailure(OsConstants.EACCES, "EACCES (Permission denied)"))

        assertEquals(ViewerState.Failed("권한이 없어 파일에 접근할 수 없습니다"), shown)
    }

    @Test
    fun aViewersOwnSentence_isShownAsWritten() {
        val shown = failedWith(IllegalStateException("지원하지 않는 형식입니다"))

        assertEquals(ViewerState.Failed("지원하지 않는 형식입니다"), shown)
    }

    @Test
    fun openingContentThatCannotBeRead_saysItCannotOpen_notTheLibraryText() {
        val shown = failedWith(IOException("file not in PDF format or corrupted"))

        assertEquals(ViewerState.Failed("파일을 열 수 없습니다"), shown)
    }

    @Test
    fun aFileTooLargeForTheMemory_saysItCannotOpen() {
        val shown = runBlocking { loadViewerState<Unit> { throw OutOfMemoryError() } }

        assertEquals(ViewerState.Failed("파일을 열 수 없습니다"), shown)
    }

    @Test
    fun aCancelledLoad_isNotShownAsAFailure() {
        assertThrows(CancellationException::class.java) { failedWith(CancellationException("the viewer closed")) }
    }
}
