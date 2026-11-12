package com.glancemap.glancemapcompanionapp.map

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/** Details for a named feature tapped on the offline map: what it is and, when known, its elevation. */
@Composable
internal fun phoneOfflineMapFeatureCard(
    feature: PhoneOfflineMapFeature,
    isMetric: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onUseAsCheckpoint: (() -> Unit)? = null,
) {
    PhoneMapPopupCard(
        modifier = modifier,
        title = feature.name,
        onDismiss = onDismiss,
    ) {
        Text(text = stringResource(feature.type.labelResource()))
        feature.elevationMeters?.let { elevationMeters ->
            Text(
                text =
                    stringResource(
                        if (isMetric) R.string.map_poi_elevation_value else R.string.map_poi_elevation_imperial_value,
                        if (isMetric) elevationMeters else (elevationMeters * METERS_TO_FEET).roundToInt(),
                    ),
            )
        }
        onUseAsCheckpoint?.let { onUse ->
            TextButton(onClick = onUse) { Text(stringResource(R.string.hike_add_checkpoint)) }
        }
    }
}

private const val METERS_TO_FEET = 3.28084

private fun PhoneOfflineMapFeatureType.labelResource(): Int = FEATURE_TYPE_LABELS.getValue(this)

private val FEATURE_TYPE_LABELS: Map<PhoneOfflineMapFeatureType, Int> =
    mapOf(
        PhoneOfflineMapFeatureType.PEAK to R.string.map_feature_type_peak,
        PhoneOfflineMapFeatureType.PASS to R.string.map_feature_type_pass,
        PhoneOfflineMapFeatureType.SPRING to R.string.map_feature_type_spring,
        PhoneOfflineMapFeatureType.DRINKING_WATER to R.string.map_feature_type_drinking_water,
        PhoneOfflineMapFeatureType.WATERFALL to R.string.map_feature_type_waterfall,
        PhoneOfflineMapFeatureType.LAKE to R.string.map_feature_type_lake,
        PhoneOfflineMapFeatureType.RIVER to R.string.map_feature_type_river,
        PhoneOfflineMapFeatureType.STREAM to R.string.map_feature_type_stream,
        PhoneOfflineMapFeatureType.GLACIER to R.string.map_feature_type_glacier,
        PhoneOfflineMapFeatureType.FOREST to R.string.map_feature_type_forest,
        PhoneOfflineMapFeatureType.HUT to R.string.map_feature_type_hut,
        PhoneOfflineMapFeatureType.SHELTER to R.string.map_feature_type_shelter,
        PhoneOfflineMapFeatureType.CAMP to R.string.map_feature_type_camp,
        PhoneOfflineMapFeatureType.VIEWPOINT to R.string.map_feature_type_viewpoint,
        PhoneOfflineMapFeatureType.PLACE to R.string.map_feature_type_place,
        PhoneOfflineMapFeatureType.TRAIL to R.string.map_feature_type_trail,
        PhoneOfflineMapFeatureType.TRACK to R.string.map_feature_type_track,
        PhoneOfflineMapFeatureType.ROAD to R.string.map_feature_type_road,
        PhoneOfflineMapFeatureType.OTHER to R.string.map_feature_type_other,
    )
