package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import java.io.File

internal sealed interface Place {
    data class Folder(val dir: File) : Place

    data class InArchive(val path: String) : Place
}

internal data class Crumb(val label: String, val place: Place)

internal fun BrowserUiState.Success.crumbs(internalLabel: String): List<Crumb> {
    val folders = currentDir.relativeToOrNull(volumeRoot)?.invariantSeparatorsPath.orEmpty()
        .split('/')
        .filter { it.isNotEmpty() }
        .runningFold(volumeRoot) { parent, name -> File(parent, name) }
    val local = if (archive?.received == true) {
        emptyList()
    } else {
        folders.mapIndexed { index, dir -> Crumb(if (index == 0) rootLabel(internalLabel) else dir.name, Place.Folder(dir)) }
    }
    val inside = archive?.let { location ->
        val paths = location.path.split('/').filter { it.isNotEmpty() }.runningReduce { parent, name -> "$parent/$name" }
        listOf(Crumb(location.source.name, Place.InArchive(""))) + paths.map { Crumb(it.substringAfterLast('/'), Place.InArchive(it)) }
    }
    return local + inside.orEmpty()
}

@Composable
internal fun Breadcrumbs(crumbs: List<Crumb>, onCrumbClick: (Place) -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll) { snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = dimensionResource(R.dimen.feature_browser_crumbs_padding)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, crumb ->
            if (index > 0) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(dimensionResource(R.dimen.feature_browser_crumb_separator_size)),
                )
            }
            Text(
                crumb.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (index == crumbs.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button) { onCrumbClick(crumb.place) }
                    .padding(
                        horizontal = dimensionResource(R.dimen.feature_browser_crumb_padding_horizontal),
                        vertical = dimensionResource(R.dimen.feature_browser_crumb_padding_vertical),
                    ),
            )
        }
    }
}
