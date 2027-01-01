package com.doggy.clip_manager.feature.audioplayer

import android.app.AppOpsManager
import android.os.Process
import android.view.View
import android.view.WindowManager
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import com.doggy.clip_manager.core.testing.repository.TestRecentPlaybackRepository
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class AudioTestBed(identities: MediaIdentityRepository? = null, val archives: ArchiveRepository = ArchiveRepository()) {
    private val store = TestMetadataStore()
    private val sources = SourceReader(appContext, archives)
    val identities = TestMediaIdentityRepository(store = store)
    val recents = TestRecentPlaybackRepository()
    val fileInfo = TestFileInfoRepository(store)
    val metadata = TestMediaMetadataRepository(store)
    val covers = TrackCovers(appContext, sources, archives, fileInfo)
    val voices = VoiceArchives(archives, sources, covers)
    val settings = AudioPlayerSettings(MemoryDataStore())
    val floating = FloatingSwitch(appContext, settings)
    val library = TrackLibrary(identities ?: this.identities, archives, sources, recents, fileInfo, metadata, covers)

    fun playback(player: Player) = playback { player }

    fun playback(newPlayer: () -> Player) = engine { newPlayer().let { (it as? ExoPlayer)?.asEngine() ?: AudioEngine(it) {} } }

    fun engine(newEngine: () -> AudioEngine) = AudioPlayback(appContext, library, voices, newEngine)

    fun identified(request: OpenRequest.File, fingerprint: String = "fp-${request.source.name}"): String {
        identities.setFingerprint((request.source as FileOperationSource.Local).file.path, fingerprint)
        return fingerprint
    }
}

internal fun zipOf(name: String, vararg entries: Pair<String, ByteArray>): File = File(appContext.cacheDir, name).also { file ->
    ZipOutputStream(file.outputStream()).use { zip ->
        entries.forEach { (path, bytes) ->
            zip.putNextEntry(ZipEntry(path))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
}

internal fun allowOverlay(allowed: Boolean) {
    ShadowSettings.setCanDrawOverlays(allowed)
    shadowOf(appContext.getSystemService(AppOpsManager::class.java)).setMode(
        AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
        Process.myUid(),
        appContext.packageName,
        if (allowed) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED,
    )
}

internal fun floatingWindows(): List<View> =
    (shadowOf(appContext.getSystemService(WindowManager::class.java)) as ShadowWindowManagerImpl).views.filter {
        it.isAttachedToWindow && (it.layoutParams as WindowManager.LayoutParams).type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    }
