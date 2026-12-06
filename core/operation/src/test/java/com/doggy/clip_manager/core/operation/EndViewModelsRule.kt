package com.doggy.clip_manager.core.operation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import kotlinx.coroutines.job
import org.junit.rules.ExternalResource

class EndViewModelsRule : ExternalResource() {
    private val viewModels = mutableListOf<ViewModel>()

    fun <T : ViewModel> track(viewModel: T): T = viewModel.also { viewModels += it }

    override fun after() {
        val jobs = viewModels.map { it.viewModelScope.coroutineContext.job.apply { cancel() } }
        awaitRunningMain(END_TIMEOUT_MS) { jobs.all { it.isCompleted } }
    }

    private companion object {
        const val END_TIMEOUT_MS = 10_000L
    }
}
