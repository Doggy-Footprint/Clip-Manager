package com.doggy.clip_manager.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.extension.Incoming
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class IncomingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    storage: FileRepository,
) : ViewModel() {
    private val routed = Channel<Incoming>(Channel.UNLIMITED)
    private val files = IncomingFiles(context, storage)
    private var reading: Job? = null

    val routes: Flow<Incoming> = routed.receiveAsFlow()

    fun receive(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uri = intent.data ?: return
        reading?.cancel()
        reading = viewModelScope.launch {
            val route = withContext(Dispatchers.IO) { files.read(uri, intent.type)?.route() }
            if (route != null) {
                routed.send(route)
            } else {
                Toast.makeText(context, R.string.incoming_open_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
