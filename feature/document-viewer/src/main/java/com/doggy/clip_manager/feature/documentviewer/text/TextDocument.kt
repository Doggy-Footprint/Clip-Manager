package com.doggy.clip_manager.feature.documentviewer.text

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val LINES_PER_BLOCK = 64
internal const val MAX_LINE_BYTES = 4096
private const val INDEX_CHUNK_BYTES = 1 shl 20
private const val HEAD_BYTES = 1 shl 20
private const val MAX_CACHED_BLOCKS = 48

internal fun detectEncoding(file: File): TextEncoding {
    val head = ByteArray(HEAD_BYTES)
    val read = file.inputStream().use { input ->
        var total = 0
        while (total < head.size) {
            val n = input.read(head, total, head.size - total)
            if (n < 0) break
            total += n
        }
        total
    }
    return TextEncoding.detect(head, read, endOfFile = read < head.size)
}

@Stable
internal class TextDocument(private val file: File, private val encoding: TextEncoding, private val scope: CoroutineScope) {
    var index by mutableStateOf(LineIndex.EMPTY)
        private set
    var unreadable by mutableStateOf(false)
        private set
    private val blocks = mutableStateMapOf<Int, List<String>>()
    private val recency = LinkedHashSet<Int>()
    private val loading = HashSet<Int>()
    private val shownLines = HashMap<Int, Int>()

    fun line(line: Int): String? = blocks[index.blockOf(line)]?.getOrNull(line % index.linesPerBlock)

    suspend fun indexAll() {
        try {
            lineIndexes().flowOn(Dispatchers.IO).collect { index = it }
        } catch (e: IOException) {
            unreadable = true
        }
    }

    private fun lineIndexes(): Flow<LineIndex> = flow {
        val length = file.length()
        val indexer = LineIndexer(length, encoding, MAX_LINE_BYTES, LINES_PER_BLOCK)
        RandomAccessFile(file, "r").use { input ->
            input.seek(encoding.bomLength.toLong())
            val chunk = ByteArray(INDEX_CHUNK_BYTES)
            while (input.filePointer < length) {
                val read = input.read(chunk, 0, minOf(chunk.size.toLong(), length - input.filePointer).toInt())
                if (read < 0) break
                indexer.feed(chunk, read)
                emit(indexer.snapshot(complete = input.filePointer >= length))
            }
        }
        emit(indexer.snapshot(complete = true))
    }

    fun retain(block: Int) {
        shownLines[block] = (shownLines[block] ?: 0) + 1
        request(block)
    }

    fun release(block: Int) {
        val left = (shownLines[block] ?: 0) - 1
        if (left > 0) shownLines[block] = left else shownLines -= block
        trim()
    }

    private fun request(block: Int) {
        if (blocks[block] != null || !loading.add(block)) return
        val range = index.blockBytes(block)
        scope.launch {
            try {
                val lines = withContext(Dispatchers.IO) { RandomAccessFile(file, "r").use { readLines(it, range, encoding) } }
                blocks[block] = lines
                recency += block
                trim()
            } catch (e: IOException) {
                unreadable = true
            } finally {
                loading -= block
            }
        }
    }

    suspend fun search(query: String): TextMatches = try {
        withContext(Dispatchers.IO) {
            val snapshot = index
            val found = ArrayList<TextMatch>()
            val blockCount = (snapshot.lineCount + snapshot.linesPerBlock - 1) / snapshot.linesPerBlock
            RandomAccessFile(file, "r").use { input ->
                for (block in 0 until blockCount) {
                    if (found.size >= MAX_MATCHES) break
                    ensureActive()
                    readLines(input, snapshot.blockBytes(block), encoding).forEachIndexed { i, text ->
                        findInLine(text, block * snapshot.linesPerBlock + i, query, found, MAX_MATCHES)
                    }
                }
            }
            TextMatches(found, truncated = found.size >= MAX_MATCHES)
        }
    } catch (e: IOException) {
        unreadable = true
        TextMatches.NONE
    }

    private fun trim() {
        val oldestFirst = recency.iterator()
        while (recency.size > MAX_CACHED_BLOCKS && oldestFirst.hasNext()) {
            val block = oldestFirst.next()
            if (block !in shownLines) {
                oldestFirst.remove()
                blocks -= block
            }
        }
    }
}

internal fun readLines(input: RandomAccessFile, range: LongRange, encoding: TextEncoding): List<String> {
    val bytes = ByteArray((range.last - range.first + 1).toInt())
    input.seek(range.first)
    input.readFully(bytes)
    return splitLines(bytes, bytes.size, encoding, MAX_LINE_BYTES)
}
