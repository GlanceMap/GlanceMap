package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStatChips
import java.util.Locale

@Composable
internal fun PhonePoiCoordinateForm(
    seed: PhoneMapCoordinate,
    onBack: () -> Unit,
    onSelected: (PhoneMapCoordinate) -> Unit,
) {
    var latitude by rememberSaveable { mutableStateOf(seed.latitude.toString()) }
    var longitude by rememberSaveable { mutableStateOf(seed.longitude.toString()) }
    val point = parsePhonePoiCoordinate(latitude, longitude)
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val submit: () -> Unit = {
        point?.let {
            focus.clearFocus()
            keyboard?.hide()
            onSelected(it)
        }
    }
    PhonePoiCoordinateField(latitude, { latitude = it }, true, { focus.moveFocus(FocusDirection.Down) })
    PhonePoiCoordinateField(longitude, { longitude = it }, false, submit)
    PhonePoiCreationButtons(
        primary = {
            Button(onClick = submit, enabled = point != null, modifier = it.testTag("poi-use-coordinates")) {
                Text(stringResource(R.string.poi_creation_use_location))
            }
        },
        secondary = {
            OutlinedButton(onClick = onBack, modifier = it) { Text(stringResource(R.string.common_action_back)) }
        },
    )
}

@Composable
private fun PhonePoiCoordinateField(
    value: String,
    onChange: (String) -> Unit,
    latitude: Boolean,
    onIme: () -> Unit,
) {
    val valid = parsePhonePoiAxis(value, latitude) != null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = {
            Text(
                stringResource(if (latitude) R.string.map_route_tools_latitude else R.string.map_route_tools_longitude),
            )
        },
        supportingText = {
            Text(
                stringResource(
                    if (latitude) R.string.poi_creation_latitude_range else R.string.poi_creation_longitude_range,
                ),
            )
        },
        modifier = Modifier.fillMaxWidth().testTag(if (latitude) "poi-latitude" else "poi-longitude"),
        singleLine = true,
        isError = value.isNotBlank() && !valid,
        // A text keyboard keeps minus signs available for southern and western coordinates.
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                autoCorrectEnabled = false,
                imeAction = if (latitude) ImeAction.Next else ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onNext = { onIme() }, onDone = { onIme() }),
    )
}

@Composable
internal fun PhonePoiReview(
    state: PhonePoiCreationState,
    actions: PhonePoiCreationActions,
    onChangeLocation: () -> Unit,
) {
    val point = state.point ?: return
    val latitude = stringResource(R.string.map_route_tools_latitude)
    val longitude = stringResource(R.string.map_route_tools_longitude)
    PhoneMapPopupStatChips(
        listOf(
            PhoneMapPopupStat(latitude, "%.5f".format(Locale.ROOT, point.latitude)),
            PhoneMapPopupStat(longitude, "%.5f".format(Locale.ROOT, point.longitude)),
        ),
    )
    OutlinedTextField(
        value = state.name,
        onValueChange = actions.onNameChanged,
        label = { Text(stringResource(R.string.map_poi_name_hint)) },
        supportingText = { Text(stringResource(R.string.poi_creation_name_hint)) },
        modifier = Modifier.fillMaxWidth().testTag("poi-name"),
        singleLine = true,
        enabled = !state.saving,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (!state.saving) actions.onSave() }),
    )
    if (state.saveFailed) {
        Text(stringResource(R.string.map_poi_save_failed), color = MaterialTheme.colorScheme.error)
    }
    PhonePoiCreationButtons(
        primary = {
            Button(onClick = actions.onSave, enabled = !state.saving, modifier = it.testTag("poi-save")) {
                if (state.saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (state.saving) R.string.map_poi_saving else R.string.map_poi_save))
            }
        },
        secondary = {
            OutlinedButton(onClick = onChangeLocation, enabled = !state.saving, modifier = it) {
                Text(stringResource(R.string.map_poi_change_location))
            }
        },
    )
}

/** The map popups' action row: a filled primary and an outlined secondary, side by side. */
@Composable
private fun PhonePoiCreationButtons(
    primary: @Composable (Modifier) -> Unit,
    secondary: @Composable (Modifier) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        primary(Modifier.weight(1f).height(44.dp))
        secondary(Modifier.weight(1f).height(44.dp))
    }
}
