package com.doggy.clip_manager.feature.network

import android.os.Looper
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class NetworkRouteTest : NetworkRouteHarness() {
    @Test
    fun `a server is added and its folder opens at once`() {
        show(server = null)

        tap("서버 추가")
        compose.onNodeWithText("서버 주소").performTextInput("192.0.2.10/photos")
        compose.onNodeWithText("사용자 이름").performScrollTo().performTextInput("minji")
        compose.onNodeWithText("비밀번호").performScrollTo().performTextInput("made-up")
        compose.onNodeWithText("표시할 이름 (선택)").performScrollTo().performTextInput("거실 NAS")
        tap("저장하고 연결")
        waitFor("여름 휴가", "IMG_2.jpg")

        val saved = (store.saved.value as SavedServers.Readable).servers.single()
        assertEquals(nasServer(id = saved.id), saved)
        assertEquals("made-up", store.credentialsOf(saved.id)?.password?.concatToString())
    }

    @Test
    fun `a form with a missing share says so and is not saved`() {
        show(server = null)

        tap("서버 추가")
        compose.onNodeWithText("서버 주소").performTextInput("192.0.2.10")
        tap("저장하고 연결")

        waitFor("공유 폴더 이름 하나만 입력하세요")
        assertEquals(SavedServers.Readable(emptyList()), store.saved.value)
    }

    @Test
    fun `folders come first and names follow the order of their numbers`() {
        show()
        tap("거실 NAS")
        waitFor("여름 휴가", "IMG_2.jpg", "IMG_10.jpg")

        assertTrue(top("여름 휴가") < top("book.zip") && top("book.zip") < top("IMG_2.jpg") && top("IMG_2.jpg") < top("IMG_10.jpg"))
        assertEquals(0, count(".hidden.jpg"))
    }

    @Test
    fun `back leads up through the folders to the servers without asking again`() {
        show()
        openHoliday()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("IMG_10.jpg")
        compose.onNodeWithContentDescription("뒤로").performClick()
        waitFor("거실 NAS", "서버 추가")

        assertEquals(listOf(RemotePath.ROOT, holiday), client.listed.toList())
    }

    @Test
    fun `no server is contacted before the user taps it even after a restart in a folder`() {
        savedState["network.server"] = "nas-id"
        savedState["network.path"] = arrayListOf("여름 휴가")
        show()

        waitFor("서버에 연결되어 있지 않습니다")
        assertEquals(0, client.listed.size)
        assertNull(clients.alreadyTapped("nas-id"))

        tap("연결")
        waitFor("clip.mp4")
    }

    @Test
    fun `a failed connection tells why and can be tried again`() {
        client.failure = RemoteFailure.NO_ANSWER
        show()
        tap("거실 NAS")
        waitFor("열 수 없습니다", "서버가 제때 응답하지 않았습니다")

        client.failure = null
        tap("다시 시도")

        waitFor("IMG_2.jpg")
    }

    @Test
    fun `a refused login leads to the form of the server`() {
        client.failure = RemoteFailure.LOGIN_REFUSED
        show()
        tap("거실 NAS")
        waitFor("사용자 이름이나 비밀번호가 맞지 않습니다")

        tap("서버 편집")

        waitFor("저장하고 연결", "그대로 두려면 비워 두세요")
    }

    @Test
    fun `a picture opens with the other pictures of the folder`() {
        show()
        tap("거실 NAS")
        tap("IMG_2.jpg")

        compose.waitRunningMain(TIMEOUT_MS) { navigator.opened.size == 1 }
        val slot = navigator.opened.single()
        assertEquals(OpenRequest.File(sourceOf("IMG_2.jpg")), slot.request)
        assertEquals(listOf("IMG_2.jpg", "IMG_10.jpg").map { OpenRequest.File(sourceOf(it)) }, slot.queue)
    }

    @Test
    fun `an archive opens in the file browser and an unknown type is explained`() {
        show()
        tap("거실 NAS")
        tap("book.zip")
        compose.waitRunningMain(TIMEOUT_MS) { navigator.browsing == sourceOf("book.zip") }

        tap("notes.unknown")

        waitFor("이 앱에서 열 수 없는 형식입니다. 다운로드하거나 공유해 보세요")
        assertEquals(0, navigator.opened.size)
    }

    @Test
    fun `a folder cannot be selected and the selection ends when the folder is left`() {
        show()
        tap("거실 NAS")
        hold("IMG_2.jpg")
        compose.onNodeWithText("여름 휴가").performClick()
        compose.waitForIdle()

        assertEquals(listOf(sourceOf("IMG_2.jpg")), operations.selected.value)
        assertEquals(listOf(RemotePath.ROOT), client.listed.toList())

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitRunningMain(TIMEOUT_MS) { !operations.selectionMode.value }
        waitFor("IMG_2.jpg")
    }

    @Test
    fun `a server is removed only after a question`() {
        show()
        waitFor("거실 NAS")
        compose.onNodeWithContentDescription("거실 NAS 메뉴").performClick()
        tap("삭제")
        waitFor("‘거실 NAS’ 서버를 삭제할까요?")
        assertEquals(1, (store.saved.value as SavedServers.Readable).servers.size)

        tap("삭제")

        waitFor("연결할 서버가 없습니다")
        assertNull(store.server("nas-id"))
    }

    @Test
    fun `names that a server sends twice and a long list are shown`() {
        client.folders[RemotePath.ROOT] = RemoteListing(List(5_000) { file("IMG_$it.jpg") } + file("IMG_7.jpg"), truncated = true)
        show()
        tap("거실 NAS")
        waitFor("IMG_0.jpg", "항목이 너무 많아 20000개까지만 보여 줍니다")

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("IMG_40.jpg"))

        assertEquals(1, count("IMG_40.jpg"))
    }

    @Test
    fun `going back shows the servers at once while a server does not answer`() {
        client.answering.lock()
        try {
            show()
            tap("거실 NAS")
            compose.waitRunningMain(TIMEOUT_MS) { client.listed.size == 1 }

            compose.onNodeWithContentDescription("뒤로").performClick()
            compose.waitForIdle()

            assertEquals(1, count("서버 추가"))
        } finally {
            client.answering.unlock()
        }
    }

    @Test
    fun `the connection of a removed server is hung up away from the main thread`() {
        show()
        tap("거실 NAS")
        waitFor("IMG_2.jpg")
        compose.onNodeWithContentDescription("뒤로").performClick()
        waitFor("서버 추가")

        compose.onNodeWithContentDescription("거실 NAS 메뉴").performClick()
        tap("삭제")
        waitFor("‘거실 NAS’ 서버를 삭제할까요?")
        tap("삭제")

        compose.waitRunningMain(TIMEOUT_MS) { client.closedOn != null }
        assertNotSame(Looper.getMainLooper().thread, client.closedOn)
        assertNull(clients.alreadyTapped("nas-id"))
    }
}
