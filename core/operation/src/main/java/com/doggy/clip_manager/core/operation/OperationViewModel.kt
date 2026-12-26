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
) : ViewModel() {

    private val _selectionMode = MutableStateFlow(false)
    val selectionMode: StateFlow<Boolean> = _selectionMode.asStateFlow()

    private val _selected = MutableStateFlow(Selection())
    val selected: StateFlow<List<FileOperationSource>> = _selected.asStateFlow()

    private val staging = Staging(savedState)
    val staged: StateFlow<List<FileOperationSource>> = staging.sources
    val stagedMove: StateFlow<Boolean> = staging.move

    private val _conflict = MutableStateFlow<FileOperationSource?>(null)
    val conflict: StateFlow<FileOperationSource?> = _conflict.asStateFlow()

    internal val messages = Messages()
    val message: StateFlow<String?> = messages.onScreen
    val shellMessage: StateFlow<String?> = messages.inShell

    private val work = Work()
    val busy: StateFlow<Boolean> = work.busy
    val transfer: StateFlow<TransferProgress?> = work.progress
    val transferKind: StateFlow<TransferKind> = work.kind

    private val _trashEntries = MutableStateFlow<List<TrashEntry>>(emptyList())
    val trashEntries: StateFlow<List<TrashEntry>> = _trashEntries.asStateFlow()

    private val trashUndo = TrashUndo(viewModelScope)
    val undoableTrash: StateFlow<List<TrashEntry>> = trashUndo.onScreen
    val shellUndoableTrash: StateFlow<List<TrashEntry>> = trashUndo.inShell
    val trashed: SharedFlow<FileOperationSource> = trashUndo.trashed

    private val _showTrash = MutableStateFlow(false)
    val showTrash: StateFlow<Boolean> = _showTrash.asStateFlow()

    private val _consentRequest = MutableStateFlow<IntentSender?>(null)
    val consentRequest: StateFlow<IntentSender?> = _consentRequest.asStateFlow()

    private val _properties = MutableStateFlow<PropertiesState?>(null)
    val properties: StateFlow<PropertiesState?> = _properties.asStateFlow()
    private var propertiesJob: Job? = null

    private val _passwordRequest = MutableStateFlow<ArchivePasswordRequest?>(null)
    val passwordRequest: StateFlow<ArchivePasswordRequest?> = _passwordRequest.asStateFlow()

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

    fun enterSelection() {
        _selectionMode.value = true
    }

    fun beginSelection(source: FileOperationSource) {
        _selectionMode.value = true
        _selected.value += source
    }

    fun selectAll(sources: List<FileOperationSource>) {
        _selectionMode.value = true
        _selected.value = Selection(sources)
    }

    fun clearSelection() {
        _selectionMode.value = false
        _selected.value = Selection()
    }

    private fun refusedWhileBusy(inShell: Boolean = false, why: String = "다른 작업이 끝난 뒤에 다시 하세요"): Boolean =
        work.running.also { if (it) messages.say(why, inShell) }

    private fun deselect(sources: List<FileOperationSource>) {
        _selected.value = _selected.value.without(sources)
        if (_selected.value.isEmpty()) _selectionMode.value = false
    }

    fun toggle(source: FileOperationSource) {
        val selection = _selected.value
        _selected.value = if (source in selection) selection - source else selection + source
    }

    fun leaveScreen() = clearSelection()

    fun stage(move: Boolean, sources: List<FileOperationSource> = _selected.value) {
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
                _conflict.value = source
                pausePaste()
                return
            }
        }
        finishPaste(session.summary(cancelled = false))
    }

    private fun pausePaste() {
        pasteJob = null
        work.end()
    }

    private fun finishPaste(summary: String) {
        paste = null
        pasteJob = null
        messages.say(summary)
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
        _conflict.value = null
        val session = paste ?: return
        if (applyRemaining && (policy == ConflictPolicy.SKIP || policy == ConflictPolicy.AUTO_RENAME)) {
            session.stickyPolicy = policy
        }
        pasteJob = viewModelScope.launch { runPasteQueue(session, policy) }
    }

    fun cancelConflict() {
        _conflict.value = null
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
        deselect(sources - outermost.toSet())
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
                    pendingConsent = PendingConsent.DeleteRetry(sources.drop(done), trashed, undoInShell)
                    _consentRequest.value = e.intentSender
                    return
                }
                when (outcome) {
                    is TrashOutcome.Failed -> messages.say(outcome.error, inShell = undoInShell)
                    is TrashOutcome.Trashed -> trashed = trashUndo.record(outcome, trashed)
                }
                done++
            }
        } finally {
            val paused = pendingConsent is PendingConsent.DeleteRetry
            if (!paused && done < sources.size) messages.say("취소됨, 완료 ${done}건")
            if (!paused && !trashed.isNullOrEmpty()) trashUndo.offer(trashed, undoInShell)
            deselect(sources.take(done))
            filesChanged()
            work.end()
        }
    }

    fun undoTrash(entries: List<TrashEntry>, inShell: Boolean = false) {
        if (entries == trashUndo.onScreen.value) trashUndo.dropFromScreen()
        if (refusedWhileBusy(inShell, why = "다른 작업 중이라 되돌리지 못했습니다. 휴지통에서 복원하세요")) return
        work.begin(TransferKind.RESTORE, TransferProgress(currentName = entries.firstOrNull()?.name))
        viewModelScope.launch {
            val failure = entries.map { trashRepository.restore(it.id) }.firstNotNullOfOrNull { it.exceptionOrNull() }
            failure?.let { messages.say(it.message ?: "복원 실패") }
            filesChanged()
            work.end()
        }
    }

    fun consumeUndoableTrash() = trashUndo.dropFromScreen()

    internal fun takeShellUndo() = trashUndo.takeFromShell()

    suspend fun rename(file: File, newName: String): NameChange =
        fileOperationRepository.rename(file, newName).also { if (it is NameChange.Done) filesChanged() }

    suspend fun createFolder(parent: File, name: String): NameChange =
        fileOperationRepository.createFolder(parent, name).also { if (it is NameChange.Done) filesChanged() }

    fun showProperties(sources: List<FileOperationSource>) {
        if (sources.isEmpty()) return
        propertiesJob?.cancel()
        _properties.value = PropertiesState.Measuring(sources)
        propertiesJob = viewModelScope.launch {
            _properties.value = PropertiesState.Measured(sources, sources.map { fileOperationRepository.inspect(it) })
        }
    }

    fun dismissProperties() {
        propertiesJob?.cancel()
        _properties.value = null
    }

    suspend fun zip(sources: List<FileOperationSource>, parent: File, name: String): NameChange =
        fileOperationRepository.claimZipName(parent, name).also { if (it is NameChange.Done) zip(sources, it.file) }

    fun zip(sources: List<FileOperationSource>, target: File) {
        if (sources.isEmpty() || refusedWhileBusy()) return
        launchStoppable(TransferKind.ZIP, TransferProgress(currentName = target.name)) {
            fileOperationRepository.zip(sources, target, work::report).onSuccess {
                deselect(sources)
                _created.value = it
                filesChanged()
            }.onFailure { messages.say(it.message ?: "ZIP 생성 실패") }
        }
    }

    fun extract(archive: File, password: CharArray? = null) {
        if (refusedWhileBusy()) return
        launchStoppable(TransferKind.EXTRACT) {
            fileOperationRepository.extract(archive, password) {
                _passwordRequest.value = null
                work.report(it)
            }.onSuccess {
                _created.value = it
                filesChanged()
            }.onFailure { error ->
                val ask = passwordRequestFor(archive, error)
                _passwordRequest.value = ask
                if (ask == null) messages.say("압축을 풀 수 없습니다: ${error.message}")
            }
        }
    }

    private fun launchStoppable(kind: TransferKind, progress: TransferProgress = TransferProgress(), block: suspend () -> Unit) {
        work.begin(kind, progress)
        stoppable = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                messages.say("취소됨")
                throw e
            } finally {
                work.end()
            }
        }
    }

    fun dismissPasswordRequest() {
        _passwordRequest.value = null
    }

    fun consumeCreated() {
        _created.value = null
    }

    fun openTrash() {
        _showTrash.value = true
        viewModelScope.launch { _trashEntries.value = trashRepository.list() }
    }

    fun closeTrash() {
        _showTrash.value = false
    }

    fun restore(id: String) {
        if (refusedWhileBusy()) return
        work.begin(TransferKind.RESTORE, TransferProgress(currentName = _trashEntries.value.firstOrNull { it.id == id }?.name))
        viewModelScope.launch {
            val result = trashRepository.restore(id)
            result.exceptionOrNull()?.let { messages.say(it.message ?: "복원 실패") }
            _trashEntries.value = trashRepository.list()
            if (result.isSuccess) filesChanged()
            work.end()
        }
    }

    fun consumeMessage() = messages.consume()

    fun emptyTrash() {
        if (refusedWhileBusy()) return
        work.begin(TransferKind.EMPTY_TRASH)
        viewModelScope.launch {
            val result = trashRepository.empty()
            result.exceptionOrNull()?.let { messages.say(it.message ?: "휴지통 비우기 실패") }
            _trashEntries.value = trashRepository.list()
            work.end()
        }
    }

    fun onConsentResult(granted: Boolean) {
        _consentRequest.value = null
        val pending = pendingConsent ?: return
        pendingConsent = null
        if (!granted) messages.say("권한 동의가 거부되었습니다")
        when (pending) {
            is PendingConsent.PasteRetry -> {
                val session = paste ?: return
                if (!granted) session.dropNext()
                pasteJob = viewModelScope.launch { runPasteQueue(session, null) }
            }
            is PendingConsent.DeleteRetry -> startDelete(if (granted) pending.sources else pending.sources.drop(1), pending.restorable, pending.undoInShell)
        }
    }
}
