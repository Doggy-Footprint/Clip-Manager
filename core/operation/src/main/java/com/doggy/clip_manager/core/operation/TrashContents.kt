package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.RestoredItem
import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.data.operation.TrashRepository
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class TrashContents(
    private val repository: TrashRepository,
    private val messages: Messages,
    private val scope: CoroutineScope,
) {
    private val _entries = MutableStateFlow<List<TrashEntry>>(emptyList())
    val entries: StateFlow<List<TrashEntry>> = _entries.asStateFlow()

    private val _shown = MutableStateFlow(false)
    val shown: StateFlow<Boolean> = _shown.asStateFlow()

    private var measuring: Job? = null

    suspend fun open() {
        _shown.value = true
        reload()
    }

    fun close() {
        _shown.value = false
    }

    suspend fun reload() {
        try {
            val listed = repository.list()
            measuring?.cancel()
            _entries.value = listed
            measuring = scope.launch { _entries.value = repository.withSizes(listed) }
        } catch (e: IOException) {
            close()
            messages.say(e.message ?: "휴지통을 열지 못했습니다", inShell = true)
        }
    }

    suspend fun putBack(ids: List<String>, inShell: Boolean) {
        val results = repository.restore(ids.toSet())
        listOfNotNull(failuresAmong(results), strayedAmong(results)).takeIf { it.isNotEmpty() }?.let { messages.say(it.joinToString(". "), inShell) }
    }

    private fun failuresAmong(results: List<Result<RestoredItem>>): String? {
        val failures = results.mapNotNull { it.exceptionOrNull() }
        val reason = failures.ifEmpty { return null }.first().message ?: "복원 실패"
        return if (results.size == 1) reason else "${results.size}개 중 ${failures.size}개를 복원하지 못했습니다: $reason"
    }

    private fun strayedAmong(results: List<Result<RestoredItem>>): String? {
        val folders = results.mapNotNull { it.getOrNull()?.strayedTo }.ifEmpty { return null }
        val where = folders.distinct().joinToString { "‘$it’" }
        return if (results.size == 1) "원래 폴더 대신 $where 폴더로 복원했습니다" else "${folders.size}개는 원래 폴더 대신 $where 폴더로 복원했습니다"
    }

    suspend fun deleteForever(ids: List<String>) {
        val chosen = ids.toSet()
        repository.deleteForever(chosen)
        reload()
        val left = _entries.value.count { it.id in chosen }
        if (left > 0) messages.say("${left}개를 완전히 삭제하지 못했습니다", inShell = true)
    }

    suspend fun empty() {
        repository.empty().exceptionOrNull()?.let { messages.say(it.message ?: "휴지통 비우기 실패", inShell = true) }
        reload()
    }
}
