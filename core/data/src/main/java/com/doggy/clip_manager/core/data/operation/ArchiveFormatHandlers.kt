package com.doggy.clip_manager.core.data.operation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException as Zip4jException
import net.lingala.zip4j.model.FileHeader
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

internal data class TarPlace(val header: Int, val content: Int?)

internal data class RawArchiveEntry(
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val symlinkTarget: String? = null,
    val modifiedMillis: Long? = null,
    val crc: Long? = null,
    val tarPlace: TarPlace? = null,
)

internal class RawListing(val entries: List<RawArchiveEntry>, val holdsMore: Boolean)

internal class EntryOrigin(val entry: RawArchiveEntry, val reader: ArchiveEntryReader)

internal sealed interface WritableArchiveEntry {
    val path: String
    val origin: EntryOrigin?

    data class Folder(override val path: String, override val origin: EntryOrigin? = null) : WritableArchiveEntry

    class Data(
        override val path: String,
        val size: Long,
        val meter: TransferMeter,
        override val origin: EntryOrigin? = null,
        val open: () -> InputStream,
    ) : WritableArchiveEntry
}

internal val WritableArchiveEntry.modifiedMillis: Long? get() = origin?.entry?.modifiedMillis

internal suspend fun WritableArchiveEntry.Data.writeTo(output: OutputStream) {
    meter.startFile(path.substringAfterLast('/'))
    open().use { it.pumpTo(output, meter) }
    meter.finishFile()
}

internal interface ArchiveEntryReader : Closeable {
    fun open(entry: RawArchiveEntry): InputStream

    fun storedCrc(entry: RawArchiveEntry): Long?
}

internal enum class ArchiveFormat { ZIP, SEVEN_Z, TAR, TAR_GZ, TAR_XZ }

internal object ArchiveFormats {
    private val suffixes = listOf(
        ".zip" to ArchiveFormat.ZIP,
        ".cbz" to ArchiveFormat.ZIP,
        ".7z" to ArchiveFormat.SEVEN_Z,
        ".tar.gz" to ArchiveFormat.TAR_GZ,
        ".tgz" to ArchiveFormat.TAR_GZ,
        ".tar.xz" to ArchiveFormat.TAR_XZ,
        ".tar" to ArchiveFormat.TAR,
    )

    private fun suffixOf(fileName: String): Pair<String, ArchiveFormat>? =
        suffixes.firstOrNull { (suffix, _) -> fileName.endsWith(suffix, ignoreCase = true) }

    fun detect(fileName: String): ArchiveFormat? = suffixOf(fileName)?.second

    fun stem(fileName: String): String =
        suffixOf(fileName)?.let { (suffix, _) -> fileName.dropLast(suffix.length) }?.ifEmpty { null } ?: fileName

    fun handlerFor(format: ArchiveFormat): ArchiveFormatHandler = when (format) {
        ArchiveFormat.ZIP -> ZipFormatHandler
        ArchiveFormat.SEVEN_Z -> SevenZFormatHandler
        ArchiveFormat.TAR -> TarFormatHandler(TarCompression.NONE)
        ArchiveFormat.TAR_GZ -> TarFormatHandler(TarCompression.GZIP)
        ArchiveFormat.TAR_XZ -> TarFormatHandler(TarCompression.XZ)
    }
}

internal interface ArchiveFormatHandler {
    suspend fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry>
    suspend fun readListing(archive: File, password: CharArray?): RawListing = RawListing(readEntries(archive, password), holdsMore = false)
    fun isEncrypted(archive: File): Boolean
    fun reader(archive: File, password: CharArray?): ArchiveEntryReader
    suspend fun write(target: File, entries: List<WritableArchiveEntry>)
}

private fun zip4jFailure(e: Zip4jException): ArchiveException {
    val typeName = e.type?.name.orEmpty()
    return ArchiveException(
        when {
            typeName.contains("PASSWORD") -> ArchiveFailure.WRONG_PASSWORD
            typeName.contains("UNSUPPORT") -> ArchiveFailure.UNSUPPORTED_METHOD
            else -> ArchiveFailure.CORRUPT
        },
    )
}

