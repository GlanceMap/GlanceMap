@file:Suppress("MatchingDeclarationName") // The action contract belongs beside the feature card.

package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPopupElevation
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import com.glancemap.glancemapcompanionapp.map.tools.icon

internal data class OfflineFeatureActions(
    val onUseAsCheckpoint: (() -> Unit)? = null,
    val onNavigate: (() -> Unit)? = null,
    val onSavePoi: (() -> Unit)? = null,
)

/**
 * The Navigate and Save shortcuts shared by place cards (tapped map features and search
 * results): Navigate routes there from your location, Save opens POI creation at that spot.
 */
@Composable
internal fun phoneMapPlaceShortcuts(
    onNavigate: (() -> Unit)?,
    onSave: (() -> Unit)?,
): List<PhoneMapPopupAction> =
    listOfNotNull(
        onNavigate?.let { action ->
            PhoneMapPopupAction(
                label = stringResource(R.string.map_popup_action_navigate),
                onClick = action,
                icon = Icons.Filled.Navigation,
                contentDescription = stringResource(R.string.offline_feature_navigate),
            )
        },
        onSave?.let { action ->
            PhoneMapPopupAction(
                label = stringResource(R.string.map_popup_action_save),
                onClick = action,
                icon = Icons.Filled.BookmarkAdd,
                contentDescription = stringResource(R.string.offline_feature_save_poi),
            )
        },
    )

/** Details for a feature tapped on the offline map: what it is and, when known, its elevation and numbers. */
@Composable
internal fun BoxScope.PhoneOfflineMapFeatureCard(
    feature: PhoneOfflineMapFeature,
    isMetric: Boolean,
    onDismiss: () -> Unit,
    actions: OfflineFeatureActions = OfflineFeatureActions(),
    modifier: Modifier = Modifier,
) {
    PhoneMapPlaceCard(
        title = feature.name,
        modifier = modifier,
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
                feature.roadNumber?.let { number ->
                    PhoneMapPopupStat(stringResource(R.string.map_popup_stat_road_number), number)
                },
                feature.houseNumber?.let { number ->
                    PhoneMapPopupStat(stringResource(R.string.map_popup_stat_house_number), number)
                },
            ),
        actions = phoneMapPlaceShortcuts(onNavigate = actions.onNavigate, onSave = actions.onSavePoi),
        primaryAction =
            actions.onUseAsCheckpoint?.let { onUse ->
                PhoneMapPopupAction(
                    label = stringResource(R.string.map_popup_action_checkpoint),
                    onClick = onUse,
                    icon = Icons.Filled.Flag,
                    contentDescription = stringResource(R.string.hike_add_checkpoint),
                )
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
        PhoneOfflineMapFeatureType.HOUSE to R.string.map_feature_type_house,
        PhoneOfflineMapFeatureType.OTHER to R.string.map_feature_type_other,
    )
