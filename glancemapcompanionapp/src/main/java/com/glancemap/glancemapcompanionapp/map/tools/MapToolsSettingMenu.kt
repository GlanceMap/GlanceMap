package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

private val MAP_TOOLS_SETTING_MENU_MAX_WIDTH = 280.dp

/**
 * A settings dropdown whose menu opens just below its button, lined up with the button's right
 * edge. Android only moves it above the button when there is no room below.
 */
@Composable
internal fun MapToolsSettingMenuBox(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    button: @Composable () -> Unit,
    menuContent: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    var buttonWidth by remember { mutableStateOf(0.dp) }
    val menuWidth = minOf(buttonWidth, MAP_TOOLS_SETTING_MENU_MAX_WIDTH)
    Box(modifier = Modifier.onSizeChanged { size -> buttonWidth = with(density) { size.width.toDp() } }) {
        button()
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            offset = DpOffset(x = buttonWidth - menuWidth, y = 0.dp),
            modifier = Modifier.width(menuWidth),
            content = menuContent,
        )
    }
}
