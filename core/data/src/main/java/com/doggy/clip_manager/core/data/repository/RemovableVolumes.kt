package com.doggy.clip_manager.core.data.repository

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File

private const val APP_DATA_SEGMENT = "/Android/data/"

private val MOUNTED_STATES = setOf(Environment.MEDIA_MOUNTED, Environment.MEDIA_MOUNTED_READ_ONLY)

internal fun readRemovableVolumes(context: Context): List<StorageVolume> {
    val storage = context.getSystemService(StorageManager::class.java) ?: return emptyList()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return storage.storageVolumes.filterNot { it.isPrimary }.mapNotNull { volume ->
            volume.directory?.let { StorageVolume(volume.getDescription(context), it) }
        }
    }
    return context.getExternalFilesDirs(null).filterNotNull().mapNotNull { appDir ->
        val volume = storage.getStorageVolume(appDir)?.takeIf { !it.isPrimary && it.state in MOUNTED_STATES }
        val root = appDir.path.substringBefore(APP_DATA_SEGMENT, missingDelimiterValue = "").ifEmpty { null }
        if (volume == null || root == null) null else StorageVolume(volume.getDescription(context), File(root))
    }.distinct()
}

internal fun isOnMountedVolume(context: Context, file: File): Boolean {
    val internal = Environment.getExternalStorageDirectory().takeIf { Environment.getExternalStorageState() in MOUNTED_STATES }
    val roots = listOfNotNull(context.dataDir, internal) + readRemovableVolumes(context).map { it.root }
    return roots.any { file.startsWith(it) }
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
