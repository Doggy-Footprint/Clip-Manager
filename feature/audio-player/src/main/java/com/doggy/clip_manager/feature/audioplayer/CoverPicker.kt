package com.doggy.clip_manager.feature.audioplayer

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ZIP_TYPES = setOf("application/zip", "application/x-zip-compressed", "application/x-cbz", "application/vnd.comicbook+zip")
private val ZIP_NAMES = setOf("zip", "cbz")

internal class CoverPicker(val changing: Boolean, val choose: (fingerprint: String) -> Unit)

@Composable
internal fun rememberCoverPicker(covers: TrackCovers): CoverPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val change by covers.change.collectAsStateWithLifecycle()
    var choosingFor by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val fingerprint = choosingFor
        choosingFor = null
        if (uri != null && fingerprint != null) {
            scope.launch { covers.choose(fingerprint, withContext(Dispatchers.IO) { context.contentResolver.pickedFile(uri) }) }
        }
    }
    LaunchedEffect(change) {
        if (change != CoverChange.FAILED) return@LaunchedEffect
        Toast.makeText(context, R.string.feature_audio_player_cover_failed, Toast.LENGTH_SHORT).show()
        covers.failureShown()
    }
    return CoverPicker(changing = change == CoverChange.RUNNING) { fingerprint ->
        choosingFor = fingerprint
        picker.launch(arrayOf("image/*") + ZIP_TYPES)
    }
}

private fun ContentResolver.pickedFile(uri: Uri): FileOperationSource.Content {
    val name = displayName(uri) ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    val isUnnamedZip = getType(uri) in ZIP_TYPES && name.substringAfterLast('.', "").lowercase() !in ZIP_NAMES
    return FileOperationSource.Content(uri.toString(), if (isUnnamedZip) "$name.zip" else name)
}

private fun ContentResolver.displayName(uri: Uri): String? = try {
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
    }
} catch (_: RuntimeException) {
    null
}
