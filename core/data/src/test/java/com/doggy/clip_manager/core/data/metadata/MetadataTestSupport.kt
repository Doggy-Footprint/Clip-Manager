package com.doggy.clip_manager.core.data.metadata

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.backup.JsonMetadataBackup
import com.doggy.clip_manager.core.data.repository.OfflineActorRepository
import com.doggy.clip_manager.core.data.repository.OfflineFileInfoRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
import com.doggy.clip_manager.core.data.repository.OfflineMergeGroupRepository
import com.doggy.clip_manager.core.data.repository.OfflineRecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.OfflineTagRepository
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.model.LabelName
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

internal const val CHUNK_BYTES = 65536L

internal fun patternByte(pos: Long, seed: Int = 1): Byte =
    (((pos + seed * 1_000_003L) * -7046029254386353131L) ushr 56).toByte()

internal fun patternBytes(size: Int, seed: Int = 1): ByteArray = ByteArray(size) { patternByte(it.toLong(), seed) }

internal fun referenceFingerprint(size: Long, byteAt: (Long) -> Byte): String {
    val md = MessageDigest.getInstance("SHA-256")
    md.update(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(size).array())
    val head = minOf(CHUNK_BYTES, size)
    for (i in 0 until head) md.update(byteAt(i))
    if (size > CHUNK_BYTES) {
        val tail = minOf(CHUNK_BYTES, size - CHUNK_BYTES)
        for (i in (size - tail) until size) md.update(byteAt(i))
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

internal fun referenceFingerprint(bytes: ByteArray): String =
    referenceFingerprint(bytes.size.toLong()) { bytes[it.toInt()] }

internal fun newInMemoryDatabase(): ClipDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, ClipDatabase::class.java)
        .allowMainThreadQueries()
        .build()
}

internal fun ClipDatabase.dump(table: String): List<List<String?>> {
    val rows = mutableListOf<List<String?>>()
    openHelper.readableDatabase.query("SELECT * FROM $table").use { c ->
        while (c.moveToNext()) {
            rows += (0 until c.columnCount).map { if (c.isNull(it)) null else c.getString(it) }
        }
    }
    return rows.sortedBy { it.toString() }
}

internal fun ClipDatabase.dumpAll(): Map<String, List<List<String?>>> =
    openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'").use { c ->
        buildList { while (c.moveToNext()) add(c.getString(0)) }
    }.filterNot { it == "android_metadata" || it.startsWith("room_") }.associateWith { dump(it) }

internal fun File.writeAndStamp(bytes: ByteArray, mtimeMs: Long): File {
    writeBytes(bytes)
    check(setLastModified(mtimeMs))
    return this
}

internal fun ClipDatabase.identityRepository(openStream: (File) -> InputStream = { FileInputStream(it) }) =
    OfflineMediaIdentityRepository(fileIdentityDao(), metadataTransactionDao(), isOnMountedVolume = { true }, openStream)

internal fun ClipDatabase.deviceIdentityRepository() =
    OfflineMediaIdentityRepository(ApplicationProvider.getApplicationContext(), fileIdentityDao(), metadataTransactionDao())

internal fun ClipDatabase.metadataRepository() =
    OfflineMediaMetadataRepository(favoriteDao(), bookmarkDao(), metadataTransactionDao())

internal fun ClipDatabase.recentRepository() = OfflineRecentPlaybackRepository(recentPlaybackDao(), fileIdentityDao())

internal fun ClipDatabase.fileInfoRepository(identities: OfflineMediaIdentityRepository = identityRepository()) =
    OfflineFileInfoRepository(fileInfoDao(), favoriteDao(), bookmarkDao(), identities)

internal fun ClipDatabase.tagRepository() = OfflineTagRepository(tagDao())

internal fun ClipDatabase.actorRepository() = OfflineActorRepository(actorDao())

internal fun ClipDatabase.mergeGroupRepository() = OfflineMergeGroupRepository(mergeGroupDao())

internal fun named(text: String): LabelName = checkNotNull(LabelName.parse(text))

internal fun ClipDatabase.metadataBackup() = JsonMetadataBackup(metadataSnapshotDao())
