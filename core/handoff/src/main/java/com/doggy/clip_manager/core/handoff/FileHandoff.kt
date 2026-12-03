package com.doggy.clip_manager.core.handoff

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FileHandoff(private val context: Context, private val archives: ArchiveRepository = ArchiveRepository()) {
    private val authority = "${context.packageName}.handoff"

    suspend fun share(sources: List<FileOperationSource>) {
        if (sources.isEmpty()) return
        val files = resolve(sources) ?: return
        start(shareIntent(files, context.getString(R.string.core_handoff_share)))
    }

    suspend fun openWith(source: FileOperationSource) {
        val file = resolve(listOf(source))?.single() ?: return
        start(openWithIntent(file, context.getString(R.string.core_handoff_open_with)))
    }

    private suspend fun resolve(sources: List<FileOperationSource>): List<HandoffFile>? = try {
        withContext(Dispatchers.IO) { sources.map { handoffFile(it) } }
    } catch (e: IOException) {
        toast(R.string.core_handoff_failed)
        null
    } catch (e: ArchiveException) {
        toast(R.string.core_handoff_failed)
        null
    }

    private suspend fun handoffFile(source: FileOperationSource): HandoffFile = when (source) {
        is FileOperationSource.Local -> HandoffFile(contentUri(source.file), mimeTypeOf(source.name))
        is FileOperationSource.Content -> Uri.parse(source.uri).let { uri ->
            HandoffFile(uri, context.contentResolver.getType(uri) ?: mimeTypeOf(source.name))
        }
        is FileOperationSource.Archived -> HandoffFile(contentUri(extract(source)), mimeTypeOf(source.name))
    }

    private suspend fun extract(source: FileOperationSource.Archived): File {
        val bytes = archives.open(source.archive, source.path, source.password)
        val dir = File(context.cacheDir, "handoff/${UUID.randomUUID()}").apply { mkdirs() }
        return File(dir, source.name).apply { writeBytes(bytes) }
    }

    private fun contentUri(file: File): Uri = FileProvider.getUriForFile(context, authority, file)

    private fun start(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.core_handoff_no_app)
        }
    }

    private fun toast(@StringRes message: Int) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun rememberFileHandoff(): FileHandoff {
    val context = LocalContext.current
    return remember(context) { FileHandoff(context) }
}
