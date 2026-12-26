package com.doggy.clip_manager.core.data.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class MediaStoreMediaSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaSource {
    override suspend fun query(query: MediaQuery): List<MediaEntry> = withContext(Dispatchers.IO) {
        query.kinds.flatMap { kind -> queryKind(kind) }
    }

    private fun queryKind(kind: MediaKind): List<MediaEntry> {
        val collection = collectionOf(kind)
        val extendedColumns = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATA)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.SIZE)
            if (kind == MediaKind.AUDIO) add(MediaStore.Audio.AudioColumns.ARTIST)
            if (extendedColumns) {
                add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                if (kind != MediaKind.IMAGE) add(MediaStore.MediaColumns.DURATION)
            }
        }.toTypedArray()
        return context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val dataIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            val bucketIndex = if (extendedColumns) cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME) else -1
            val modifiedIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val artistIndex = if (kind == MediaKind.AUDIO) cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST) else -1
            val durationIndex = if (extendedColumns) cursor.getColumnIndex(MediaStore.MediaColumns.DURATION) else -1
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        MediaEntry(
                            uri = ContentUris.withAppendedId(collection, cursor.getLong(idIndex)).toString(),
                            filePath = dataIndex.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getString),
                            displayName = cursor.getString(nameIndex).orEmpty(),
                            kind = kind,
                            bucketName = bucketIndex.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getString),
                            dateModifiedSeconds = cursor.getLong(modifiedIndex),
                            durationMs = durationIndex.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getLong),
                            sizeBytes = cursor.getLong(sizeIndex),
                            artist = artistIndex.takeIf { it >= 0 }?.let(cursor::getString)?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING },
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    private fun collectionOf(kind: MediaKind): Uri = when (kind) {
        MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        MediaKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        MediaKind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
}
