package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupDialog
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker

@Composable
internal fun OfflineThemeSelector(
    config: PhoneOfflineThemeConfig,
    onDismiss: () -> Unit,
    onChange: (PhoneOfflineThemeConfig) -> Unit,
    onCatalogChanged: () -> Unit,
) {
    val themeResources = LocalResources.current
    val catalogRevision by PhoneCustomThemes.changes.collectAsStateWithLifecycle()
    val themeOptions = remember(catalogRevision) { PhoneOfflineThemeCatalog.themes }
    val selectedTheme = PhoneOfflineThemeCatalog.themeFor(config.themeId)
    PhoneMapPopupDialog(
        title = stringResource(R.string.map_theme_selector_title),
        onDismiss = onDismiss,
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MapToolsMapSettingPicker(
                    label = stringResource(R.string.map_theme_selector_theme_label),
                    selectedLabel = selectedTheme.label,
                    options = themeOptions.map { theme -> theme.id to theme.label },
                    onSelect = { themeId -> onChange(PhoneOfflineThemeCatalog.resolve(themeId, styleId = null)) },
                )
                MapToolsMapSettingPicker(
                    label = stringResource(R.string.map_theme_selector_style_label),
                    selectedLabel =
                        selectedTheme.styles
                            .firstOrNull { style -> style.id == config.styleId }
                            ?.localizedLabel(themeResources::getString)
                            ?: themeResources.getString(R.string.map_theme_overlay_default),
                    options =
                        selectedTheme.styles.map { style ->
                            style.id to
                                style.localizedLabel(themeResources::getString)
                        },
                    onSelect = { styleId -> onChange(PhoneOfflineThemeCatalog.resolve(config.themeId, styleId)) },
                )
                PhoneOfflineThemeOverlayControls(config, "base") { onChange(it) }
                PhoneCustomThemeControls(
                    onImported = { themeId -> onChange(PhoneOfflineThemeCatalog.resolve(themeId, null)) },
                    onChanged = onCatalogChanged,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) }
        },
    )
}
