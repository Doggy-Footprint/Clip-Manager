package com.doggy.clip_manager.feature.documentviewer.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.feature.documentviewer.R
import java.io.File

@Composable
internal fun TextViewer(file: File, encoding: TextEncoding, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val document = remember(file, encoding) { TextDocument(file, encoding, scope) }
    LaunchedEffect(document) { document.indexAll() }
    if (document.unreadable) {
        Box(modifier.fillMaxSize()) {
            Text(stringResource(R.string.feature_document_viewer_text_failed), modifier = Modifier.align(Alignment.Center))
        }
        return
    }
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        items(count = document.index.lineCount) { line ->
            val block = document.index.blockOf(line)
            LaunchedEffect(document, block) { document.request(block) }
            Text(
                text = document.line(line).orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
