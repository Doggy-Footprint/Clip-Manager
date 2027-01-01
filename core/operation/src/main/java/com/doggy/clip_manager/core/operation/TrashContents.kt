package com.doggy.clip_manager.core.operation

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

    suspend fun putBack(ids: List<String>): String? {
        val results = repository.restore(ids.toSet())
        val failures = results.mapNotNull { it.exceptionOrNull() }
        if (failures.isEmpty()) return null
        val reason = failures.first().message ?: "복원 실패"
        return if (results.size == 1) reason else "${results.size}개 중 ${failures.size}개를 복원하지 못했습니다: $reason"
    }

    suspend fun deleteForever(ids: List<String>): String? {
        val chosen = ids.toSet()
        repository.deleteForever(chosen)
        reload()
        val left = _entries.value.count { it.id in chosen }
        return "${left}개를 완전히 삭제하지 못했습니다".takeIf { left > 0 }
    }

    suspend fun empty(listed: List<String>): String? {
        val failure = repository.empty(listed.toSet()).exceptionOrNull()
        reload()
        return failure?.let { it.message ?: "휴지통 비우기 실패" }
    }
}
