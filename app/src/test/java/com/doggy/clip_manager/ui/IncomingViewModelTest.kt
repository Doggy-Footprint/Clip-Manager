package com.doggy.clip_manager.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.extension.Incoming
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import com.doggy.clip_manager.ui.fakes.SharedFilesProvider
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class IncomingViewModelTest {
    private val scope = CoroutineScope(Dispatchers.Main)
    private val arrival = CountDownLatch(1)

    @Before
    fun setUp() {
        Robolectric.buildContentProvider(SharedFilesProvider::class.java).create(SharedFilesProvider.AUTHORITY)
        SharedFilesProvider.revokeAll()
    }

    @After
    fun tearDown() {
        arrival.countDown()
        scope.cancel()
    }

    @Test
    fun fileThatArrivesAfterANewerOneOpened_isNotOpened() {
        val late = share("late.txt", opensAfter = arrival)
        val newer = share("newer.txt")
        val newest = share("newest.txt")
        val incoming = IncomingViewModel(ApplicationProvider.getApplicationContext(), TestFileRepository(File("/storage")))
        val opened = mutableListOf<Incoming>()
        scope.launch { incoming.routes.collect { opened += it } }
        incoming.receive(view(late))
        awaitRunningMain(TIMEOUT_MS) { "late.txt" in SharedFilesProvider.filesOpened }
        incoming.receive(view(newer))
        awaitRunningMain(TIMEOUT_MS) { opened.isNotEmpty() }

        arrival.countDown()
        awaitRunningMain(TIMEOUT_MS) { "late.txt" in SharedFilesProvider.namesRead }
        incoming.receive(view(newest))
        awaitRunningMain(TIMEOUT_MS) { text(newest, "newest.txt") in opened }

        assertEquals(listOf(text(newer, "newer.txt"), text(newest, "newest.txt")), opened)
    }

    private fun share(name: String, opensAfter: CountDownLatch = CountDownLatch(0)): Uri =
        SharedFilesProvider.share(name, "text/plain", name.toByteArray(), opensAfter = opensAfter)

    private fun view(uri: Uri) = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/plain")

    private fun text(uri: Uri, name: String): Incoming = Incoming.View(OpenRequest.File(FileOperationSource.Content(uri.toString(), name)))

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