private val SUPPORTED_ZIP_METHODS = setOf(0, 8, 99)

private const val EOCD_SIGNATURE = 0x06054b50
private const val CEN_SIGNATURE = 0x02014b50
private const val EOCD_FIXED_SIZE = 22
private const val CEN_FIXED_SIZE = 46
private const val MAX_COMMENT_SIZE = 65535
private const val UTF8_NAME_FLAG = 0x0800

private val cp949: Charset by lazy {
    Charset.forName(listOf("x-windows-949", "MS949", "windows-949", "EUC-KR").first(Charset::isSupported))
}

private val cp437: Charset by lazy { Charset.forName("Cp437") }

private class CentralDirectoryEntry(val method: Int, val namedInUtf8: Boolean, val name: ByteArray) {
    val decodedName: String
        get() = if (namedInUtf8) String(name, Charsets.UTF_8) else name.strictlyIn(Charsets.UTF_8) ?: name.strictlyIn(cp949) ?: String(name, cp437)
}

private fun readLeShort(buffer: ByteArray, offset: Int): Int =
    (buffer[offset].toInt() and 0xFF) or ((buffer[offset + 1].toInt() and 0xFF) shl 8)

private fun readLeInt(buffer: ByteArray, offset: Int): Int =
    (buffer[offset].toInt() and 0xFF) or
        ((buffer[offset + 1].toInt() and 0xFF) shl 8) or
        ((buffer[offset + 2].toInt() and 0xFF) shl 16) or
        ((buffer[offset + 3].toInt() and 0xFF) shl 24)

private fun readLeUInt(buffer: ByteArray, offset: Int): Long = readLeInt(buffer, offset).toLong() and 0xFFFFFFFFL

private fun readCentralDirectory(archive: File): List<CentralDirectoryEntry>? =
    RandomAccessFile(archive, "r").use { raf ->
        val fileLength = raf.length()
        if (fileLength < EOCD_FIXED_SIZE) return null
        val scanSize = minOf(fileLength, (EOCD_FIXED_SIZE + MAX_COMMENT_SIZE).toLong()).toInt()
        val tail = ByteArray(scanSize)
        raf.seek(fileLength - scanSize)
        raf.readFully(tail)
        var eocdOffset = -1
        for (i in tail.size - EOCD_FIXED_SIZE downTo 0) {
            if (readLeInt(tail, i) == EOCD_SIGNATURE) {
                eocdOffset = i
                break
            }
        }
        if (eocdOffset < 0) return null
        val totalEntries = readLeShort(tail, eocdOffset + 10)
        val centralDirOffset = readLeUInt(tail, eocdOffset + 16)
        if (centralDirOffset < 0 || centralDirOffset >= fileLength) return null
        val entries = mutableListOf<CentralDirectoryEntry>()
        raf.seek(centralDirOffset)
        val header = ByteArray(CEN_FIXED_SIZE)
        repeat(totalEntries) {
            raf.readFully(header)
            if (readLeInt(header, 0) != CEN_SIGNATURE) return null
            val name = ByteArray(readLeShort(header, 28)).also { raf.readFully(it) }
            entries += CentralDirectoryEntry(readLeShort(header, 10), readLeShort(header, 8) and UTF8_NAME_FLAG != 0, name)
            raf.skipBytes(readLeShort(header, 30) + readLeShort(header, 32))
        }
        entries
    }

private fun ByteArray.strictlyIn(charset: Charset): String? = try {
    charset.newDecoder().decode(ByteBuffer.wrap(this)).toString()
} catch (e: CharacterCodingException) {
    null
}

private fun openZip(archive: File): ZipFile {
    val central = try {
        readCentralDirectory(archive)
    } catch (_: IOException) {
        null
    }
    if (central != null && central.any { it.method !in SUPPORTED_ZIP_METHODS }) throw ArchiveException(ArchiveFailure.UNSUPPORTED_METHOD)
    val zipFile = try {
        ZipFile(archive)
    } catch (e: Exception) {
        throw ArchiveException(ArchiveFailure.CORRUPT)
    }
    val headers = try {
        zipFile.fileHeaders
    } catch (e: Zip4jException) {
        throw zip4jFailure(e)
    } catch (e: Exception) {
        throw ArchiveException(ArchiveFailure.CORRUPT)
    }
    if (central != null && central.size == headers.size) headers.zip(central).forEach { (header, entry) -> header.fileName = entry.decodedName }
    return zipFile
}

