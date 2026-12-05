package com.doggy.clip_manager.core.handoff

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Parcel
import android.webkit.MimeTypeMap
import com.doggy.clip_manager.core.model.ViewerKind

internal data class HandoffFile(val uri: Uri, val mimeType: String)

private val MIME_BY_KIND = mapOf(
    ViewerKind.VIDEO to "video/*",
    ViewerKind.AUDIO to "audio/*",
    ViewerKind.IMAGE to "image/*",
    ViewerKind.PDF to "application/pdf",
    ViewerKind.TEXT to "text/plain",
    ViewerKind.CBZ to "application/vnd.comicbook+zip",
)

internal fun mimeTypeOf(name: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
        ?: MIME_BY_KIND[ViewerKind.of(name)]
        ?: "application/octet-stream"

private fun commonMimeType(types: List<String>): String {
    val families = types.map { it.substringBefore('/') }.distinct()
    return when {
        types.distinct().size == 1 -> types.first()
        families.size == 1 -> "${families.single()}/*"
        else -> "*/*"
    }
}

internal fun shareIntent(files: List<HandoffFile>, title: CharSequence): Intent {
    val uris = files.map { it.uri }
    val target = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    target.type = commonMimeType(files.map { it.mimeType })
    target.clipData = ClipData.newRawUri("", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    target.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(target, title)
}

internal fun openWithIntent(file: HandoffFile, title: CharSequence): Intent {
    val target = Intent(Intent.ACTION_VIEW)
        .setDataAndType(file.uri, file.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(target, title)
}

internal fun Intent.parcelledBytes(): Int {
    val parcel = Parcel.obtain()
    return try {
        writeToParcel(parcel, 0)
        parcel.dataSize()
    } finally {
        parcel.recycle()
    }
}
