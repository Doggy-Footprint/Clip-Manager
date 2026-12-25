package com.doggy.clip_manager.feature.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataBackup

internal const val FILLED_METADATA = """{"format":"clip-manager-metadata","version":1,
    "tags":[{"name":"바다","files":["f1","f2"]},{"name":"Sea","files":[]}],"actors":[{"name":"김하나","files":["f1"]}],
    "favorites":[{"fingerprint":"f1"}],"favoriteFolders":["/movies"],"votes":[{"fingerprint":"f1","likes":3}],
    "aliases":[{"fingerprint":"f1","name":"제주 \"바다\"\n1"}],"bookmarks":[{"position":1},{"position":2},{"position":3}],
    "groups":[],"covers":[],"recents":[{"path":"/movies/a.mp4"}],"contents":[{"fingerprint":"f1"}]}"""

internal class TestPart(override val id: String, var content: String = "") : BackupPart {
    val imported = mutableListOf<String>()
    var exportFailure: Exception? = null
    var importFailure: Exception? = null
    var beforeExport: suspend () -> Unit = {}
    var beforeImport: suspend () -> Unit = {}

    override suspend fun export(): String {
        beforeExport()
        exportFailure?.let { throw it }
        return content
    }

    override suspend fun import(content: String) {
        beforeImport()
        importFailure?.let { throw it }
        imported += content
        this.content = content
    }
}

internal class Install(
    vararg val parts: TestPart,
    val metadata: TestMetadataBackup = TestMetadataBackup(),
    private val metadataBackup: MetadataBackup = metadata,
) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    val settings = TestAppSettingsRepository()
    val exporter by lazy { BackupExporter(context, metadataBackup, settings, parts.toSet()) }
    val importer by lazy { BackupImporter(context, metadataBackup, settings, parts.toSet()) }

    fun viewModel() = BackupViewModel({ exporter }, { importer })
}
