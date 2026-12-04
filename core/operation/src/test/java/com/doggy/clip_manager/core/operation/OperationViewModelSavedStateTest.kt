package com.doggy.clip_manager.core.operation

import android.content.Context
import android.os.Bundle
import android.os.Parcel
import androidx.core.os.bundleOf
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OperationViewModelSavedStateTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()

    private fun viewModel(state: SavedStateHandle) =
        OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L }, state)

    private fun afterProcessDeath(state: SavedStateHandle): SavedStateHandle {
        val saved = Bundle().apply { state.keys().forEach { key -> putAll(bundleOf(key to state.get<Any?>(key))) } }
        val parcel = Parcel.obtain()
        try {
            saved.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            val restored = checkNotNull(parcel.readBundle(javaClass.classLoader))
            return SavedStateHandle(restored.keySet().associateWith { restored.get(it) })
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun stagedMove_comesBackAfterProcessDeathWithoutTheArchivePassword() {
        val state = SavedStateHandle()
        val local = FileOperationSource.Local(File("/storage/emulated/0/DCIM/clip.mp4"))
        val content = FileOperationSource.Content("content://media/external/video/media/7", "phone.mp4")
        val archived = FileOperationSource.Archived(File("/storage/emulated/0/a.zip"), "inner/photo.jpg", "secret".toCharArray())

        viewModel(state).stage(move = true, sources = listOf(local, content, archived))
        val restored = viewModel(afterProcessDeath(state))

        assertEquals(listOf(local, content, FileOperationSource.Archived(archived.archive, archived.path)), restored.staged.value)
        assertTrue(restored.stagedMove.value)
    }

    @Test
    fun cancelledStaging_staysGoneAfterProcessDeath() {
        val state = SavedStateHandle()
        val first = viewModel(state)
        first.stage(move = false, sources = listOf(FileOperationSource.Local(File("/storage/emulated/0/a.txt"))))

        first.cancelStage()
        val restored = viewModel(afterProcessDeath(state))

        assertEquals(emptyList<FileOperationSource>(), restored.staged.value)
        assertFalse(restored.stagedMove.value)
    }
}
