package com.doggy.clip_manager.feature.network.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.doggy.clip_manager.core.data.operation.UserFacingException
import com.doggy.clip_manager.feature.network.RemoteClient
import com.doggy.clip_manager.feature.network.RemoteClients
import com.doggy.clip_manager.feature.network.RemoteEntry
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import com.doggy.clip_manager.feature.network.message
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.FileNotFoundException
import java.io.IOException

private const val READ_ONLY = "r"

private val allColumns = arrayOf(
    OpenableColumns.DISPLAY_NAME,
    OpenableColumns.SIZE,
    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    DocumentsContract.Document.COLUMN_FLAGS,
)

private val columnsOnlyTheServerKnows = setOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface RemoteFileProviderEntryPoint {
    fun clients(): RemoteClients
}

internal class RemoteFileProvider : ContentProvider() {
    internal var clientsIn: (Context) -> RemoteClients = { context ->
        EntryPointAccessors.fromApplication(context, RemoteFileProviderEntryPoint::class.java).clients()
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? = RemoteAddress.of(uri)?.let { address ->
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(address.path.name.substringAfterLast('.', "").lowercase())
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val address = RemoteAddress.of(uri) ?: return null
        val columns = (projection ?: allColumns).filter { it in allColumns }.toTypedArray()
        val entry = if (columns.any { it in columnsOnlyTheServerKnows }) factsOf(address) ?: return null else null
        return MatrixCursor(columns, 1).apply { addRow(columns.map { valueOf(it, address, entry) }) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != READ_ONLY) throw FileNotFoundException("read only")
        val address = RemoteAddress.of(uri) ?: throw FileNotFoundException("no such file")
        val context = checkNotNull(context)
        return try {
            descriptorOf(context, BlockReader(clientOf(address).open(address.path)))
        } catch (e: RemoteException) {
            val reason = context.getString(e.failure.message)
            throw if (Binder.getCallingUid() == Process.myUid()) UserFacingException(reason) else FileNotFoundException(reason)
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("read only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("read only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw SecurityException("read only")

    private fun clientOf(address: RemoteAddress): RemoteClient =
        clientsIn(checkNotNull(context).applicationContext).alreadyTapped(address.serverId) ?: throw RemoteException(RemoteFailure.NOT_TAPPED)

    private fun factsOf(address: RemoteAddress): RemoteEntry? = try {
        clientOf(address).entry(address.path)
    } catch (e: IOException) {
        null
    }

    private fun valueOf(column: String, address: RemoteAddress, entry: RemoteEntry?): Any? = when (column) {
        OpenableColumns.DISPLAY_NAME -> address.path.name
        OpenableColumns.SIZE -> entry?.sizeBytes
        DocumentsContract.Document.COLUMN_LAST_MODIFIED -> entry?.modifiedMillis
        else -> 0
    }
}
