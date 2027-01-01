package com.doggy.clip_manager.feature.pickdocument

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val DOCUMENT = "document"

internal sealed interface Picked {
    data object Checking : Picked

    data class Readable(val document: Uri) : Picked
}

@HiltViewModel
internal class PickedDocumentViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val savedState: SavedStateHandle,
    private val checker: DocumentChecker,
) : ViewModel() {
    private val _picked = MutableStateFlow<Picked?>(null)
    val picked: StateFlow<Picked?> = _picked.asStateFlow()
    private var check: Job? = null

    init {
        savedState.get<Uri>(DOCUMENT)?.let(::open)
    }

    fun open(document: Uri) {
        close()
        savedState[DOCUMENT] = document
        _picked.value = Picked.Checking
        check = viewModelScope.launch {
            when (checker.check(document)) {
                DocumentCheck.READABLE -> _picked.value = Picked.Readable(document)
                DocumentCheck.UNSUPPORTED -> refuse(R.string.feature_pick_document_unsupported)
                DocumentCheck.UNREADABLE -> refuse(R.string.feature_pick_document_unreadable)
            }
        }
    }

    fun close() {
        check?.cancel()
        savedState.remove<Uri>(DOCUMENT)
        _picked.value = null
    }

    private fun refuse(@StringRes reason: Int) {
        Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
        close()
    }
}
