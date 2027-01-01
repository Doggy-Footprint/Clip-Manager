package com.doggy.clip_manager.core.operation

import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.ConsentRequiredException
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.data.operation.TrashOutcome
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import javax.inject.Inject

@HiltViewModel
class OperationViewModel @Inject constructor(
    private val fileOperationRepository: FileOperationRepository,
    private val trashRepository: TrashRepository,
    savedState: SavedStateHandle = SavedStateHandle(),
    watch: TransferWatch = TransferWatch {},
) : ViewModel() {

    private val selection = SelectionState()
    val selectionMode: StateFlow<Boolean> = selection.mode
    val selected: StateFlow<List<FileOperationSource>> = selection.sources

    private val staging = Staging(savedState)
    val staged: StateFlow<List<FileOperationSource>> = staging.sources
    val stagedMove: StateFlow<Boolean> = staging.move

    private val conflicts = Conflicts()
    val conflict: StateFlow<FileOperationSource?> = conflicts.onScreen
    internal val shellConflict: StateFlow<FileOperationSource?> = conflicts.inShell

    internal val messages = Messages()
    val message: StateFlow<String?> = messages.onScreen
    val shellMessage: StateFlow<String?> = messages.inShell

    private val work = Work(viewModelScope, watch, ::cancelTransfer)
    val busy: StateFlow<Boolean> = work.busy
    val transfer: StateFlow<TransferProgress?> = work.progress
    val transferKind: StateFlow<TransferKind> = work.kind
    val transferPace: StateFlow<TransferPace?> = work.pace
    val transferHidden: StateFlow<Boolean> = work.hidden

    private val trash = TrashContents(trashRepository, messages, viewModelScope)
    val trashEntries: StateFlow<List<TrashEntry>> = trash.entries
    val showTrash: StateFlow<Boolean> = trash.shown

    private val trashUndo = TrashUndo(viewModelScope)
    val undoableTrash: StateFlow<List<TrashEntry>> = trashUndo.onScreen
    val shellUndoableTrash: StateFlow<List<TrashEntry>> = trashUndo.inShell
    val trashed: SharedFlow<FileOperationSource> = trashUndo.trashed

    private val _consentRequest = MutableStateFlow<IntentSender?>(null)
    val consentRequest: StateFlow<IntentSender?> = _consentRequest.asStateFlow()

    private val probe = PropertiesProbe(fileOperationRepository, viewModelScope)
    val properties: StateFlow<PropertiesState?> = probe.state

    private val _passwordRequest = MutableStateFlow<ArchivePasswordRequest?>(null)
    val passwordRequest: StateFlow<ArchivePasswordRequest?> = _passwordRequest.asStateFlow()

    private val _extracted = MutableStateFlow<ExtractedArchive?>(null)
    val extracted: StateFlow<ExtractedArchive?> = _extracted.asStateFlow()

    private val _created = MutableStateFlow<File?>(null)
    val created: StateFlow<File?> = _created.asStateFlow()

    private val _refreshTick = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    private var paste: PasteSession? = null
    private var pasteJob: Job? = null
    private var stoppable: Job? = null
    private var pendingConsent: PendingConsent? = null

    fun filesChanged(message: String? = null) {
        if (message != null) messages.say(message, inShell = true)
        _refreshTick.update { it + 1 }
    }

    fun enterSelection() = selection.enter()

    fun beginSelection(source: FileOperationSource) = selection.beginWith(source)

    fun selectAll(sources: List<FileOperationSource>) = selection.replaceWith(sources)

    fun clearSelection() = selection.clear()

    fun toggle(source: FileOperationSource) = selection.toggle(source)

    private fun refusedWhileBusy(inShell: Boolean = false, why: String = "다른 작업이 끝난 뒤에 다시 하세요"): Boolean =
        work.running.also { if (it) messages.say(why, inShell) }

    private fun tell(text: String, inShell: Boolean = false) {
        messages.say(text, inShell || work.leftItsScreen)
        work.conclude(text)
    }

    fun hideTransfer() = work.hide()

    fun showTransfer() = work.show()

    override fun onCleared() = work.abandon()

    fun leaveScreen() = clearSelection()

    fun stage(move: Boolean, sources: List<FileOperationSource> = selected.value) {
        if (sources.isEmpty()) return
        staging.set(if (move) sources.withoutContentsOfOthers() else sources, move)
        clearSelection()
    }

    fun cancelStage() = staging.clear()

    fun paste(destination: OperationDestination) {
        val sources = staging.sources.value
        if (sources.isEmpty() || refusedWhileBusy()) return
        val move = staging.move.value
        val session = PasteSession(fileOperationRepository, sources, destination, move) { work.report(it) }
        staging.clear()
        paste = session
        work.begin(if (move) TransferKind.MOVE else TransferKind.COPY, session.progress)
        pasteJob = viewModelScope.launch {
            session.measure()
            runPasteQueue(session, ConflictPolicy.ASK)
        }
    }

    private suspend fun runPasteQueue(session: PasteSession, firstPolicy: ConflictPolicy?) {
        work.resume(session.progress)
        var policy = firstPolicy
        while (true) {
            val source = session.next ?: break
            val outcome = try {
                session.transferNext(policy ?: session.stickyPolicy ?: ConflictPolicy.ASK)
            } catch (e: ConsentRequiredException) {
                pendingConsent = PendingConsent.PasteRetry
                _consentRequest.value = e.intentSender
                pausePaste()
                return
            }
            policy = null
            if (outcome.conflict) {
                conflicts.ask(source, inShell = work.leftItsScreen)
                pausePaste()
                return
            }
        }
        finishPaste(session.summary(cancelled = false))
    }

    private fun pausePaste() {
        pasteJob = null
        work.waitForAnAnswer()
    }

    private fun finishPaste(summary: String) {
        paste = null
        pasteJob = null
        tell(summary)
        filesChanged()
        work.end()
    }

    fun cancelTransfer() {
        stoppable?.takeIf { it.isActive }?.let { it.cancel(); return }
        val job = pasteJob ?: return
        val session = paste ?: return
        pasteJob = null
        viewModelScope.launch {
            job.cancelAndJoin()
            finishPaste(session.summary(cancelled = true))
        }
    }

    fun resolveConflict(policy: ConflictPolicy, applyRemaining: Boolean) {
        conflicts.clear()
        val session = paste ?: return
        if (applyRemaining && (policy == ConflictPolicy.SKIP || policy == ConflictPolicy.AUTO_RENAME)) {
            session.stickyPolicy = policy
        }
        pasteJob = viewModelScope.launch { runPasteQueue(session, policy) }
    }

    fun cancelConflict() {
        conflicts.clear()
        val session = paste ?: return
        finishPaste(session.summary(cancelled = true))
    }

    fun delete(sources: List<FileOperationSource>, offerUndo: Boolean = false) {
        if (sources.isNotEmpty()) startDelete(sources, if (offerUndo) emptyList() else null, undoInShell = false)
    }

    fun deleteOfferingShellUndo(sources: List<FileOperationSource>): Boolean =
        sources.isNotEmpty() && startDelete(sources, emptyList(), undoInShell = true)

    private fun startDelete(sources: List<FileOperationSource>, restorable: List<TrashEntry>?, undoInShell: Boolean): Boolean {
        if (refusedWhileBusy(inShell = undoInShell)) return false
        val outermost = sources.withoutContentsOfOthers()
        selection.drop(sources - outermost.toSet())
        work.begin(TransferKind.DELETE)
        stoppable = viewModelScope.launch { runDeleteQueue(outermost, restorable, undoInShell) }
        return true
    }

    private suspend fun runDeleteQueue(sources: List<FileOperationSource>, restorable: List<TrashEntry>?, undoInShell: Boolean) {
        var done = 0
        var trashed = restorable
        try {
            for (source in sources) {
                yield()
                work.report(TransferProgress(filesDone = done, filesTotal = sources.size, currentName = source.name))
                val outcome = try {
                    withContext(NonCancellable) { trashRepository.delete(listOf(source)).first() }
                } catch (e: ConsentRequiredException) {
                    pendingConsent = PendingConsent.DeleteRetry(sources.drop(done), trashed, undoInShell || work.leftItsScreen)
                    _consentRequest.value = e.intentSender
                    return
                }
                when (outcome) {
                    is TrashOutcome.Failed -> tell(outcome.error, inShell = undoInShell)
                    is TrashOutcome.Trashed -> trashed = trashUndo.record(outcome, trashed)
                }
                done++
            }
        } finally {
            val paused = pendingConsent is PendingConsent.DeleteRetry
            if (!paused && done < sources.size) tell("취소됨, 완료 ${done}건")
            if (!paused && !trashed.isNullOrEmpty()) trashUndo.offer(trashed, undoInShell || work.leftItsScreen)
            selection.drop(sources.take(done))
            filesChanged()
            if (trash.shown.value) viewModelScope.launch { trash.reload() }
            if (paused) work.waitForAnAnswer() else work.end()
        }
    }

    fun undoTrash(entries: List<TrashEntry>, inShell: Boolean = false) {
        if (entries == trashUndo.onScreen.value) trashUndo.dropFromScreen()
        if (refusedWhileBusy(inShell, why = "다른 작업 중이라 되돌리지 못했습니다. 휴지통에서 복원하세요")) return
        putBack(entries.map { it.id }, entries.firstOrNull()?.name, inShell)
    }

    private fun putBack(ids: List<String>, firstName: String?, inShell: Boolean) {
        launchWork(TransferKind.RESTORE, TransferProgress(currentName = firstName)) {
            trash.putBack(ids)?.let { tell(it, inShell) }
            if (trash.shown.value) trash.reload()
            filesChanged()
        }
    }

    fun consumeUndoableTrash() = trashUndo.dropFromScreen()

    internal fun takeShellUndo() = trashUndo.takeFromShell()

    suspend fun rename(file: File, newName: String): NameChange {
        if (work.running) return NameChange.Busy
        return fileOperationRepository.rename(file, newName).also { if (it is NameChange.Done) filesChanged() }
    }

    suspend fun createFolder(parent: File, name: String): NameChange =
        fileOperationRepository.createFolder(parent, name).also { if (it is NameChange.Done) filesChanged() }

    fun showProperties(sources: List<FileOperationSource>) = probe.start(sources)

    fun dismissProperties() = probe.stop()

    suspend fun zip(sources: List<FileOperationSource>, parent: File, name: String): NameChange =
        fileOperationRepository.claimZipName(parent, name).also { if (it is NameChange.Done) zip(sources, it.file) }

    fun zip(sources: List<FileOperationSource>, target: File) {
        if (sources.isEmpty() || refusedWhileBusy()) return
        launchStoppable(TransferKind.ZIP, TransferProgress(currentName = target.name)) {
            fileOperationRepository.zip(sources, target, work::report).onSuccess {
                selection.drop(sources)
                _created.value = it
                if (work.leftItsScreen) tell(TransferKind.ZIP.finished)
                filesChanged()
            }.onFailure { tell(it.message ?: "ZIP 생성 실패") }
        }
    }

    fun extract(archive: File, password: CharArray? = null) {
        if (refusedWhileBusy()) return
        takeExtracted()
        launchStoppable(TransferKind.EXTRACT) {
            fileOperationRepository.extract(archive, password) {
                _passwordRequest.value = null
                work.report(it)
            }.onSuccess { (folder, isWhole) ->
                if (isWhole) _extracted.value = ExtractedArchive(archive, folder) else messages.say("압축 파일에 풀지 못한 내용이 더 있습니다")
                _created.value = folder
                filesChanged()
            }.onFailure { error ->
                val ask = passwordRequestFor(archive, error)
                _passwordRequest.value = ask
                if (ask == null) tell("압축을 풀 수 없습니다: ${error.message}") else error.message?.let(work::conclude)
            }
        }
    }

    private fun launchStoppable(kind: TransferKind, progress: TransferProgress = TransferProgress(), block: suspend () -> Unit) {
        stoppable = launchWork(kind, progress) {
            try {
                block()
            } catch (e: CancellationException) {
                tell("취소됨")
                throw e
            }
        }
    }

    private fun launchWork(kind: TransferKind, progress: TransferProgress = TransferProgress(), block: suspend () -> Unit): Job {
        work.begin(kind, progress)
        return viewModelScope.launch {
            try {
                block()
            } finally {
                work.end()
            }
        }
    }

    fun dismissPasswordRequest() {
        _passwordRequest.value = null
    }

    internal fun takeExtracted() {
        _extracted.value = null
    }

    fun consumeCreated() {
        _created.value = null
    }

    fun openTrash() {
        viewModelScope.launch { trash.open() }
    }

    fun closeTrash() = trash.close()

    fun restore(id: String) = restore(listOf(id))

    fun restore(ids: List<String>) {
        if (ids.isEmpty() || refusedWhileBusy(inShell = true)) return
        putBack(ids, trashEntries.value.firstOrNull { it.id in ids }?.name, inShell = true)
    }

    fun deleteForever(ids: List<String>) {
        if (ids.isEmpty() || refusedWhileBusy(inShell = true)) return
        launchWork(TransferKind.DELETE_FOREVER) { trash.deleteForever(ids)?.let { tell(it, inShell = true) } }
    }

    fun emptyTrash() {
        if (refusedWhileBusy(inShell = true)) return
        launchWork(TransferKind.EMPTY_TRASH) { trash.empty()?.let { tell(it, inShell = true) } }
    }

    fun consumeMessage() = messages.consume()

    fun onConsentResult(granted: Boolean) {
        _consentRequest.value = null
        val pending = pendingConsent ?: return
        pendingConsent = null
        if (!granted) tell("권한 동의가 거부되었습니다")
        when (pending) {
            is PendingConsent.PasteRetry -> {
                val session = paste ?: return
                if (!granted) session.dropNext()
                pasteJob = viewModelScope.launch { runPasteQueue(session, null) }
            }
            is PendingConsent.DeleteRetry -> {
                if (refusedWhileBusy(inShell = pending.undoInShell)) return
                val left = if (granted) pending.sources else pending.sources.drop(1)
                work.resume(TransferProgress(filesTotal = left.size))
                stoppable = viewModelScope.launch { runDeleteQueue(left, pending.restorable, pending.undoInShell) }
            }
        }
    }
}
