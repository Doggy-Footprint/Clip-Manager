package com.doggy.clip_manager.feature.fileinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.model.LabelName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class LabelManagerViewModel @Inject constructor(private val labels: LabelStore) : ViewModel() {
    fun observe(category: LabelCategory): Flow<List<StoredLabel>> = labels.observe(category)

    fun setStarred(label: StoredLabel, starred: Boolean) {
        viewModelScope.launch { labels.setStarred(label.id, starred) }
    }

    fun rename(category: LabelCategory, label: StoredLabel, name: LabelName) {
        viewModelScope.launch { labels.rename(category, label.id, name) }
    }

    fun merge(category: LabelCategory, label: StoredLabel, into: StoredLabel) = rename(category, label, into.label.name)

    fun delete(category: LabelCategory, label: StoredLabel) {
        viewModelScope.launch { labels.delete(category, label.id) }
    }
}
