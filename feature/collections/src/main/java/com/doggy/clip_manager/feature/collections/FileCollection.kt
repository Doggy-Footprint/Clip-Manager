package com.doggy.clip_manager.feature.collections

import android.os.Environment
import androidx.annotation.StringRes
import com.doggy.clip_manager.core.model.StoredFileOrder
import com.doggy.clip_manager.core.model.StoredFileQuery
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

internal const val RECENT_LIMIT = 500

private val documentExtensions = ViewerKind.PDF.extensions + setOf(
    "txt", "md", "markdown", "rtf", "csv", "tsv", "html", "htm", "epub",
    "doc", "docx", "xls", "xlsx", "ppt", "pptx", "hwp", "hwpx", "odt", "ods", "odp",
)

internal enum class FileCollection(@StringRes val label: Int, @StringRes val emptyText: Int) {
    RECENT(R.string.feature_collections_recent, R.string.feature_collections_recent_empty),
    COMICS(R.string.feature_collections_comics, R.string.feature_collections_comics_empty),
    DOCUMENTS(R.string.feature_collections_documents, R.string.feature_collections_documents_empty),
    DOWNLOADS(R.string.feature_collections_downloads, R.string.feature_collections_downloads_empty),
    ;

    fun query(root: File): StoredFileQuery {
        val newest = StoredFileQuery(StoredFileOrder.NEWEST)
        return when (this) {
            RECENT -> newest.copy(limit = RECENT_LIMIT)
            COMICS -> newest.copy(extensions = ViewerKind.CBZ.extensions)
            DOCUMENTS -> newest.copy(extensions = documentExtensions)
            DOWNLOADS -> newest.copy(under = File(root, Environment.DIRECTORY_DOWNLOADS))
        }
    }
}
