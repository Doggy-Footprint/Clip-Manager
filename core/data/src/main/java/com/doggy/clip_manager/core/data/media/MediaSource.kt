package com.doggy.clip_manager.core.data.media

import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaQuery

interface MediaSource {
    suspend fun query(query: MediaQuery): List<MediaEntry>
}
