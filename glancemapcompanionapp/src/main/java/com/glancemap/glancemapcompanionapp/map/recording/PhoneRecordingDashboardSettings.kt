package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelColumn
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingDropdown

@Composable
internal fun PhoneRecordingDashboardSettings(general: MapToolsGeneralState) {
    val controls = rememberPhoneRecordingSettingsControls(general)
    val context = LocalContext.current
    val preferences = remember(context) { PhoneRecordingDashboardPreferences(context) }
    val revision by PhoneRecordingDashboardChanges.revision.collectAsStateWithLifecycle()
    val pages = remember(controls.profile, revision) { preferences.load(controls.profile) }
    var selectedPage by remember(controls.profile) { mutableIntStateOf(0) }
    val index = selectedPage.coerceIn(pages.indices)
    MapToolPanelColumn {
        MapToolsSettingDropdown(
            text = stringResource(R.string.phone_rec_dashboard_page, index + 1, pages.size),
            options =
                pages.indices.map { page ->
                    page to stringResource(R.string.phone_rec_dashboard_page, page + 1, pages.size)
                },
            onSelect = { page -> selectedPage = page },
        )
        if (pages.size < 5) {
            OutlinedButton(onClick = {
                preferences.save(controls.profile, addPhoneDashboardPage(pages))
                selectedPage = pages.size
            }) { Text(stringResource(R.string.phone_rec_dashboard_add)) }
        }
        if (pages.size > 1) {
            OutlinedButton(onClick = {
                preferences.save(controls.profile, removePhoneDashboardPage(pages, index))
                selectedPage = index.coerceAtMost(pages.size - 2)
            }) { Text(stringResource(R.string.phone_rec_dashboard_delete)) }
        }
        PhoneRecordingDashboardMetrics(controls.profile, pages, index, preferences)
        if (pages[index].size < 4) {
            OutlinedButton(onClick = {
                preferences.save(
                    controls.profile,
                    pages.mapIndexed { i, page ->
                        if (i == index) page + "DISTANCE" else page
                    },
                )
            }) { Text(stringResource(R.string.phone_rec_dashboard_add_metric)) }
        }
    }
}

@Composable
private fun PhoneRecordingDashboardMetrics(
    profile: PhoneActivityProfile,
    pages: List<List<String>>,
    index: Int,
    preferences: PhoneRecordingDashboardPreferences,
) {
    val options =
        PhoneDashboardMetric.entries.filterNot {
            profile == PhoneActivityProfile.BIKE && it == PhoneDashboardMetric.STEPS
        }
    pages[index].forEachIndexed { slot, name ->
        val current = PhoneDashboardMetric.entries.first { it.name == name }
        MapToolsMapSettingPicker(
            label = stringResource(R.string.phone_rec_dashboard_slot, slot + 1),
            selectedLabel = stringResource(current.label),
            options = options.map { it.name to stringResource(it.label) },
            onSelect = { metric ->
                val updated =
                    pages.mapIndexed { pageIndex, page ->
                        if (pageIndex == index) {
                            page.mapIndexed { slotIndex, value ->
                                if (slotIndex == slot) metric else value
                            }
                        } else {
                            page
                        }
                    }
                preferences.save(profile, updated)
            },
        )
    }
}