private val FileHeader.knownCrc: Long? get() = crc.takeUnless { isEncrypted || isDirectory }

internal object ZipFormatHandler : ArchiveFormatHandler {
    override suspend fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry> {
        val job = currentCoroutineContext().job
        val zipFile = openZip(archive)
        val headers: List<FileHeader> = zipFile.fileHeaders
        val encrypted = headers.any { it.isEncrypted }
        if (encrypted) {
            if (password == null) throw ArchiveException(ArchiveFailure.PASSWORD_REQUIRED)
            val sample = headers.firstOrNull { !it.isDirectory }
            if (sample != null) {
                try {
                    zipFile.setPassword(password)
                    zipFile.getInputStream(sample).stoppedBy(job).use { it.drain() }
                } catch (e: Zip4jException) {
                    throw zip4jFailure(e)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw ArchiveException(ArchiveFailure.CORRUPT)
                }
            }
        }
        return headers.map {
            RawArchiveEntry(
                path = it.fileName.trimEnd('/'),
                isDirectory = it.isDirectory,
                size = it.uncompressedSize,
                modifiedMillis = it.lastModifiedTimeEpoch,
                crc = it.knownCrc,
            )
        }
    }

    override fun isEncrypted(archive: File): Boolean = try {
        ZipFile(archive).fileHeaders.any { it.isEncrypted }
    } catch (_: Zip4jException) {
        false
    }

    override fun reader(archive: File, password: CharArray?): ArchiveEntryReader {
        val zipFile = openZip(archive)
        if (password != null) zipFile.setPassword(password)
        return ZipEntryReader(zipFile, password != null)
    }

    override suspend fun write(target: File, entries: List<WritableArchiveEntry>) {
        ZipArchiveOutputStream(target).use { out ->
            for (entry in entries) {
                out.putArchiveEntry(entry.zipEntry())
                if (entry is WritableArchiveEntry.Data) entry.writeTo(out)
                out.closeArchiveEntry()
            }
        }
    }

    private fun WritableArchiveEntry.zipEntry(): ZipArchiveEntry {
        val zipped = ZipArchiveEntry(if (this is WritableArchiveEntry.Folder) "${path.trimEnd('/')}/" else path)
        modifiedMillis?.let { zipped.time = it }
        val original = origin?.let { (it.reader as? ZipEntryReader)?.header(it.entry.path) } ?: return zipped
        val attributes = readLeInt(original.externalFileAttributes, 0)
        if (original.versionMadeBy ushr Byte.SIZE_BITS == ZipArchiveEntry.PLATFORM_UNIX) {
            zipped.unixMode = attributes ushr Short.SIZE_BITS
        } else {
            zipped.externalAttributes = attributes.toLong()
        }
        return zipped
    }
}

private class ZipEntryReader(private val zipFile: ZipFile, private val hasPassword: Boolean) : ArchiveEntryReader {
    private val headers: Map<String, FileHeader> by lazy {
        try {
            zipFile.fileHeaders.associateBy { ArchivePaths.normalize(it.fileName) }
        } catch (e: Zip4jException) {
            throw zip4jFailure(e)
        }
    }

    override fun open(entry: RawArchiveEntry): InputStream {
        val header = header(entry.path)
        if (header.isEncrypted && !hasPassword) throw ArchiveException(ArchiveFailure.PASSWORD_REQUIRED)
        return try {
            zipFile.getInputStream(header)
        } catch (e: Zip4jException) {
            throw zip4jFailure(e)
        }
    }

    override fun storedCrc(entry: RawArchiveEntry): Long? = header(entry.path).knownCrc

    override fun close() = zipFile.close()

    fun header(path: String): FileHeader = headers[ArchivePaths.normalize(path)] ?: throw ArchiveException(ArchiveFailure.CORRUPT)
}
