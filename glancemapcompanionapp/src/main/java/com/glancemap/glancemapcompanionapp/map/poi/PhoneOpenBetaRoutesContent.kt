package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

@Composable
internal fun PhoneOpenBetaRoutesContent(
    routes: List<String>,
    website: String?,
) {
    var showRoutes by remember(routes, website) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Column {
        Text(stringResource(R.string.openbeta_access_hint))
        TextButton(onClick = { showRoutes = true }) {
            Text(stringResource(R.string.openbeta_show_routes, routes.size))
        }
        TextButton(
            onClick = {
                val url = website?.takeIf { it.startsWith("https://openbeta.io/area/") } ?: "https://openbeta.io/"
                uriHandler.openUri(url)
            },
        ) {
            Text(stringResource(R.string.openbeta_credit))
        }
    }
    if (showRoutes) {
        AlertDialog(
            onDismissRequest = { showRoutes = false },
            title = { Text(stringResource(R.string.openbeta_routes_title)) },
            text = {
                if (routes.isEmpty()) {
                    Text(stringResource(R.string.openbeta_no_routes))
                } else {
                    LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(routes) { route -> Text(route) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRoutes = false }) { Text(stringResource(android.R.string.ok)) }
            },
        )
    }
}
