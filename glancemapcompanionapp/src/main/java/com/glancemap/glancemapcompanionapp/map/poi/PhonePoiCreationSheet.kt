package com.glancemap.glancemapcompanionapp.map.poi

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardHeader
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapIconTile
import com.glancemap.glancemapcompanionapp.map.tools.icon
import java.util.Locale

/**
 * Add POI as a map popup card (see docs/architecture/phone-map-popups.md): the shared card shell
 * and header, floating above the toolbar like the prompt card that picks the point on the map.
 * It stays modal, so a tap outside or Back closes it unless a save is running.
 */
@Composable
internal fun PhonePoiCreationSheet(
    state: PhonePoiCreationState,
    coordinateSeed: PhoneMapCoordinate,
    actions: PhonePoiCreationActions,
) {
    var step by rememberSaveable(state.point?.latitude, state.point?.longitude) {
        mutableStateOf(if (state.point == null) PhonePoiCreationStep.LOCATION else PhonePoiCreationStep.REVIEW)
    }
    val dismiss = { if (!state.saving) actions.onDismiss() }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = dismiss)
                .imePadding(),
        ) {
            PhonePoiCreationCard(Modifier.align(Alignment.TopCenter)) {
                PhonePoiCreationHeader(step, state.point, if (state.saving) null else actions.onDismiss)
                when (step) {
                    PhonePoiCreationStep.LOCATION ->
                        PhonePoiLocationChoices(actions) { step = PhonePoiCreationStep.COORDINATES }
                    PhonePoiCreationStep.COORDINATES ->
                        PhonePoiCoordinateForm(
                            seed = state.point ?: coordinateSeed,
                            onBack = { step = PhonePoiCreationStep.LOCATION },
                        ) { point ->
                            actions.onCoordinatesSelected(point)
                            step = PhonePoiCreationStep.REVIEW
                        }
                    PhonePoiCreationStep.REVIEW ->
                        PhonePoiReview(state, actions) { step = PhonePoiCreationStep.LOCATION }
                }
            }
        }
    }
}

/**
 * The map popup shell: a 20 dp rounded floating card, 12 dp from the edges, at most 560 dp wide, below the
 * top map controls where the Add POI prompt that picks the point sits, so the flow keeps one place.
 */
@Composable
private fun PhonePoiCreationCard(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier =
            modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = POI_CREATION_TOP_CLEARANCE, bottom = 12.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                // Taps inside the card must not reach the dismissing backdrop.
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .testTag("poi-creation-sheet"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun PhonePoiCreationHeader(
    step: PhonePoiCreationStep,
    point: PhoneMapCoordinate?,
    onDismiss: (() -> Unit)?,
) {
    // Naming the point: its coordinates on one line replace the separate latitude and longitude chips.
    if (step == PhonePoiCreationStep.REVIEW && point != null) {
        val title = stringResource(R.string.map_poi_add_title)
        PhoneMapCardHeader(Icons.Filled.Place, title, point.poiLabel(), onDismiss, compact = true)
        return
    }
    val (icon, title, subtitle) =
        when (step) {
            PhonePoiCreationStep.LOCATION ->
                Triple(Icons.Filled.AddLocationAlt, R.string.map_poi_add_title, R.string.poi_creation_choose_location)
            PhonePoiCreationStep.COORDINATES ->
                Triple(
                    Icons.Filled.EditLocationAlt,
                    R.string.poi_creation_type_coordinates,
                    R.string.poi_creation_coordinates_hint,
                )
            PhonePoiCreationStep.REVIEW ->
                Triple(Icons.Filled.Place, R.string.map_poi_add_title, R.string.poi_creation_choose_location)
        }
    PhoneMapCardHeader(icon, stringResource(title), stringResource(subtitle), onDismiss, compact = true)
}

private fun PhoneMapCoordinate.poiLabel(): String = "%.5f, %.5f".format(Locale.ROOT, latitude, longitude)

@Composable
private fun PhonePoiLocationChoices(
    actions: PhonePoiCreationActions,
    onCoordinates: () -> Unit,
) {
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) actions.onImportFile(uri)
        }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PhonePoiLocationChoice(
            stringResource(R.string.poi_creation_pick_map),
            stringResource(R.string.poi_creation_pick_map_hint),
            Icons.Filled.Map,
            actions.onPickMap,
        )
        PhonePoiLocationChoice(
            stringResource(R.string.poi_creation_type_coordinates),
            stringResource(R.string.poi_creation_coordinates_hint),
            Icons.Filled.EditLocationAlt,
            onCoordinates,
        )
        PhonePoiLocationChoice(
            stringResource(R.string.poi_creation_from_file),
            stringResource(R.string.poi_creation_from_file_hint),
            Icons.Filled.UploadFile,
        ) { filePicker.launch(arrayOf("*/*")) }
    }
}

/** One way to place the POI: a tonal row with the popup icon tile, a bold title and a hint. */
@Composable
private fun PhonePoiLocationChoice(
    title: String,
    detail: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhoneMapIconTile(
                icon = icon,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                size = CHOICE_TILE_SIZE,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Below the menu, search and compass row, where the map's top cards sit. */
private val POI_CREATION_TOP_CLEARANCE = 72.dp
private const val CHOICE_TILE_SIZE = 40
