package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.data.ContentFingerprint
import com.doggy.clip_manager.core.database.dao.FileIdentityDao
import com.doggy.clip_manager.core.database.dao.MetadataTransactionDao
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

internal class OfflineMediaIdentityRepository(
    private val identities: FileIdentityDao,
    private val transactions: MetadataTransactionDao,
    private val openStream: (File) -> InputStream,
) : MediaIdentityRepository {
    @Inject
    constructor(identities: FileIdentityDao, transactions: MetadataTransactionDao) :
        this(identities, transactions, { it.inputStream() })

    override suspend fun resolve(path: String): String? = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (!file.isFile) return@withContext null
            val size = file.length()
            val mtime = file.lastModified()
            val cached = identities.getByPath(path)
            if (cached != null && cached.size == size && cached.mtimeMs == mtime) {
                return@withContext cached.fingerprint
            }
            val fingerprint = ContentFingerprint.of(size) { openStream(file) }
            transactions.rekey(cached?.fingerprint ?: fingerprint, FileIdentityEntity(fingerprint, path, size, mtime))
            fingerprint
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    override suspend fun onMoved(from: String, to: String) {
        withContext(Dispatchers.IO) {
            val row = identities.getByPath(from) ?: return@withContext
            val target = File(to)
            val moved = if (target.isFile) row.copy(lastKnownPath = to, size = target.length(), mtimeMs = target.lastModified())
            else row.copy(lastKnownPath = to)
            transactions.rekey(row.fingerprint, moved)
        }
    }
}
