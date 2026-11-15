package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Details for a named feature tapped on the offline map: what it is and, when known, its elevation. */
@Composable
internal fun BoxScope.phoneOfflineMapFeatureCard(
    feature: PhoneOfflineMapFeature,
    isMetric: Boolean,
    onDismiss: () -> Unit,
    onUseAsCheckpoint: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    PhoneMapPlaceCard(
        title = feature.name,
        modifier = Modifier.padding(top = 60.dp).then(modifier),
        onDismiss = onDismiss,
        eyebrow = stringResource(feature.type.labelResource()),
        subtitle = stringResource(R.string.map_popup_feature_source),
        stats =
            listOfNotNull(
                feature.elevationMeters?.let { elevation ->
                    PhoneMapPopupStat(
                        stringResource(R.string.map_popup_stat_elevation),
                        phoneMapPopupElevation(elevation, isMetric),
                    )
                },
            ),
        primaryAction =
            onUseAsCheckpoint?.let { onUse ->
                PhoneMapPopupAction(stringResource(R.string.hike_add_checkpoint), onUse)
            },
    )
}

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
