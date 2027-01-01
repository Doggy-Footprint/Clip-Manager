package com.doggy.clip_manager.ui

import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.extension.ExtensionBindingsModule
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.extension.VideoEditor
import com.doggy.clip_manager.core.model.MediaKind
import dagger.Component
import dagger.Module
import dagger.Provides
import dagger.hilt.migration.DisableInstallInCheck
import java.util.Optional
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class ExtensionBindingsTest {

    @Test
    fun buildWithNoImplementation_hasNoEditorActionOrBackupPart() {
        val bare = DaggerBareBuild.create()

        assertFalse(bare.fileInfoEditor().isPresent)
        assertEquals(emptySet<SelectionAction>(), bare.selectionActions())
        assertEquals(emptySet<BackupPart>(), bare.backupParts())
    }

    @Test
    fun boundFileInfoEditor_reachesItsConsumers() {
        assertSame(SomeFileInfoEditor, DaggerBuildWithAnEditor.create().fileInfoEditor().get())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VideoEditorRangeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun editorWithoutRangeSupport_stillStartsWhenItGetsARange() {
        val started = mutableListOf<Pair<String, Long>>()
        val editor = object : VideoEditor {
            @Composable
            override fun rememberStartEditing(): (String, Long) -> Unit = { path, durationUs -> started += path to durationUs }
        }
        lateinit var start: (String, Long, ClipRange?) -> Unit
        compose.setContent { start = editor.rememberStartEditingRange() }

        compose.runOnIdle {
            start("/a.mp4", 9_000_000L, ClipRange(startUs = 1_000_000L, endUs = 4_000_000L))
            start("/b.mp4", 5_000_000L, null)
        }

        assertEquals(listOf("/a.mp4" to 9_000_000L, "/b.mp4" to 5_000_000L), started.toList())
    }

    @Test
    fun rangeThatDoesNotMoveForward_cannotBeBuilt() {
        listOf(5L to 5L, 5L to 4L, -1L to 4L).forEach { (start, end) ->
            assertThrows(IllegalArgumentException::class.java) { ClipRange(start, end) }
        }
    }
}

@Component(modules = [ExtensionBindingsModule::class])
interface BareBuild {
    fun fileInfoEditor(): Optional<FileInfoEditor>

    fun selectionActions(): Set<SelectionAction>

    fun backupParts(): Set<BackupPart>
}

@Component(modules = [ExtensionBindingsModule::class, SomeFileInfoEditorModule::class])
interface BuildWithAnEditor {
    fun fileInfoEditor(): Optional<FileInfoEditor>
}

@Module
@DisableInstallInCheck
object SomeFileInfoEditorModule {
    @Provides
    fun editor(): FileInfoEditor = SomeFileInfoEditor
}

object SomeFileInfoEditor : FileInfoEditor {
    @Composable
    override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) = Unit
}
