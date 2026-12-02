package com.doggy.clip_manager.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.extension.OpenRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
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
    private val views = Channel<Pair<Uri, String?>>(Channel.UNLIMITED)
    private val opened = Channel<OpenRequest>(Channel.UNLIMITED)
    private val files = IncomingFiles(context, storage)

    val requests: Flow<OpenRequest> = opened.receiveAsFlow()

    init {
        viewModelScope.launch {
            for ((uri, type) in views) {
                val request = withContext(Dispatchers.IO) { files.read(uri, type)?.openRequest() }
                if (request != null) {
                    opened.send(request)
                } else {
                    Toast.makeText(context, R.string.incoming_open_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun receive(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.data?.let { views.trySend(it to intent.type) }
    }
}
