package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeBestStartPreferences
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeBestStartSettingsPage
import com.glancemap.glancemapcompanionapp.hike.phoneHikeBestStartSummary
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingsSection

/** The Activity panel's settings: the guidance page, its Advanced folder and the Best start folder. */
@Composable
internal fun PhoneHikeSettingsPages(
    section: MapToolFeatureSettingsSection,
    onOpenSection: (MapToolFeatureSettingsSection) -> Unit,
) {
    if (section == MapToolFeatureSettingsSection.HIKE_BEST_START) {
        PhoneHikeBestStartSettingsPage()
        return
    }
    PhoneHikeSettingsPanel(
        advanced = section == MapToolFeatureSettingsSection.GUIDANCE_ADVANCED,
        onOpenBestStart = { onOpenSection(MapToolFeatureSettingsSection.HIKE_BEST_START) },
        onOpenAdvanced = { onOpenSection(MapToolFeatureSettingsSection.GUIDANCE_ADVANCED) },
    )
}

/** The folders at the end of the guidance page: Best start where it applies, then Advanced. */
@Composable
internal fun PhoneHikeSettingsLinks(
    onOpenBestStart: (() -> Unit)?,
    onOpenAdvanced: () -> Unit,
) {
    if (onOpenBestStart != null) {
        val context = LocalContext.current
        // Read on each visit, so the summary shows what the dialog's Preferences changed.
        val settings = remember(context) { PhoneHikeBestStartPreferences(context).load() }
        MapToolsSettingsSection(
            title = stringResource(R.string.hike_best_start_settings_title),
            summary = phoneHikeBestStartSummary(settings),
            onClick = onOpenBestStart,
        )
    }
    MapToolsSettingsSection(
        title = stringResource(R.string.phone_settings_advanced),
        summary = stringResource(R.string.phone_guidance_advanced_summary),
        onClick = onOpenAdvanced,
    )
}
