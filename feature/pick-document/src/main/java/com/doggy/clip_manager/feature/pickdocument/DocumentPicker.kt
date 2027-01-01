package com.doggy.clip_manager.feature.pickdocument

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val ANY_TYPE = arrayOf("*/*")

private class PickReadableDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).addCategory(Intent.CATEGORY_OPENABLE)
}

@Composable
internal fun rememberDocumentPicker(documents: PickedDocumentViewModel): () -> Unit {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(remember { PickReadableDocument() }) { document ->
        if (document != null) documents.open(document)
    }
    return remember(context, picker) {
        {
            try {
                picker.launch(ANY_TYPE)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, R.string.feature_pick_document_no_picker, Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
internal fun PickedDocument(documents: PickedDocumentViewModel) {
    val picked by documents.picked.collectAsStateWithLifecycle()
    val app = LocalActivity.current
    when (val current = picked) {
        null -> Unit
        is Picked.Checking -> OpeningDialog(onCancel = documents::close)
        is Picked.Readable -> LaunchedEffect(current) {
            app?.startActivity(Intent(Intent.ACTION_VIEW, current.document, app, app::class.java))
            documents.close()
        }
    }
}
