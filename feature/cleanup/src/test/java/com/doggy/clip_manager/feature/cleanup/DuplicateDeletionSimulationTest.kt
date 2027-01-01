package com.doggy.clip_manager.feature.cleanup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TIMEOUT_MS = 5_000L
private const val STEPS = 60
private const val CONTENTS = 4

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DuplicateDeletionSimulationTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun contentsOnDisk(root: File): Set<Int> =
        root.walk().filter { it.isFile }.map { it.readBytes().first().toInt() }.toSet()

    private fun playRandomSteps(seed: Int) {
        val random = Random(seed)
        val root = folder.newFolder("run $seed")
        val fixture = DuplicatesFixture(root)
        repeat(CONTENTS) { content ->
            repeat(random.nextInt(1, 5)) { copy ->
                val place = if (random.nextBoolean()) "Download" else "Movies"
                fixture.file("$place/$content-$copy.mp4", seed = content + 1, day = random.nextLong(1, 9), sizeBytes = 40)
            }
        }
        val archives = ArchiveRepository()
        val operations = OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { 0L })
        val duplicates = fixture.duplicates()
        val log = StringBuilder("seed $seed:")

        fun settle() = awaitRunningMain(TIMEOUT_MS) { !operations.busy.value && duplicates.state.value.phase !is ScanPhase.Running }

        duplicates.scan(ScanScope.EVERY_SIZE)
        settle()
        repeat(STEPS) {
            val copies = duplicates.state.value.found.flatMap { it.group.copies }
            val step = random.nextInt(9)
            log.append(' ').append(step)
            when (step) {
                0, 1, 2 -> copies.randomOrNull(random)?.let(duplicates::toggle)
                3 -> duplicates.markAllButSuggested()
                4 -> duplicates.refresh()
                5 -> duplicates.scan(ScanScope.entries.random(random))
                6 -> duplicates.stopScan()
                7 -> operations.shellUndoableTrash.value.takeIf { it.isNotEmpty() && !operations.busy.value }?.let { operations.undoTrash(it, inShell = true) }
                else -> duplicates.deleteMarked(operations) { "" }
            }
            if (random.nextInt(3) == 0) settle()
            assertTrue("$log left ${contentsOnDisk(root)}", contentsOnDisk(root).size == CONTENTS)
        }
        settle()
        assertTrue("$log left ${contentsOnDisk(root)}", contentsOnDisk(root).size == CONTENTS)
    }

    @Test
    fun noSequenceOfActions_removesTheLastCopyOfAnyContent() = repeat(40) { playRandomSteps(seed = it) }
}
