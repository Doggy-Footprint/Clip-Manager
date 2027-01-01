package com.doggy.clip_manager.feature.network.provider

import android.content.ContentResolver
import android.net.Uri
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.feature.network.RemotePath

internal fun remoteAuthorityOf(packageName: String): String = "$packageName.network"

internal data class RemoteAddress(val serverId: String, val path: RemotePath) {
    fun toUri(authority: String): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_CONTENT)
        .authority(authority)
        .appendPath(serverId)
        .apply { path.segments.forEach(::appendPath) }
        .build()

    fun toSource(authority: String) = FileOperationSource.Content(toUri(authority).toString(), path.name)

    companion object {
        fun of(uri: Uri): RemoteAddress? {
            val segments = uri.pathSegments
            val path = RemotePath.of(segments.drop(1)) ?: return null
            return if (path.isRoot) null else RemoteAddress(segments.first(), path)
        }
    }
}
