package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * A number setting as − / value / +, replacing sliders whose exact value matters, centred with its label and
 * hint. Each tap moves one step, holding − or + repeats faster and faster, and the value can be typed: a valid
 * number in range is saved as it is typed, and leaving the field puts back the saved value. The spec's hint sits
 * under the field, and the allowed range replaces it while the typed text is invalid.
 */
@Composable
internal fun PhoneNumberSetting(
    label: String,
    value: Float,
    spec: PhoneNumberSpec,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf(phoneNumberText(value, spec)) }
    var editing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(value, editing) { if (!editing) text = phoneNumberText(value, spec) }
    val valid = phoneNumberFromText(text, spec) != null
    // A tap on − or + also rewrites a field that still has focus.
    val step: (Int) -> Unit = { steps ->
        val stepped = phoneNumberStepped(phoneNumberFromText(text, spec) ?: value, spec, steps)
        text = phoneNumberText(stepped, spec)
        onChange(stepped)
    }
    val decrease = rememberPhoneHoldRepeat(value > spec.range.start) { steps -> step(-steps) }
    val increase = rememberPhoneHoldRepeat(value < spec.range.endInclusive) { steps -> step(steps) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, textAlign = TextAlign.Center)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            FilledTonalIconButton(onClick = decrease::onClick, interactionSource = decrease.interactionSource) {
                Icon(Icons.Filled.Remove, stringResource(R.string.map_tools_number_decrease, label))
            }
            OutlinedTextField(
                value = text,
                onValueChange = { typed ->
                    text = typed
                    phoneNumberFromText(typed, spec)?.let(onChange)
                },
                modifier =
                    Modifier
                        .width(150.dp)
                        .testTag("number-field:$label")
                        .onFocusChanged { editing = it.isFocused },
                singleLine = true,
                isError = !valid,
                suffix = { Text(spec.unit) },
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = if (spec.decimals > 0) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
            FilledTonalIconButton(onClick = increase::onClick, interactionSource = increase.interactionSource) {
                Icon(Icons.Filled.Add, stringResource(R.string.map_tools_number_increase, label))
            }
        }
        PhoneNumberHint(spec, valid)
    }
}

/** The spec's hint while the typed text is valid, otherwise the allowed range in the error colour. */
@Composable
private fun PhoneNumberHint(
    spec: PhoneNumberSpec,
    valid: Boolean,
) {
    val text =
        if (valid) {
            spec.hint
        } else {
            stringResource(
                R.string.map_tools_number_range,
                phoneNumberText(spec.range.start, spec),
                phoneNumberText(spec.range.endInclusive, spec),
                spec.unit,
            )
        } ?: return
    Text(
        text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
    )
}
