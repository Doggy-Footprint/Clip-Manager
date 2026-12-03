package com.doggy.clip_manager.core.data.repository

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.storage.StorageManager
import com.doggy.clip_manager.core.model.StorageVolume

internal fun readRemovableVolumes(context: Context): List<StorageVolume> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    val storage = context.getSystemService(StorageManager::class.java) ?: return emptyList()
    return storage.storageVolumes.filterNot { it.isPrimary }.mapNotNull { volume ->
        volume.directory?.let { StorageVolume(volume.getDescription(context), it) }
    }
}

internal fun volumeChanges(): IntentFilter = IntentFilter().apply {
    listOf(
        Intent.ACTION_MEDIA_MOUNTED,
        Intent.ACTION_MEDIA_UNMOUNTED,
        Intent.ACTION_MEDIA_EJECT,
        Intent.ACTION_MEDIA_REMOVED,
        Intent.ACTION_MEDIA_BAD_REMOVAL,
    ).forEach(::addAction)
    addDataScheme("file")
}
