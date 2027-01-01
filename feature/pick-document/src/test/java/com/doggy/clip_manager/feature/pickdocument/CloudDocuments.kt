package com.doggy.clip_manager.feature.pickdocument

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Robolectric
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

private const val AUTHORITY = "com.doggy.clip_manager.feature.pickdocument.cloud"

internal class CloudDocuments : ContentProvider() {
    private var name: String? = null
    private var type = ""
    val opened = CopyOnWriteArrayList<CancellationSignal?>()
    var beforeOpening: () -> Unit = {}

    fun hold(name: String?, type: String): Uri {
        this.name = name
        this.type = type
        return Uri.parse("content://$AUTHORITY/document/picked")
    }

    override fun onCreate() = true

    override fun getType(uri: Uri) = type

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(name)) }

    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?, signal: CancellationSignal?): AssetFileDescriptor {
        opened += signal
        beforeOpening()
        val file = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "picked").apply { writeText("content") }
        return AssetFileDescriptor(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        fun install(): CloudDocuments = Robolectric.buildContentProvider(CloudDocuments::class.java).create(AUTHORITY).get()
    }
}
