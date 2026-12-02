package com.doggy.clip_manager.feature.documentviewer.text

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doggy.clip_manager.feature.documentviewer.R
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

private const val FIND_DEBOUNCE_MILLIS = 250L

@Composable
internal fun TextViewer(file: File, encoding: TextEncoding, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val document = remember(file, encoding) { TextDocument(file, encoding, scope) }
    val context = LocalContext.current
    val sizePreference = remember(context) { TextSizePreference(context) }
    var sizeSp by remember { mutableIntStateOf(sizePreference.sizeSp) }
    val find = remember(document) { TextFind() }
    val list = rememberLazyListState()
    LaunchedEffect(document) { document.indexAll() }
    LaunchedEffect(document, find) {
        snapshotFlow { find.query to document.index.complete }.collectLatest { (query, _) ->
            if (query.isEmpty()) {
                find.show(TextMatches.NONE, fromLine = 0)
            } else {
                delay(FIND_DEBOUNCE_MILLIS)
                find.show(document.search(query), fromLine = list.firstVisibleItemIndex)
            }
        }
    }
    LaunchedEffect(find, list) {
        snapshotFlow { find.currentMatch }.filterNotNull().collect { list.reveal(it.line) }
    }
    BackHandler(enabled = find.open, onBack = find::close)
    Column(modifier.fillMaxSize()) {
        TextToolbar(
            sizeSp = sizeSp,
            onSizeChange = { size ->
                sizeSp = size
                sizePreference.sizeSp = size
            },
            find = find,
        )
        HorizontalDivider()
        if (document.unreadable) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Text(stringResource(R.string.feature_document_viewer_text_failed), modifier = Modifier.align(Alignment.Center))
            }
        } else {
            val style = MaterialTheme.typography.bodyMedium.copy(fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.45f).sp)
            val highlight = Highlight(
                match = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer),
                current = SpanStyle(background = MaterialTheme.colorScheme.tertiary, color = MaterialTheme.colorScheme.onTertiary),
            )
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                items(count = document.index.lineCount) { line ->
                    val block = document.index.blockOf(line)
                    DisposableEffect(document, block) {
                        document.retain(block)
                        onDispose { document.release(block) }
                    }
                    TextLine(
                        text = document.line(line).orEmpty(),
                        matches = find.result.matches.onLine(line),
                        current = find.currentMatch,
                        style = style,
                        highlight = highlight,
                    )
                }
            }
        }
    }
}

private data class Highlight(val match: SpanStyle, val current: SpanStyle)

@Composable
private fun TextLine(text: String, matches: List<TextMatch>, current: TextMatch?, style: TextStyle, highlight: Highlight) {
    val annotated = remember(text, matches, current, highlight) {
        buildAnnotatedString {
            append(text)
            matches.forEach { match ->
                addStyle(
                    style = if (match == current) highlight.current else highlight.match,
                    start = match.start.coerceAtMost(text.length),
                    end = match.end.coerceAtMost(text.length),
                )
            }
        }
    }
    Text(text = annotated, style = style, modifier = Modifier.fillMaxWidth())
}

private suspend fun LazyListState.reveal(line: Int) {
    val layout = layoutInfo
    val shown = layout.visibleItemsInfo.any {
        it.index == line && it.offset >= layout.viewportStartOffset && it.offset + it.size <= layout.viewportEndOffset
    }
    if (!shown) {
        scrollToItem(line)
        scrollBy(-layout.viewportSize.height / 3f)
    }
}
