package com.doggy.clip_manager.feature.backup

import android.content.Context
import android.net.Uri
import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.data.operation.userMessageOf
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.BackupPart
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class BackupExporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val metadata: MetadataBackup,
    private val settings: AppSettingsRepository,
    parts: Set<@JvmSuppressWildcards BackupPart>,
) {
    private val parts = parts.byId()
    private val oneAtATime = Mutex()

    suspend fun export(document: Uri): ExportResult = withContext(NonCancellable + Dispatchers.IO) {
        oneAtATime.withLock {
            val earlierContent = File(context.cacheDir, "feature_backup_earlier.json")
            val staged = File(context.cacheDir, "feature_backup_staged.json")
            try {
                exportThrough(staged, TargetDocument(context.contentResolver, document, earlierContent))
            } finally {
                staged.delete()
                earlierContent.delete()
            }
        }
    }

    private suspend fun exportThrough(staged: File, target: TargetDocument): ExportResult {
        try {
            target.keepEarlierContent()
        } catch (e: Exception) {
            val reason = userMessageOf(e, fallback = context.getString(R.string.feature_backup_unreadable))
            return ExportResult.NotSaved(reason, leavesBrokenFile = false)
        }
        val failures = try {
            writeBackupTo(staged)
        } catch (e: Exception) {
            target.removeIfItWasEmpty()
            return ExportResult.NotSaved(userMessageOf(e), leavesBrokenFile = false)
        }
        return try {
            target.overwrite(staged)
            ExportResult.Saved(failures)
        } catch (e: Exception) {
            ExportResult.NotSaved(userMessageOf(e), leavesBrokenFile = !target.restore())
        }
    }

    private suspend fun writeBackupTo(file: File): List<PartFailure> {
        val failures = mutableListOf<PartFailure>()
        val contents = buildMap {
            for ((id, part) in parts) {
                try {
                    put(id, part.export())
                } catch (e: Exception) {
                    failures += PartFailure(id, userMessageOf(e))
                }
            }
        }
        val backup = Backup(
            createdAtMillis = System.currentTimeMillis(),
            metadata = metadata.export(),
            settings = SavedSettings(settings.themeMode.first(), settings.viewerBackground.first(), settings.voiceFolders.first()),
            parts = contents,
            missingParts = failures.mapNotNull { it.partId },
        )
        file.outputStream().use { BackupJson.write(backup, it) }
        return failures
    }
}
