package com.doggy.clip_manager.core.data.repository

import android.content.Context
import com.doggy.clip_manager.core.data.ContentFingerprint
import com.doggy.clip_manager.core.database.dao.FileIdentityDao
import com.doggy.clip_manager.core.database.dao.MetadataTransactionDao
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import com.doggy.clip_manager.core.model.FileStamp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

private const val PATHS_PER_QUERY = 900
private const val IDENTITIES_PER_TRANSACTION = 64

internal class OfflineMediaIdentityRepository(
    private val identities: FileIdentityDao,
    private val transactions: MetadataTransactionDao,
    private val isOnMountedVolume: (File) -> Boolean,
    private val openStream: (File) -> InputStream,
) : MediaIdentityRepository {
    @Inject
    constructor(@ApplicationContext context: Context, identities: FileIdentityDao, transactions: MetadataTransactionDao) :
        this(identities, transactions, { isOnMountedVolume(context, it) }, { it.inputStream() })

    override suspend fun resolve(path: String): String? = withContext(Dispatchers.IO) {
        val stored = identities.getByPath(path)
        val current = identify(path, stored) { true } ?: return@withContext null
        if (current != stored) record(listOf(current))
        current.fingerprint
    }

    override suspend fun onMoved(from: String, to: String) = withContext(Dispatchers.IO) {
        val known = identities.getByPath(to)
        val isOfAReplacedFile = known != null && identify(to, known) { false } != known
        if (isOfAReplacedFile) transactions.forgetPaths(listOf(to))
        transactions.movePaths(from, to)
    }

    override suspend fun onGone(paths: Collection<String>) = transactions.forgetPaths(paths)

    suspend fun reconcile(files: Collection<FileStamp>) = withContext(Dispatchers.IO) {
        val knownSizes = identities.knownSizes().toSet()
        val candidates = files.filter { it.size in knownSizes }
        val stored = candidates.map { it.path }.chunked(PATHS_PER_QUERY).flatMap { identities.getByPaths(it) }.associateBy { it.path }
        val newPathsFirst = candidates.filterNot { stored[it.path]?.describes(it) == true }.sortedBy { it.path in stored }
        for (batch in newPathsFirst.chunked(IDENTITIES_PER_TRANSACTION)) {
            val found = batch.mapNotNull { file ->
                ensureActive()
                identify(file.path, stored[file.path]) { it in knownSizes }.takeIf { it != stored[file.path] }
            }
            if (found.isNotEmpty()) record(found)
        }
    }

    private suspend fun record(found: List<FileIdentityEntity>) = transactions.record(found) { isPresentOrOutOfReach(File(it)) }

    private fun isPresentOrOutOfReach(file: File): Boolean = file.isFile || !isOnMountedVolume(file)

    private fun identify(path: String, stored: FileIdentityEntity?, isWorthReading: (Long) -> Boolean): FileIdentityEntity? = try {
        val file = File(path)
        val size = file.length()
        val mtime = file.lastModified()
        when {
            !file.isFile -> null
            stored?.size == size && stored.mtimeMs == mtime -> stored
            !isWorthReading(size) -> null
            else -> FileIdentityEntity(path, ContentFingerprint.of(size) { openStream(file) }, size, mtime)
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun FileIdentityEntity.describes(file: FileStamp): Boolean = size == file.size && mtimeMs / 1_000 == file.mtimeMs / 1_000
}
