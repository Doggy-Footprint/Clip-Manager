package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveReadCancellationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun list_cancelledWhileReadingAHugeTarGz_stopsReadingTheArchive() = runBlocking {
        val archive = File(tempFolder.root, "huge.tar.gz")
        check(ProcessBuilder("mkfifo", archive.path).start().waitFor() == 0)
        val consumed = AtomicLong()
        val feeding = AtomicBoolean(true)
        val feeder = thread { feedHugeTarGz(archive, consumed, feeding) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val listing = scope.launch { ArchiveRepository().list(archive) }
            withTimeout(10_000) { while (consumed.get() < BYTES_READ_BEFORE_CANCEL) delay(5) }

            listing.cancel()
            val consumedAtCancel = consumed.get()
            val stopped = withTimeoutOrNull(2_000) { listing.join() } != null
            val consumedAfterCancel = consumed.get() - consumedAtCancel

            assertTrue("listing still running 2 s after cancel", stopped)
            assertTrue("read $consumedAfterCancel bytes after cancel", consumedAfterCancel < BYTES_ALLOWED_AFTER_CANCEL)
        } finally {
            feeding.set(false)
            feeder.join(10_000)
            scope.cancel()
        }
    }

    private fun feedHugeTarGz(fifo: File, consumed: AtomicLong, feeding: AtomicBoolean) {
        val incompressible = Random(7).nextBytes(256 * 1024)
        try {
            val counted = object : FilterOutputStream(FileOutputStream(fifo)) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                    consumed.addAndGet(len.toLong())
                }
            }
            TarArchiveOutputStream(GZIPOutputStream(counted)).use { tar ->
                tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                tar.putArchiveEntry(TarArchiveEntry("huge.bin").apply { size = 1L shl 40 })
                while (feeding.get()) tar.write(incompressible)
            }
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val BYTES_READ_BEFORE_CANCEL = 4L * 1024 * 1024
        const val BYTES_ALLOWED_AFTER_CANCEL = 1L * 1024 * 1024
    }
}
