package com.doggy.clip_manager.feature.backup

import android.content.Context
import android.net.Uri
import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.data.backup.MetadataImport
import com.doggy.clip_manager.core.data.operation.userMessageOf
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.BackupPart
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class BackupImporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val metadata: MetadataBackup,
    private val settings: AppSettingsRepository,
    parts: Set<@JvmSuppressWildcards BackupPart>,
) {
    private val parts = parts.byId()

    suspend fun check(document: Uri): CheckResult = withContext(Dispatchers.IO) {
        try {
            when (val read = context.contentResolver.openDocument(document).use(BackupJson::read)) {
                is ReadBackup.Refused -> refused(read.why)
                is ReadBackup.Readable -> {
                    val unknownParts = unknownPartsOf(read.backup)
                    CheckResult.Ready(read.backup, read.counts, read.backup.parts.size - unknownParts.size, unknownParts)
                }
            }
        } catch (e: Exception) {
            ImportRefused(userMessageOf(e, fallback = context.getString(R.string.feature_backup_unreadable)))
        }
    }

    suspend fun merge(backup: Backup): MergeResult = withContext(NonCancellable + Dispatchers.IO) {
        val failures = mutableListOf<PartFailure>()
        try {
            when (metadata.import(backup.metadata)) {
                MetadataImport.Merged -> Unit
                MetadataImport.Unreadable -> return@withContext refused(Refusal.DAMAGED)
                is MetadataImport.UnsupportedVersion -> return@withContext refused(Refusal.NEWER)
            }
        } catch (e: Exception) {
            failures += PartFailure(partId = null, userMessageOf(e))
        }
        mergeSettings(backup.settings)
        for ((id, content) in backup.parts) {
            try {
                parts[id]?.import(content)
            } catch (e: Exception) {
                failures += PartFailure(id, userMessageOf(e))
            }
        }
        MergeResult.Merged(failures, unknownPartsOf(backup))
    }

    private suspend fun mergeSettings(saved: SavedSettings) {
        saved.themeMode?.let { settings.setThemeMode(it) }
        saved.viewerBackground?.let { settings.setViewerBackground(it) }
        saved.voiceFolders.forEach { settings.addVoiceFolder(it) }
    }

    private fun unknownPartsOf(backup: Backup) = (backup.parts.keys - parts.keys).toList()

    private fun refused(why: Refusal) = ImportRefused(context.getString(why.reason))
}
