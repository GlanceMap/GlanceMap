package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.removePhoneDashboardPage
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingDropdown

/**
 * Guidance's dashboard pages. Hike | Bike only picks which activity's pages are edited, starting on the one of the
 * route guidance follows now.
 */
@Composable
internal fun PhoneGuidanceDashboardSettings() {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGuidanceDashboardPreferences(context) }
    var profile by rememberSaveable { mutableStateOf(PhoneGuidanceSessionStore.state.value.activityProfile) }
    val revision by PhoneGuidanceDashboardChanges.revision.collectAsStateWithLifecycle()
    val pages = remember(profile, revision) { preferences.load(profile) }
    var selectedPage by remember(profile) { mutableIntStateOf(0) }
    val index = selectedPage.coerceIn(pages.indices)
    PhoneActivityProfileSwitch(profile, tagPrefix = "guidance-dashboard", onSelect = { profile = it })
    MapToolsSettingDropdown(
        text = stringResource(R.string.phone_guidance_dashboard_page, index + 1, pages.size),
        options =
            pages.indices.map { page ->
                page to stringResource(R.string.phone_guidance_dashboard_page, page + 1, pages.size)
            },
        onSelect = { page -> selectedPage = page },
    )
    if (pages.size < 5) {
        OutlinedButton(onClick = {
            preferences.save(profile, addGuidanceDashboardPage(pages))
            selectedPage = pages.size
        }) { Text(stringResource(R.string.phone_guidance_dashboard_add)) }
    }
    if (pages.size > 1) {
        OutlinedButton(onClick = {
            preferences.save(profile, removePhoneDashboardPage(pages, index))
            selectedPage = index.coerceAtMost(pages.size - 2)
        }) { Text(stringResource(R.string.phone_guidance_dashboard_delete)) }
    }
    pages[index].forEachIndexed { slot, name ->
        val current = PhoneGuidanceMetric.entries.first { it.name == name }
        MapToolsMapSettingPicker(
            label = stringResource(R.string.phone_guidance_dashboard_slot, slot + 1),
            selectedLabel = stringResource(current.label),
            options = PhoneGuidanceMetric.entries.map { it.name to stringResource(it.label) },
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
    if (pages[index].size < 4) {
        OutlinedButton(onClick = {
            preferences.save(profile, pages.mapIndexed { i, page -> if (i == index) page + "REMAINING" else page })
        }) { Text(stringResource(R.string.phone_rec_dashboard_add_metric)) }
    }
}
