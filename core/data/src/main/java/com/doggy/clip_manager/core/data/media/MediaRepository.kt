package com.doggy.clip_manager.core.data.media

import android.util.Log
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

interface MediaRepository {
    suspend fun query(query: MediaQuery): List<MediaEntry>
}

internal class DefaultMediaRepository @Inject constructor(
    private val sources: Set<@JvmSuppressWildcards MediaSource>,
    private val filters: Set<@JvmSuppressWildcards MediaFilter>,
) : MediaRepository {
    override suspend fun query(query: MediaQuery): List<MediaEntry> = coroutineScope {
        val results = sources.map { source -> async { entriesOf(source, query) } }
        MediaAggregation.combine(results.map { it.await() }, filters)
    }

    private suspend fun entriesOf(source: MediaSource, query: MediaQuery): List<MediaEntry> = try {
        source.query(query)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(LOG_TAG, "${source::class.java.name} could not list ${query.kinds}", e)
        emptyList()
    }

    private companion object {
        const val LOG_TAG = "MediaRepository"
    }
}
