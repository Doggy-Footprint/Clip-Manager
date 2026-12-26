package com.doggy.clip_manager.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.designsystem.theme.color
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class AppearanceSection @Inject constructor() : SettingsSection {
    override val id = "app.appearance"
    override val order = Int.MIN_VALUE

    @Composable
    override fun title() = stringResource(R.string.settings_public_section_title)

    @Composable
    override fun Content() = AppearanceSettings(hiltViewModel())
}

@Composable
internal fun AppearanceSettings(settings: AppSettingsViewModel) {
    val theme by settings.themeMode.collectAsStateWithLifecycle()
    val background by settings.viewerBackground.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.settings_choice_spacing))) {
        Choices(R.string.settings_theme) {
            ThemeMode.entries.forEach { Choice(it.label(), selected = it == theme, onSelect = { settings.setThemeMode(it) }) }
        }
        Choices(R.string.settings_viewer_background) {
            ViewerBackground.entries.forEach {
                Choice(it.label(), selected = it == background, onSelect = { settings.setViewerBackground(it) }, swatch = it.color())
            }
        }
    }
}

@Composable
private fun Choices(@StringRes title: Int, choices: @Composable () -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.settings_choice_spacing)),
    ) { choices() }
}

@Composable
private fun Choice(@StringRes label: Int, selected: Boolean, onSelect: () -> Unit, swatch: Color? = null) {
    FilterChip(
        selected = selected,
        onClick = onSelect,
        label = { Text(stringResource(label)) },
        leadingIcon = swatch?.let { color -> { Swatch(color) } },
        modifier = Modifier.semantics { role = Role.RadioButton },
    )
}

@Composable
private fun Swatch(color: Color) {
    Box(
        Modifier
            .size(dimensionResource(R.dimen.settings_swatch_size))
            .background(color, CircleShape)
            .border(dimensionResource(R.dimen.settings_swatch_border), MaterialTheme.colorScheme.outline, CircleShape),
    )
}

@StringRes
private fun ThemeMode.label(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun ViewerBackground.label(): Int = when (this) {
    ViewerBackground.DARK_CHARCOAL -> R.string.settings_viewer_background_dark_charcoal
    ViewerBackground.MEDIUM_GRAY -> R.string.settings_viewer_background_medium_gray
    ViewerBackground.WARM_SEPIA -> R.string.settings_viewer_background_warm_sepia
    ViewerBackground.COOL_SLATE -> R.string.settings_viewer_background_cool_slate
    ViewerBackground.SOFT_LIGHT -> R.string.settings_viewer_background_soft_light
    ViewerBackground.PURE_BLACK -> R.string.settings_viewer_background_pure_black
}

@Module
@InstallIn(SingletonComponent::class)
internal interface AppearanceModule {
    @Binds
    @IntoSet
    fun section(section: AppearanceSection): SettingsSection
}
