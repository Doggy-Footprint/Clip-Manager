package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.database.Cursor
import android.media.ExifInterface
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.ui.ViewerState
import com.doggy.clip_manager.core.ui.rememberViewerState
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class ImageInfo(
    val name: String,
    val width: Int,
    val height: Int,
    val mime: String?,
    val bytes: Long?,
    val modifiedMillis: Long?,
    val takenAt: String?,
    val camera: String?,
    val orientation: Orientation?,
)

internal data class Orientation(val degrees: Int, val mirrored: Boolean)

internal fun readInfo(resolver: ContentResolver, request: OpenRequest.Overlay, shown: ShownImage): ImageInfo {
    val bounds = readBounds(resolver, shown.uri)
    val stats = when (request) {
        is OpenRequest.Image -> resolver.stats(request.uri)
        is OpenRequest.File -> when (val source = request.source) {
            is FileOperationSource.Local -> FileStats(source.file.length(), source.file.lastModified())
            is FileOperationSource.Content -> resolver.stats(source.uri)
            is FileOperationSource.Archived -> FileStats(Uri.parse(shown.uri).path?.let { File(it).length() }, null)
        }
    }
    val exif = resolver.exif(shown.uri)
    return ImageInfo(
        name = shown.name,
        width = bounds.width,
        height = bounds.height,
        mime = bounds.mime ?: resolver.getType(Uri.parse(shown.uri)),
        bytes = stats.bytes,
        modifiedMillis = stats.modifiedMillis,
        takenAt = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif?.getAttribute(ExifInterface.TAG_DATETIME),
        camera = exif?.camera(),
        orientation = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)?.let(ORIENTATIONS::get),
    )
}

private data class FileStats(val bytes: Long?, val modifiedMillis: Long?)

private fun ContentResolver.stats(uri: String): FileStats =
    query(Uri.parse(uri), null, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        FileStats(
            bytes = cursor.long(OpenableColumns.SIZE),
            modifiedMillis = cursor.long(MediaStore.MediaColumns.DATE_MODIFIED)?.times(MILLIS_PER_SECOND)
                ?: cursor.long(DocumentsContract.Document.COLUMN_LAST_MODIFIED),
        )
    } ?: FileStats(null, null)

private fun Cursor.long(column: String): Long? = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)

private fun ContentResolver.exif(uri: String): ExifInterface? = try {
    read(uri) { ExifInterface(it) }
} catch (e: IOException) {
    null
}

private fun ExifInterface.camera(): String? {
    val make = getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
    val model = getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
    return when {
        model.isEmpty() -> make.ifEmpty { null }
        make.isEmpty() || model.startsWith(make, ignoreCase = true) -> model
        else -> "$make $model"
    }
}

private val ORIENTATIONS = mapOf(
    ExifInterface.ORIENTATION_NORMAL to Orientation(0, mirrored = false),
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL to Orientation(0, mirrored = true),
    ExifInterface.ORIENTATION_ROTATE_180 to Orientation(180, mirrored = false),
    ExifInterface.ORIENTATION_FLIP_VERTICAL to Orientation(180, mirrored = true),
    ExifInterface.ORIENTATION_TRANSPOSE to Orientation(90, mirrored = true),
    ExifInterface.ORIENTATION_ROTATE_90 to Orientation(90, mirrored = false),
    ExifInterface.ORIENTATION_TRANSVERSE to Orientation(270, mirrored = true),
    ExifInterface.ORIENTATION_ROTATE_270 to Orientation(270, mirrored = false),
)

@Composable
internal fun ImageInfoDialog(shown: ShownImages, request: OpenRequest.Overlay, onDismiss: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val state = rememberViewerState(request) { readInfo(resolver, request, shown.of(request)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_image_viewer_info_close)) } },
        title = { Text(stringResource(R.string.feature_image_viewer_info)) },
        text = {
            when (state) {
                ViewerState.Loading -> CircularProgressIndicator()
                is ViewerState.Failed -> Text(state.message)
                is ViewerState.Ready -> InfoRows(state.value)
            }
        },
    )
}

@Composable
private fun InfoRows(info: ImageInfo) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_image_viewer_info_row_spacing))) {
        InfoRow(R.string.feature_image_viewer_info_name, info.name)
        InfoRow(R.string.feature_image_viewer_info_resolution, stringResource(R.string.feature_image_viewer_info_resolution_value, info.width, info.height))
        info.bytes?.let { InfoRow(R.string.feature_image_viewer_info_size, Formatter.formatFileSize(context, it)) }
        info.modifiedMillis?.let { InfoRow(R.string.feature_image_viewer_info_modified, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))) }
        info.mime?.let { InfoRow(R.string.feature_image_viewer_info_type, it) }
        info.takenAt?.let { InfoRow(R.string.feature_image_viewer_info_taken, exifDate(it)) }
        info.camera?.let { InfoRow(R.string.feature_image_viewer_info_camera, it) }
        info.orientation?.let {
            val label = if (it.mirrored) R.string.feature_image_viewer_info_degrees_mirrored else R.string.feature_image_viewer_info_degrees
            InfoRow(R.string.feature_image_viewer_info_orientation, stringResource(label, it.degrees))
        }
    }
}

@Composable
private fun InfoRow(@StringRes label: Int, value: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun exifDate(raw: String): String =
    SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).parse(raw, ParsePosition(0))
        ?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it) }
        ?: raw

private const val EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss"
private const val MILLIS_PER_SECOND = 1000L
