package com.doggy.clip_manager.core.data.repository

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.os.storage.StorageManager
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowStorageManager
import org.robolectric.shadows.StorageVolumeBuilder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalFileRepositoryVolumesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val storage: ShadowStorageManager get() = shadowOf(context.getSystemService(StorageManager::class.java))

    private fun volume(dir: File, label: String, state: String, primary: Boolean = false) =
        StorageVolumeBuilder(dir.name, dir, label, Process.myUserHandle(), state)
            .setIsPrimary(primary)
            .setIsRemovable(!primary)
            .build()

    private fun announce(action: String, dir: File) {
        context.sendBroadcast(Intent(action, Uri.fromFile(dir)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun volumes_X16_aCardAppearsWhenMountedAndLeavesWhenEjected() {
        val card = tempFolder.newFolder("1A2B-3C4D")
        val repository = LocalFileRepository(context)
        assertEquals(emptyList<StorageVolume>(), repository.removableVolumes.value)

        storage.addStorageVolume(volume(card, "SD 카드", Environment.MEDIA_MOUNTED))
        announce(Intent.ACTION_MEDIA_MOUNTED, card)

        assertEquals(listOf(StorageVolume("SD 카드", card)), repository.removableVolumes.value)

        storage.resetStorageVolumeList()
        storage.addStorageVolume(volume(card, "SD 카드", Environment.MEDIA_EJECTING))
        announce(Intent.ACTION_MEDIA_EJECT, card)

        assertEquals(emptyList<StorageVolume>(), repository.removableVolumes.value)
    }

    @Test
    fun volumes_X16_internalStorageIsTheRootAndNeverARemovableVolume() {
        val internal = Environment.getExternalStorageDirectory()
        storage.addStorageVolume(volume(internal, "내부 저장공간", Environment.MEDIA_MOUNTED, primary = true))

        val repository = LocalFileRepository(context)

        assertEquals(internal, repository.rootDir)
        assertEquals(emptyList<StorageVolume>(), repository.removableVolumes.value)
    }

    private fun appFilesOn(root: File) = File(root, "Android/data/${context.packageName}/files")

    private fun reportingAppDirs(vararg dirs: File?): Context = object : ContextWrapper(context) {
        override fun getExternalFilesDirs(type: String?): Array<File?> = arrayOf(*dirs)
    }

    @Test
    @Config(sdk = [29])
    fun volumes_X16_onAndroid10_aMountedCardIsListedOnceByItsLabelAndRoot() {
        val internal = Environment.getExternalStorageDirectory()
        val card = tempFolder.newFolder("5E6F-7A8B")
        val usb = tempFolder.newFolder("9C0D-1E2F")
        storage.addStorageVolume(volume(card, "SD 카드", Environment.MEDIA_MOUNTED))
        storage.addStorageVolume(volume(usb, "USB 드라이브", Environment.MEDIA_EJECTING))
        storage.addStorageVolume(volume(internal, "내부 저장공간", Environment.MEDIA_MOUNTED, primary = true))
        val platform = reportingAppDirs(appFilesOn(internal), appFilesOn(card), null, appFilesOn(usb), appFilesOn(card))

        assertEquals(listOf(StorageVolume("SD 카드", card)), LocalFileRepository(platform).removableVolumes.value)
    }

    @Test
    @Config(sdk = [29])
    fun volumes_X16_onAndroid10_aCardAppearsWhenMountedAndLeavesWhenEjected() {
        val card = tempFolder.newFolder("1A2B-3C4D")
        val repository = LocalFileRepository(reportingAppDirs(appFilesOn(Environment.getExternalStorageDirectory()), appFilesOn(card)))
        assertEquals(emptyList<StorageVolume>(), repository.removableVolumes.value)

        storage.addStorageVolume(volume(card, "SD 카드", Environment.MEDIA_MOUNTED))
        announce(Intent.ACTION_MEDIA_MOUNTED, card)

        assertEquals(listOf(StorageVolume("SD 카드", card)), repository.removableVolumes.value)

        storage.resetStorageVolumeList()
        storage.addStorageVolume(volume(card, "SD 카드", Environment.MEDIA_EJECTING))
        announce(Intent.ACTION_MEDIA_EJECT, card)

        assertEquals(emptyList<StorageVolume>(), repository.removableVolumes.value)
    }
}
