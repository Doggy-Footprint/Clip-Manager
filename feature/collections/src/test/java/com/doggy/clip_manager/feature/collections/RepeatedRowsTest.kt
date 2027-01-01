package com.doggy.clip_manager.feature.collections

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp")
class RepeatedRowsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var fixture: CollectionsFixture
    private lateinit var operations: OperationViewModel

    @Before
    fun setUp() {
        val archives = ArchiveRepository()
        fixture = CollectionsFixture(folder.root)
        operations = OperationViewModel(FileOperationRepository(compose.activity, archives), TrashRepository(compose.activity, archives) { 0L })
    }

    private fun show(rows: List<StoredFile>) {
        shadowOf(compose.activity.application)
            .grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val stored = object : StoredFileRepository {
            override suspend fun find(query: StoredFileQuery) = Result.success(rows)
        }
        val viewModel = fixture.viewModel(SavedStateHandle(), stored)
        compose.setContent {
            CompositionLocalProvider(LocalThumbnailLoader provides ThumbnailLoader { _, _ -> null }) {
                CollectionsRoute(navigator = RecordingNavigator(), viewModel = viewModel, operations = operations)
            }
        }
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    @Test
    fun twoRowsForTheSameFile_showItOnce() {
        val file = fixture.file("Download/a.pdf")
        val twice = File("${folder.root.path}//Download//a.pdf")
        val now = System.currentTimeMillis()
        show(listOf(StoredFile(file, 1, now), StoredFile(twice, 1, now)))
        compose.waitRunningMain(5_000) { count("a.pdf") == 1 }
    }
}
