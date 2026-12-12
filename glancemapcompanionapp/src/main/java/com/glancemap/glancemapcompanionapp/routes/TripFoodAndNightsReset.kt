package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupDialog

/**
 * The day after the trip menu's "Reset food and nights": its meals and its night (type, booking and place name)
 * are cleared. Start time, breaks, notes, the done mark, a day off, the stop on the GPX and the weather place
 * stay. A night flagged for review has no stay left to review, so the flag goes too.
 */
internal fun TripPlanDay.foodAndNightsReset(): TripPlanDayUpdate =
    toUpdate().copy(
        breakfast = null,
        lunch = null,
        dinner = null,
        overnight = null,
        overnightType = null,
        booking = null,
        reviewedStop = true,
    )

/** Days with a meal or a night to clear; the others are left alone so they are not written again. */
internal fun List<TripPlanDay>.withFoodOrNight(): List<TripPlanDay> =
    filter { day ->
        listOf(day.breakfast, day.lunch, day.dinner, day.overnightType, day.booking).any { it != null } ||
            !day.overnight.isNullOrBlank() ||
            day.stopReviewRequired
    }

/** Clears every day through the same day edit as the day sheet, so the Library files follow as usual. */
internal fun resetTripFoodAndNights(
    days: List<TripPlanDay>,
    onChangeDay: (String, (TripPlanDay) -> TripPlanDayUpdate) -> Unit,
) {
    days.withFoodOrNight().forEach { day -> onChangeDay(day.id, TripPlanDay::foodAndNightsReset) }
}

@Composable
internal fun TripResetFoodAndNightsDialog(
    onDismiss: () -> Unit,
    onReset: () -> Unit,
) {
    PhoneMapPopupDialog(
        title = stringResource(R.string.trip_reset_food_nights_title),
        onDismiss = onDismiss,
        text = { Text(stringResource(R.string.trip_reset_food_nights_message)) },
        confirmButton = {
            TextButton(onClick = onReset, modifier = Modifier.testTag("trip-reset-food-nights-confirm")) {
                Text(
                    stringResource(R.string.trip_reset_food_nights_confirm),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}
