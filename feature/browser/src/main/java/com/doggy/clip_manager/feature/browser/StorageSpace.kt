package com.doggy.clip_manager.feature.browser

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File

data class StorageSpace(val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = totalBytes - freeBytes
    val usedFraction: Float get() = usedBytes.toFloat() / totalBytes
}

internal fun spaceOf(root: File): StorageSpace? {
    val total = root.totalSpace
    return if (total > 0L) StorageSpace(total, root.usableSpace.coerceIn(0L, total)) else null
}

@Composable
internal fun StorageSpaces(volumes: List<StorageVolume>, spaces: Map<File, StorageSpace>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
            .padding(dimensionResource(R.dimen.feature_browser_space_card_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_space_spacing)),
    ) {
        volumes.forEach { VolumeSpace(it, spaces[it.root]) }
    }
}

@Composable
private fun VolumeSpace(volume: StorageVolume, space: StorageSpace?) {
    val context = LocalContext.current
    val text = space?.let {
        stringResource(
            R.string.feature_browser_space,
            volume.label,
            Formatter.formatShortFileSize(context, it.usedBytes),
            Formatter.formatShortFileSize(context, it.freeBytes),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_space_bar_gap))) {
        Text(text.orEmpty(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(
            progress = { space?.usedFraction ?: 0f },
            modifier = Modifier.fillMaxWidth().height(dimensionResource(R.dimen.feature_browser_space_bar_height)).clearAndSetSemantics {},
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
        )
    }
}
