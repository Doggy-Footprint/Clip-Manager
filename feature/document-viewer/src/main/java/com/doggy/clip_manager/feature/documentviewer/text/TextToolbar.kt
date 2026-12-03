package com.doggy.clip_manager.feature.documentviewer.text

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.feature.documentviewer.R

@Composable
internal fun TextToolbar(sizeSp: Int, onSizeChange: (Int) -> Unit, find: TextFind, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        if (find.open) {
            FindBar(find)
        } else {
            val smaller = stringResource(R.string.feature_document_viewer_text_smaller)
            val larger = stringResource(R.string.feature_document_viewer_text_larger)
            TextButton(
                onClick = { onSizeChange(sizeSp - TEXT_SP_STEP) },
                enabled = sizeSp > MIN_TEXT_SP,
                modifier = Modifier.semantics { contentDescription = smaller },
            ) { Text("A-") }
            TextButton(
                onClick = { onSizeChange(sizeSp + TEXT_SP_STEP) },
                enabled = sizeSp < MAX_TEXT_SP,
                modifier = Modifier.semantics { contentDescription = larger },
            ) { Text("A+") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { find.open = true }) {
                Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.feature_document_viewer_find))
            }
        }
    }
}

@Composable
private fun RowScope.FindBar(find: TextFind) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    val found = find.result.matches.isNotEmpty()
    TextField(
        value = find.query,
        onValueChange = { find.query = it },
        singleLine = true,
        placeholder = { Text(stringResource(R.string.feature_document_viewer_find)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { find.step(1) }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
        modifier = Modifier
            .weight(1f)
            .focusRequester(focus),
    )
    if (find.query.isNotEmpty()) {
        Text(
            text = stringResource(
                if (find.result.truncated) R.string.feature_document_viewer_find_count_more else R.string.feature_document_viewer_find_count,
                find.current + 1,
                find.result.matches.size,
            ),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
    IconButton(onClick = { find.step(-1) }, enabled = found) {
        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.feature_document_viewer_find_previous))
    }
    IconButton(onClick = { find.step(1) }, enabled = found) {
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.feature_document_viewer_find_next))
    }
    IconButton(onClick = find::close) {
        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_document_viewer_find_close))
    }
}
