package com.doggy.clip_manager.feature.network

import androidx.compose.ui.test.hasText
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

internal class NetworkDownloadTest : NetworkRouteHarness() {
    @Test
    fun `a file is downloaded whole and another staged copy stays staged`() {
        val waiting = listOf(FileOperationSource.Local(File(phone, "other.txt")))
        operations.stage(move = true, sources = waiting)
        show()
        openHoliday()

        hold("clip.mp4")
        tap("다운로드")
        compose.waitRunningMain(TIMEOUT_MS) { File(downloads, "clip.mp4").exists() && !operations.busy.value }

        assertArrayEquals(clip, File(downloads, "clip.mp4").readBytes())
        assertEquals(waiting to true, operations.staged.value to operations.stagedMove.value)
        waitFor("‘Download’ 폴더에 1개를 복사했습니다")
    }

    @Test
    fun `a download does not replace a file without a question`() {
        val existing = File(downloads.apply { mkdirs() }, "clip.mp4").apply { writeText("mine") }
        show()
        openHoliday()

        hold("clip.mp4")
        tap("다운로드")
        waitFor("이름 충돌")
        assertEquals("mine", existing.readText())
        tap("자동 이름 변경")

        compose.waitRunningMain(TIMEOUT_MS) { downloads.list().orEmpty().size == 2 && !operations.busy.value }
        assertEquals("mine", existing.readText())
    }

    @Test
    fun `a file that the server cuts short leaves nothing in the phone`() {
        client.put(checkNotNull(holiday.child("clip.mp4")), clip, claimedSize = clip.size + 1_000L)
        show()
        openHoliday()

        hold("clip.mp4")
        tap("다운로드")
        compose.waitRunningMain(TIMEOUT_MS) { client.openedFiles.any { it.closed } && !operations.busy.value }

        assertEquals(emptyList<String>(), downloads.list().orEmpty().toList())
    }

    private fun assertNothingArrived() = assertEquals(emptyList<String>(), downloads.list().orEmpty().toList())

    @Test
    fun `files that claim more than any disk holds are refused before the download`() {
        client.folders[holiday] = RemoteListing(listOf(file("clip.mp4", Long.MAX_VALUE), file("clip2.mp4", Long.MAX_VALUE)))
        freeBytes = SPARE_BYTES + 1_000_000L
        show()
        openHoliday()

        hold("clip.mp4")
        tap("clip2.mp4")
        tap("다운로드")
        compose.waitRunningMain(TIMEOUT_MS) { compose.onAllNodes(hasText("저장 공간이 부족합니다", substring = true)).fetchSemanticsNodes().isNotEmpty() }

        assertEquals(0, client.openedFiles.size)
        assertNothingArrived()
    }

    @Test
    fun `a file that turns out larger than the phone stops the download`() {
        client.put(checkNotNull(holiday.child("clip.mp4")), clip, claimedSize = Long.MAX_VALUE)
        freeBytes = SPARE_BYTES + 1_000_000L
        show()
        openHoliday()

        hold("clip.mp4")
        tap("다운로드")
        waitFor("저장 공간이 부족해 다운로드를 멈췄습니다")

        compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value }
        assertNothingArrived()
    }

    @Test
    fun `a file that never ends stops at the room of the phone and leaves nothing`() {
        val endless = EndlessFile(eagerBytes = 2L * 1024 * 1024)
        client.endless[checkNotNull(holiday.child("clip.mp4"))] = endless
        freeBytes = SPARE_BYTES + 1_000_000L
        show()
        openHoliday()

        hold("clip.mp4")
        tap("다운로드")
        waitFor("저장 공간이 부족해 다운로드를 멈췄습니다")
        endless.rest.countDown()

        compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value && endless.closed }
        assertNothingArrived()
    }

    @Test
    fun `a download waits while another copy runs`() {
        show()
        openHoliday()
        val slow = EndlessFile(eagerBytes = 0L)
        client.endless[checkNotNull(holiday.child("IMG_3.jpg"))] = slow
        val elsewhere = File(phone, "elsewhere").apply { mkdirs() }
        compose.runOnUiThread {
            operations.stage(move = false, sources = listOf(sourceOf("IMG_3.jpg", holiday)))
            operations.paste(OperationDestination.Directory(elsewhere))
        }

        hold("clip.mp4")
        tap("다운로드")
        waitFor("다른 작업이 끝난 뒤에 다시 하세요")
        compose.runOnUiThread { operations.cancelTransfer() }
        slow.rest.countDown()

        compose.waitRunningMain(TIMEOUT_MS) { !operations.busy.value && slow.closed }
        assertNothingArrived()
        assertEquals(emptyList<String>(), elsewhere.list().orEmpty().toList())
    }
}
