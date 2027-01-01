package com.doggy.clip_manager.feature.network.provider

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.ErrnoException
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.UserFacingException
import com.doggy.clip_manager.feature.network.FakeRemoteClient
import com.doggy.clip_manager.feature.network.R
import com.doggy.clip_manager.feature.network.RemoteClients
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.RemoteFile
import com.doggy.clip_manager.feature.network.RemotePath
import com.doggy.clip_manager.feature.network.nasServer
import com.doggy.clip_manager.feature.network.storeIn
import java.io.FileNotFoundException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

private const val AUTHORITY = "com.example.network"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteFileProviderTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val client = FakeRemoteClient()
    private val photo = checkNotNull(RemotePath.of(listOf("여름 휴가", "a b#1?.jpg")))
    private val photoUri = RemoteAddress("nas-id", photo).toUri(AUTHORITY)
    private lateinit var clients: RemoteClients
    private lateinit var provider: RemoteFileProvider

    @Before
    fun serve() {
        val servers = storeIn(temporary.newFolder()).apply { save(nasServer(), "made-up".toCharArray()) }
        clients = RemoteClients(servers) { client }
        provider = Robolectric.buildContentProvider(RemoteFileProvider::class.java).create(AUTHORITY).get()
        provider.clientsIn = { clients }
        client.put(photo, ByteArray(2_000) { it.toByte() })
    }

    private fun tapServer() = clients.tapped("nas-id")

    @Test
    fun `an address leads back to the same file and names no server`() {
        assertEquals(RemoteAddress("nas-id", photo), RemoteAddress.of(photoUri))
        listOf("192.0.2.10", "minji", "made-up", "photos").forEach { assertFalse(it, photoUri.toString().contains(it)) }
    }

    @Test
    fun `an address with a way out of its folder leads nowhere`() {
        assertNull(RemoteAddress.of(Uri.parse("content://$AUTHORITY/nas-id/%2E%2E/secret.txt")))
        assertNull(RemoteAddress.of(Uri.parse("content://$AUTHORITY/nas-id/a%2Fb.txt")))
        assertNull(RemoteAddress.of(Uri.parse("content://$AUTHORITY/nas-id")))
    }

    @Test
    fun `a query tells name size and date and that nothing may be changed`() {
        tapServer()

        checkNotNull(provider.query(photoUri, null, null, null, null)).use { row ->
            assertTrue(row.moveToFirst())
            assertEquals("a b#1?.jpg", row.getString(row.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)))
            assertEquals(2_000L, row.getLong(row.getColumnIndexOrThrow(OpenableColumns.SIZE)))
            assertEquals(1_000L, row.getLong(row.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)))
            assertEquals(0, row.getInt(row.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_FLAGS)))
        }
        assertEquals("image/jpeg", provider.getType(photoUri))
    }

    @Test
    fun `a name is told without asking the server`() {
        client.failure = RemoteFailure.NO_ANSWER

        checkNotNull(provider.query(photoUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)).use { row ->
            assertTrue(row.moveToFirst())
            assertEquals("a b#1?.jpg", row.getString(0))
        }
    }

    @Test
    fun `a server that the user did not tap in this run is not contacted`() {
        val error = assertThrows(UserFacingException::class.java) { provider.openFile(photoUri, "r") }

        assertEquals(context.getString(R.string.feature_network_failure_not_tapped), error.message)
        assertNull(provider.query(photoUri, null, null, null, null))
    }

    @Test
    fun `a failure is told in plain words and leaves no trace of the server`() {
        tapServer()
        client.failure = RemoteFailure.LOGIN_REFUSED
        ShadowLog.clear()

        val error = assertThrows(UserFacingException::class.java) { provider.openFile(photoUri, "r") }

        assertEquals(context.getString(R.string.feature_network_failure_login_refused), error.message)
        assertNull(error.cause)
        val told = ShadowLog.getLogs().joinToString { "${it.msg} ${it.throwable?.stackTraceToString()}" } + error.stackTraceToString()
        listOf("192.0.2.10", "minji", "made-up").forEach { assertFalse(it, told.contains(it)) }
    }

    @Test
    fun `nothing can be written or deleted`() {
        tapServer()

        listOf("w", "rw", "rwt", "wa").forEach { mode -> assertThrows(mode, FileNotFoundException::class.java) { provider.openFile(photoUri, mode) } }
        assertThrows(SecurityException::class.java) { provider.delete(photoUri, null, null) }
        assertEquals(0, client.openedFiles.size)
    }

    @Test
    fun `a seekable file serves any position and is closed with its descriptor`() {
        val file = client.open(photo)
        var released = false
        val callback = RemoteFileCallback(BlockReader(file)) { released = true }
        val into = ByteArray(100)

        assertEquals(2_000L, callback.onGetSize())
        assertEquals(100, callback.onRead(1_500L, 100, into))
        assertArrayEquals(ByteArray(100) { (1_500 + it).toByte() }, into)
        assertEquals(0, callback.onRead(2_000L, 100, into))

        callback.onRelease()
        assertTrue(released && client.openedFiles.single().closed)
    }

    @Test
    fun `a broken seekable file answers with a read error`() {
        client.failReadsAt = 0L
        val callback = RemoteFileCallback(BlockReader(client.open(photo))) {}

        assertThrows(ErrnoException::class.java) { callback.onRead(0L, 100, ByteArray(100)) }
    }

    @Test
    @Config(shadows = [ShadowKernelPipe::class])
    fun `a reader of the pipe waits for the server until the whole file is there`() {
        val content = ByteArray(300_000) { it.toByte() }
        client.put(photo, content)
        val file = client.open(photo)
        val firstAnswer = CountDownLatch(1)
        val slow = object : RemoteFile by file {
            override fun read(position: Long, into: ByteArray, count: Int): Int {
                firstAnswer.await(5L, TimeUnit.SECONDS)
                return file.read(position, into, count)
            }
        }
        val received = FutureTask { ParcelFileDescriptor.AutoCloseInputStream(pipeOf(BlockReader(slow))).use { it.readBytes() } }
        thread(isDaemon = true, block = received::run)

        assertThrows(TimeoutException::class.java) { received.get(300L, TimeUnit.MILLISECONDS) }
        firstAnswer.countDown()

        assertArrayEquals(content, received.get(10L, TimeUnit.SECONDS))
    }
}
