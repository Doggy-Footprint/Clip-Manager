package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.dimensionResource
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.extension.SettingsSection

@Composable
fun SettingsScreen(
    sections: List<SettingsSection>,
    modifier: Modifier = Modifier,
    scrollToSectionId: String? = null,
    onScrolledToSection: () -> Unit = {},
) {
    val scrollState = rememberScrollState()
    val sectionOffsets = remember { mutableStateMapOf<String, Int>() }
    val targetOffset = scrollToSectionId?.let { sectionOffsets[it] }
    val targetKnown = scrollToSectionId != null && sections.any { it.id == scrollToSectionId }
    LaunchedEffect(scrollToSectionId, targetOffset, targetKnown) {
        if (scrollToSectionId == null) return@LaunchedEffect
        if (targetOffset != null) {
            scrollState.animateScrollTo(targetOffset)
            onScrolledToSection()
        } else if (!targetKnown) {
            onScrolledToSection()
        }
    }
    Column(
        modifier.verticalScroll(scrollState).padding(dimensionResource(R.dimen.settings_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.settings_section_spacing)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        sections.forEach { section ->
            Column(
                Modifier
                    .onGloballyPositioned { sectionOffsets[section.id] = it.positionInParent().y.toInt() }
                    .widthIn(max = dimensionResource(R.dimen.settings_section_max_width))
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.settings_choice_spacing)),
            ) {
                val title = section.title()
                if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleMedium)
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(
                        Modifier.padding(dimensionResource(R.dimen.settings_card_padding)),
                        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.settings_choice_spacing)),
                    ) { section.Content() }
                }
            }
        }
    }
}
