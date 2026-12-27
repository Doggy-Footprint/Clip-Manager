package com.doggy.clip_manager.feature.videoplayer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class InMemoryPreferences : DataStore<Preferences> {
    private val stored = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = stored

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        transform(stored.value).also { stored.value = it }
}
