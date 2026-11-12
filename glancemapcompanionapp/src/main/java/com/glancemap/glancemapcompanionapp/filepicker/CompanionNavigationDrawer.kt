package com.glancemap.glancemapcompanionapp.filepicker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocationDisabled
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.launch

@Composable
internal fun companionNavigationDrawer(
    drawerState: DrawerState,
    state: CompanionMenuState,
    actions: CompanionMenuActions,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val menuWidth = maxWidth / 2
        ModalNavigationDrawer(
            drawerState = drawerState,
            // A map pan should never open the menu; swipe-to-dismiss remains available.
            gesturesEnabled = drawerState.isOpen,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(menuWidth)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.menu_title),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        IconButton(onClick = actions.onQuickGuide) {
                            Icon(
                                Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = stringResource(R.string.common_quick_guide_content_description),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    ) {
                        companionWatchMenu(state, actions)
                        companionMenuSections.forEach { section ->
                            companionDrawerSectionLabel(stringResource(section.titleResource))
                            section.areas.forEach { area -> companionMenuItem(area, state, actions) }
                        }
                        companionDrawerSectionLabel(stringResource(R.string.menu_section_map))
                        // The stored preference is "GPS off"; the switch reads positively, so it is inverted here.
                        companionDrawerRow(
                            label = stringResource(R.string.map_phone_gps),
                            icon = if (state.mapGpsOff) Icons.Filled.LocationDisabled else Icons.Filled.MyLocation,
                            action = DrawerRowAction.Toggle(!state.mapGpsOff) { on -> actions.onMapGpsOffChanged(!on) },
                            modifier = Modifier.testTag("map_phone_gps"),
                        )
                    }
                    HorizontalDivider()
                    companionMenuFooter(state.debugCaptureActive, actions)
                }
            },
            content = content,
        )
        // Register in this subcomposition after the map so Back dismisses the menu first.
        BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    }
}

@Composable
private fun companionMenuItem(
    area: CompanionHomeArea,
    state: CompanionMenuState,
    actions: CompanionMenuActions,
) {
    companionDrawerRow(
        label = stringResource(area.titleResource),
        icon = area.icon,
        action = DrawerRowAction.Navigate(state.activeArea == area) { actions.onNavigate(area) },
    )
}

@Composable
private fun companionMenuFooter(
    debugCaptureActive: Boolean,
    actions: CompanionMenuActions,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        companionDrawerFooterItem(
            icon = Icons.Filled.Settings,
            label = stringResource(R.string.map_tool_settings_title),
            description = stringResource(R.string.map_tool_settings_title),
            onClick = { actions.onNavigate(CompanionHomeArea.SETTINGS) },
        )
        companionDrawerFooterItem(
            icon = Icons.Filled.BugReport,
            label = stringResource(R.string.menu_footer_debug),
            description =
                stringResource(
                    if (debugCaptureActive) {
                        R.string.home_debug_capture_stop_content_description
                    } else {
                        R.string.home_debug_capture_start_content_description
                    },
                ),
            onClick = actions.onDebug,
            tint = MaterialTheme.colorScheme.run { if (debugCaptureActive) error else onSurfaceVariant },
        )
        companionDrawerFooterItem(
            icon = Icons.Filled.AutoAwesome,
            label = stringResource(R.string.whats_new_title),
            description = stringResource(R.string.whats_new_open_content_description),
            onClick = actions.onWhatsNew,
        )
        companionDrawerFooterItem(
            icon = Icons.Filled.Gavel,
            label = stringResource(R.string.menu_footer_legal),
            description = stringResource(R.string.settings_credits_legal_title),
            onClick = actions.onCreditsLegal,
        )
    }
}
