package com.doggy.clip_manager.core.data.repository

import android.content.Context
import android.database.Cursor
import android.os.CancellationSignal
import android.provider.MediaStore
import com.doggy.clip_manager.core.data.operation.TRASH_DIR_NAME
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileOrder
import com.doggy.clip_manager.core.model.StoredFileQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.resume

private const val ALL_VOLUMES = "external"
private const val PATH = MediaStore.MediaColumns.DATA
private const val SIZE = MediaStore.MediaColumns.SIZE
private const val MODIFIED_SECONDS = MediaStore.MediaColumns.DATE_MODIFIED
private const val PATH_LIKE = "$PATH LIKE ? ESCAPE '\\'"
private const val PATH_NOT_LIKE = "$PATH NOT LIKE ? ESCAPE '\\'"

private val likeWildcards = Regex("""[\\%_]""")

internal class MediaStoreStoredFileRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : StoredFileRepository {
    override suspend fun find(query: StoredFileQuery): Result<List<StoredFile>> = withContext(Dispatchers.IO) {
        try {
            Result.success(
                suspendCancellableCoroutine { search ->
                    val signal = CancellationSignal()
                    search.invokeOnCancellation { signal.cancel() }
                    search.resume(read(query, signal))
                },
            )
        } catch (e: RuntimeException) {
            ensureActive()
            Result.failure(e)
        }
    }

    private fun read(query: StoredFileQuery, signal: CancellationSignal): List<StoredFile> {
        val (selection, args) = selectionOf(query)
        val cursor = context.contentResolver.query(
            MediaStore.Files.getContentUri(ALL_VOLUMES),
            arrayOf(PATH, SIZE, MODIFIED_SECONDS),
            selection,
            args.toTypedArray(),
            sortOrderOf(query.order),
            signal,
        )
        return checkNotNull(cursor) { "MediaStore did not answer" }.use { rows ->
            val files = generateSequence { if (rows.moveToNext()) storedFileOf(rows) else null }
                .onEach { signal.throwIfCanceled() }
                .filter { it.file.isFile }
            (query.limit?.let(files::take) ?: files).toList()
        }
    }

    private fun selectionOf(query: StoredFileQuery): Pair<String, List<String>> {
        val extensions = query.extensions.map { "%.${literal(it)}" }
        val folder = query.under?.let { "${literal(it.path.trimEnd('/'))}/%" }
        val selection = listOfNotNull(
            PATH_NOT_LIKE,
            folder?.let { PATH_LIKE },
            extensions.takeIf { it.isNotEmpty() }?.joinToString(" OR ", "(", ")") { PATH_LIKE },
            "$SIZE >= ${query.minBytes}".takeIf { query.minBytes > 0 },
        ).joinToString(" AND ")
        return selection to listOfNotNull("%/${literal(TRASH_DIR_NAME)}/%", folder) + extensions
    }

    private fun literal(text: String): String = text.replace(likeWildcards) { "\\${it.value}" }

    private fun sortOrderOf(order: StoredFileOrder): String {
        val column = when (order) {
            StoredFileOrder.NEWEST -> MODIFIED_SECONDS
            StoredFileOrder.LARGEST -> SIZE
        }
        return "$column DESC, ${MediaStore.MediaColumns._ID} DESC"
    }

    private fun storedFileOf(row: Cursor) = StoredFile(
        file = File(row.getString(0)),
        sizeBytes = row.getLong(1),
        modifiedMillis = TimeUnit.SECONDS.toMillis(row.getLong(2)),
    )
}
