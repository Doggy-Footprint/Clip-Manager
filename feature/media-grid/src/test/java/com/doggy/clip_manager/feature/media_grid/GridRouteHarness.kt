package com.doggy.clip_manager.feature.media_grid

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Dp
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import org.robolectric.Shadows

internal class GridRouteHarness(private val rule: AndroidComposeTestRule<*, ComponentActivity>, val viewModel: MediaGridViewModel) {
    val navigator = RecordingNavigator()
    val operations: OperationViewModel
    var tab by mutableStateOf(MediaKind.VIDEO)
    var width: Dp by mutableStateOf(Dp.Unspecified)

    init {
        val activity = rule.activity
        Shadows.shadowOf(activity.application)
            .grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val archives = ArchiveRepository()
        operations = OperationViewModel(FileOperationRepository(activity, archives), TrashRepository(activity, archives) { 0L })
        rule.setContent {
            val tabs = rememberSaveableStateHolder()
            key(tab) {
                tabs.SaveableStateProvider(tab) {
                    MediaGridRoute(tab, Modifier.width(width).fillMaxSize(), navigator, viewModel, operations)
                }
            }
        }
    }

    fun awaitText(text: String) = rule.waitRunningMain(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    fun awaitDescription(text: String) =
        rule.waitRunningMain(5_000) { rule.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }

    fun awaitNoText(text: String) = rule.waitRunningMain(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    fun open(kind: MediaKind) {
        rule.runOnUiThread { tab = kind }
        rule.waitForIdle()
    }

    fun goBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }
}
