package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val COPY_SUFFIX = ".clip-rotation"
private const val COARSEST_CLOCK_MS = 2_000L

private val copyName = Regex("""\.[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""" + Regex.escape(COPY_SUFFIX))

@Singleton
internal class RotationSaver(
    private val context: Context,
    private val openCopy: (File) -> FileOutputStream,
    private val replace: (copy: File, photo: File) -> Boolean,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, ::FileOutputStream, File::renameTo)

    private val journal by lazy { File(context.noBackupFilesDir, "pending-rotations") }
    private val oneAtATime = Mutex()

    suspend fun save(photo: File, quarterTurns: Int) = onStorage {
        val orientation = (ExifInterface(photo.path).orientation() ?: Orientation.NORMAL).turnedClockwise(quarterTurns)
        val start = retaggedStart(photo, orientation)
        withCopyBeside(photo) { copy ->
            openCopy(copy).use { output ->
                start.followedByTheRestOf(photo).use { it.copyTo(output) }
                output.fd.sync()
            }
            val intact = start.followedByTheRestOf(photo).use { expected -> copy.inputStream().use { sameBytes(expected, it) } }
            if (!intact) throw IOException("the copy reads back different")
            if (ExifInterface(copy.path).orientation() != orientation) throw IOException("the copy has another orientation")
            if (!samePixels(photo, copy)) throw IOException("the copy decodes to other pixels")
            copy.stampAfter(photo)
            if (!replace(copy, photo)) throw IOException("the copy cannot replace ${photo.name}")
        }
    }

    suspend fun discardLeftovers() = onStorage {
        journal.listFiles().orEmpty().forEach { record ->
            val leftover = File(record.readText())
            if (copyName.matches(leftover.name)) discard(leftover) else record.delete()
        }
    }

    private suspend fun <T> onStorage(block: () -> T): T = oneAtATime.withLock { withContext(Dispatchers.IO) { block() } }

    private fun withCopyBeside(photo: File, block: (File) -> Unit) {
        val copy = File(photo.absoluteFile.parentFile, ".${UUID.randomUUID()}$COPY_SUFFIX")
        try {
            journal.mkdirs()
            recordOf(copy).writeText(copy.path)
            block(copy)
        } finally {
            discard(copy)
        }
    }

    private fun discard(copy: File) {
        copy.delete()
        if (!copy.exists() && copy.parentFile?.isDirectory == true) recordOf(copy).delete()
    }

    private fun recordOf(copy: File) = File(journal, copy.name)
}

private fun File.stampAfter(photo: File) {
    val earliest = photo.lastModified() + COARSEST_CLOCK_MS
    if (lastModified() < earliest) setLastModified(earliest)
}

private fun sameBytes(expected: InputStream, actual: InputStream): Boolean {
    val wanted = ByteArray(DEFAULT_BUFFER_SIZE)
    val found = ByteArray(DEFAULT_BUFFER_SIZE)
    val rest = DataInputStream(actual)
    while (true) {
        val count = expected.read(wanted)
        if (count < 0) return rest.read() < 0
        rest.readFully(found, 0, count)
        if ((0 until count).any { wanted[it] != found[it] }) return false
    }
}

private fun samePixels(photo: File, copy: File): Boolean {
    val original = decoded(photo) ?: return false
    return decoded(copy)?.sameAs(original) == true
}

private fun decoded(photo: File): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(photo.path, options)
    return BitmapFactory.decodeFile(photo.path, BitmapFactory.Options().apply { inSampleSize = fitSample(options.outWidth, options.outHeight) })
}
