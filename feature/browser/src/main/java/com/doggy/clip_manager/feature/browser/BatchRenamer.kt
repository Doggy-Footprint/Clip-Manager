package com.doggy.clip_manager.feature.browser

import android.database.SQLException
import android.util.Log
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.nextFreeName
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.model.holding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.TreeSet
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal fun interface StorageAccess {
    fun granted(): Boolean
}

internal data class RenameProgress(val done: Int, val total: Int)

internal sealed interface RenameResult {
    data class Renamed(val count: Int) : RenameResult

    data class Undone(val failed: String?, val complete: Boolean) : RenameResult
}

private sealed interface Stop {
    data object Cancelled : Stop

    data class Failed(val name: String) : Stop
}

@Singleton
internal class BatchRenamer @Inject constructor(
    private val repository: FileOperationRepository,
    private val files: FileRepository,
    private val journals: RenameJournals,
    private val access: StorageAccess,
) {
    private val turn = Mutex()

    suspend fun rename(names: List<NewName>, onProgress: (RenameProgress) -> Unit = {}): RenameResult = turn.withLock {
        val caller = currentCoroutineContext().job
        toTheEnd {
            val changes = names.filter { it.changes }
            val journal = journals.begin(renameSteps(changes))
                ?: return@toTheEnd RenameResult.Undone(changes.first().file.name, complete = true)
            when (val stop = run(journal, caller, onProgress)) {
                null -> RenameResult.Renamed(changes.size).also { journal.discard() }
                Stop.Cancelled -> RenameResult.Undone(failed = null, complete = restore(journal))
                is Stop.Failed -> RenameResult.Undone(stop.name, complete = restore(journal))
            }
        }
    }

    suspend fun recover(): Boolean = turn.withLock {
        toTheEnd { journals.unfinished().map { recover(it) }.any { it } }
    }

    private suspend fun recover(journal: RenameJournal): Boolean {
        val finished = journal.isFinished()
        repeatLastStep(journal)
        if (!finished || !journal.isFinished()) return restore(journal)
        journal.discard()
        return false
    }

    private suspend fun repeatLastStep(journal: RenameJournal) {
        val step = journal.steps.getOrNull(journal.started - 1)?.takeUnless { isOutOfReach(it) } ?: return
        if (step.isApplied()) move(step.to, step.from)
        if (File(step.from).exists()) move(step.from, step.to)
    }

    private suspend fun <T> toTheEnd(block: suspend () -> T): T = withContext(NonCancellable) { withContext(Dispatchers.IO) { block() } }

    private suspend fun run(journal: RenameJournal, caller: Job, onProgress: (RenameProgress) -> Unit): Stop? {
        val total = journal.steps.count { !it.hides }
        var renamed = 0
        journal.steps.forEachIndexed { index, step ->
            onProgress(RenameProgress(renamed, total))
            if (!caller.isActive) return Stop.Cancelled
            if (!journal.mark(index + 1) || move(step.from, step.to) !is NameChange.Done) {
                return Stop.Failed(journal.originalName(step))
            }
            if (!step.hides) renamed++
        }
        return null
    }

    private suspend fun restore(journal: RenameJournal): Boolean {
        var applied = journal.started
        while (applied > 0 && undo(journal.steps[applied - 1])) journal.mark(--applied)
        val shown = journal.steps.filter { it.hides }.map { show(it) }.all { it }
        return (applied == 0 && shown).also { if (it) journal.discard() }
    }

    private suspend fun undo(step: RenameStep): Boolean {
        if (isOutOfReach(step)) return false
        if (step.isApplied()) move(step.to, step.from)
        return !step.isApplied()
    }

    private suspend fun show(step: RenameStep): Boolean {
        if (isOutOfReach(step)) return false
        val hidden = File(step.to)
        if (hidden.exists()) move(step.to, freePathFor(File(step.from), hidden.isDirectory))
        return !hidden.exists()
    }

    private fun freePathFor(file: File, folder: Boolean): String {
        val taken = file.parentFile?.list().orEmpty().toCollection(TreeSet(String.CASE_INSENSITIVE_ORDER))
        return File(file.parentFile, nextFreeName(file.name, taken, folder)).path
    }

    private fun isOutOfReach(step: RenameStep): Boolean {
        val from = File(step.from)
        return !access.granted() || !(isMounted(from) || from.exists() || File(step.to).exists())
    }

    private fun isMounted(file: File): Boolean = file.startsWith(files.rootDir) || files.removableVolumes.value.holding(file) != null

    private suspend fun move(from: String, to: String): NameChange = try {
        repository.renameExactly(File(from), File(to).name)
    } catch (e: IOException) {
        failed(e)
    } catch (e: SecurityException) {
        failed(e)
    } catch (e: SQLException) {
        failed(e)
    }

    private fun failed(cause: Exception): NameChange {
        Log.w("BatchRenamer", "a rename failed", cause)
        return NameChange.Failed
    }
}

private fun RenameStep.isApplied(): Boolean = File(to).exists() && !File(from).exists()

private fun RenameJournal.isFinished(): Boolean = started == steps.size && steps.last().isApplied()

private fun RenameJournal.originalName(step: RenameStep): String =
    File(steps.firstOrNull { it.hides && it.to == step.from }?.from ?: step.from).name

private fun renameSteps(changes: List<NewName>): List<RenameStep> =
    changes.groupBy { it.file.parentFile }.entries
        .sortedByDescending { (folder, _) -> folder?.path.orEmpty().count { it == File.separatorChar } }
        .flatMap { (_, inFolder) -> stepsInFolder(inFolder) }

private fun stepsInFolder(changes: List<NewName>): List<RenameStep> {
    val wanted = changes.mapTo(HashSet()) { samePlaceKey(File(it.file.parentFile, it.name)) }
    val hiding = changes.filter { samePlaceKey(it.file) in wanted }.map {
        RenameStep(it.file.path, File(it.file.parentFile, ".${UUID.randomUUID()}.renaming").path, hides = true)
    }
    val hidden = hiding.associate { it.from to it.to }
    return hiding + changes.map { RenameStep(hidden[it.file.path] ?: it.file.path, File(it.file.parentFile, it.name).path) }
}
