package com.glancemap.glancemapwearos.presentation.features.poi

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Attractions
import androidx.compose.material.icons.filled.Castle
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wc
import androidx.compose.ui.graphics.vector.ImageVector
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.data.repository.PoiType
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder

/** How the watch names and draws one of the shared POI folders; its colour is that of [tint]. */
internal data class PoiFolderAppearance(
    @StringRes val label: Int,
    val icon: ImageVector,
    val tint: PoiType,
)

/** By folder id; a file's own categories have none and go by their name. */
internal val poiFolderAppearances: Map<Int, PoiFolderAppearance> =
    mapOf(
        PoiFolder.WATER.id to PoiFolderAppearance(R.string.poi_folder_water, Icons.Default.WaterDrop, PoiType.WATER),
        PoiFolder.HUTS.id to PoiFolderAppearance(R.string.poi_folder_huts, Icons.Default.Home, PoiType.HUT),
        PoiFolder.NATURE.id to PoiFolderAppearance(R.string.poi_folder_nature, Icons.Default.Terrain, PoiType.PEAK),
        PoiFolder.FOOD.id to PoiFolderAppearance(R.string.poi_folder_food, Icons.Default.Restaurant, PoiType.FOOD),
        PoiFolder.TRANSPORT.id to
            PoiFolderAppearance(R.string.poi_folder_transport, Icons.Default.DirectionsBus, PoiType.TRANSPORT),
        PoiFolder.SIGHTS.id to PoiFolderAppearance(R.string.poi_folder_sights, Icons.Default.Castle, PoiType.VIEWPOINT),
        PoiFolder.SPORTS.id to
            PoiFolderAppearance(R.string.poi_folder_sports, Icons.AutoMirrored.Filled.DirectionsRun, PoiType.BIKE),
        PoiFolder.HEALTH.id to PoiFolderAppearance(R.string.poi_folder_health, Icons.Default.Favorite, PoiType.SHOP),
        PoiFolder.OTHER.id to PoiFolderAppearance(R.string.poi_folder_other, Icons.Default.LocationOn, PoiType.GENERIC),
        PoiSubfolder.DRINKING_WATER.id to
            PoiFolderAppearance(R.string.poi_kind_drinking_water, Icons.Default.WaterDrop, PoiType.WATER),
        PoiSubfolder.SPRINGS.id to
            PoiFolderAppearance(R.string.poi_kind_springs, Icons.Default.WaterDrop, PoiType.WATER),
        PoiSubfolder.WELLS_AND_TROUGHS.id to
            PoiFolderAppearance(R.string.poi_kind_wells_and_troughs, Icons.Default.WaterDrop, PoiType.WATER),
        PoiSubfolder.ALPINE_HUTS.id to
            PoiFolderAppearance(R.string.poi_kind_alpine_huts, Icons.Default.Home, PoiType.HUT),
        PoiSubfolder.WILDERNESS_HUTS.id to
            PoiFolderAppearance(R.string.poi_kind_wilderness_huts, Icons.Default.Home, PoiType.HUT),
        PoiSubfolder.SHELTERS.id to PoiFolderAppearance(R.string.poi_kind_shelters, Icons.Default.Home, PoiType.HUT),
        PoiSubfolder.CAMPSITES.id to PoiFolderAppearance(R.string.poi_kind_campsites, Icons.Default.Park, PoiType.CAMP),
        PoiSubfolder.PICNIC_AND_FIRE_PLACES.id to
            PoiFolderAppearance(R.string.poi_kind_picnic_and_fire_places, Icons.Default.Park, PoiType.CAMP),
        PoiSubfolder.HOTELS_AND_RENTALS.id to
            PoiFolderAppearance(R.string.poi_kind_hotels_and_rentals, Icons.Default.LocationCity, PoiType.HUT),
        PoiSubfolder.PEAKS.id to PoiFolderAppearance(R.string.poi_kind_peaks, Icons.Default.Terrain, PoiType.PEAK),
        PoiSubfolder.VIEWPOINTS.id to
            PoiFolderAppearance(R.string.poi_kind_viewpoints, Icons.Default.Visibility, PoiType.VIEWPOINT),
        PoiSubfolder.WATERFALLS_AND_RAPIDS.id to
            PoiFolderAppearance(R.string.poi_kind_waterfalls_and_rapids, Icons.Default.WaterDrop, PoiType.WATER),
        PoiSubfolder.CAVES.id to PoiFolderAppearance(R.string.poi_kind_caves, Icons.Default.Landscape, PoiType.PEAK),
        PoiSubfolder.NATURE_RESERVES.id to
            PoiFolderAppearance(R.string.poi_kind_nature_reserves, Icons.Default.Park, PoiType.CAMP),
        PoiSubfolder.HUNTING_STANDS.id to
            PoiFolderAppearance(R.string.poi_kind_hunting_stands, Icons.Default.Visibility, PoiType.GENERIC),
        PoiSubfolder.RESTAURANTS.id to
            PoiFolderAppearance(R.string.poi_kind_restaurants, Icons.Default.Restaurant, PoiType.FOOD),
        PoiSubfolder.CAFES_AND_BARS.id to
            PoiFolderAppearance(R.string.poi_kind_cafes_and_bars, Icons.Default.Restaurant, PoiType.FOOD),
        PoiSubfolder.GROCERIES.id to
            PoiFolderAppearance(R.string.poi_kind_groceries, Icons.Default.Storefront, PoiType.SHOP),
        PoiSubfolder.OUTDOOR_AND_SPORTS_SHOPS.id to
            PoiFolderAppearance(R.string.poi_kind_outdoor_and_sports_shops, Icons.Default.Storefront, PoiType.SHOP),
        PoiSubfolder.OTHER_SHOPS.id to
            PoiFolderAppearance(R.string.poi_kind_other_shops, Icons.Default.Storefront, PoiType.SHOP),
        PoiSubfolder.PARKING.id to
            PoiFolderAppearance(R.string.poi_kind_parking, Icons.Default.LocalParking, PoiType.PARKING),
        PoiSubfolder.PUBLIC_TRANSPORT.id to
            PoiFolderAppearance(R.string.poi_kind_public_transport, Icons.Default.DirectionsBus, PoiType.TRANSPORT),
        PoiSubfolder.BIKES.id to
            PoiFolderAppearance(R.string.poi_kind_bikes, Icons.AutoMirrored.Filled.DirectionsBike, PoiType.BIKE),
        PoiSubfolder.FUEL_AND_REST_AREAS.id to
            PoiFolderAppearance(R.string.poi_kind_fuel_and_rest_areas, Icons.Default.Storefront, PoiType.TRANSPORT),
        PoiSubfolder.CAR_SERVICES_AND_TAXIS.id to
            PoiFolderAppearance(
                R.string.poi_kind_car_services_and_taxis,
                Icons.Default.DirectionsBus,
                PoiType.TRANSPORT,
            ),
        PoiSubfolder.AIRPORTS_AND_HELIPADS.id to
            PoiFolderAppearance(R.string.poi_kind_airports_and_helipads, Icons.Default.LocationOn, PoiType.TRANSPORT),
        PoiSubfolder.PLACES_OF_WORSHIP.id to
            PoiFolderAppearance(R.string.poi_kind_places_of_worship, Icons.Default.Church, PoiType.VIEWPOINT),
        PoiSubfolder.CASTLES_AND_RUINS.id to
            PoiFolderAppearance(R.string.poi_kind_castles_and_ruins, Icons.Default.Castle, PoiType.VIEWPOINT),
        PoiSubfolder.MONUMENTS_AND_MEMORIALS.id to
            PoiFolderAppearance(
                R.string.poi_kind_monuments_and_memorials,
                Icons.Default.AccountBalance,
                PoiType.VIEWPOINT,
            ),
        PoiSubfolder.MUSEUMS_AND_ART.id to
            PoiFolderAppearance(R.string.poi_kind_museums_and_art, Icons.Default.Palette, PoiType.VIEWPOINT),
        PoiSubfolder.ATTRACTIONS.id to
            PoiFolderAppearance(R.string.poi_kind_attractions, Icons.Default.Attractions, PoiType.VIEWPOINT),
        PoiSubfolder.OLD_SITES_AND_MINES.id to
            PoiFolderAppearance(R.string.poi_kind_old_sites_and_mines, Icons.Default.Landscape, PoiType.VIEWPOINT),
        PoiSubfolder.CROSSES_SHRINES_CEMETERIES.id to
            PoiFolderAppearance(R.string.poi_kind_crosses_shrines_cemeteries, Icons.Default.Church, PoiType.VIEWPOINT),
        PoiSubfolder.FOUNTAINS_AND_MILLS.id to
            PoiFolderAppearance(R.string.poi_kind_fountains_and_mills, Icons.Default.WaterDrop, PoiType.VIEWPOINT),
        PoiSubfolder.CLIMBING.id to
            PoiFolderAppearance(R.string.poi_kind_climbing, Icons.Default.Terrain, PoiType.BIKE),
        PoiSubfolder.SWIMMING.id to
            PoiFolderAppearance(R.string.poi_kind_swimming, Icons.Default.WaterDrop, PoiType.BIKE),
        PoiSubfolder.BOATING_AND_WATER_SPORTS.id to
            PoiFolderAppearance(R.string.poi_kind_boating_and_water_sports, Icons.Default.WaterDrop, PoiType.BIKE),
        PoiSubfolder.FREE_FLYING.id to
            PoiFolderAppearance(R.string.poi_kind_free_flying, Icons.Default.Landscape, PoiType.BIKE),
        PoiSubfolder.SPORTS_GROUNDS.id to
            PoiFolderAppearance(
                R.string.poi_kind_sports_grounds,
                Icons.AutoMirrored.Filled.DirectionsRun,
                PoiType.BIKE,
            ),
        PoiSubfolder.PARKS_AND_PLAYGROUNDS.id to
            PoiFolderAppearance(R.string.poi_kind_parks_and_playgrounds, Icons.Default.Park, PoiType.BIKE),
        PoiSubfolder.GOING_OUT.id to
            PoiFolderAppearance(R.string.poi_kind_going_out, Icons.Default.Attractions, PoiType.BIKE),
        PoiSubfolder.TOILETS.id to PoiFolderAppearance(R.string.poi_kind_toilets, Icons.Default.Wc, PoiType.TOILET),
        PoiSubfolder.PHARMACIES.id to
            PoiFolderAppearance(R.string.poi_kind_pharmacies, Icons.Default.Storefront, PoiType.SHOP),
        PoiSubfolder.DOCTORS_AND_HOSPITALS.id to
            PoiFolderAppearance(R.string.poi_kind_doctors_and_hospitals, Icons.Default.Favorite, PoiType.SHOP),
        PoiSubfolder.EMERGENCY.id to
            PoiFolderAppearance(R.string.poi_kind_emergency, Icons.Default.Favorite, PoiType.FOOD),
        PoiSubfolder.BANKS_AND_ATMS.id to
            PoiFolderAppearance(R.string.poi_kind_banks_and_atms, Icons.Default.AccountBalance, PoiType.SHOP),
        PoiSubfolder.POST_AND_PHONES.id to
            PoiFolderAppearance(R.string.poi_kind_post_and_phones, Icons.Default.Storefront, PoiType.SHOP),
        PoiSubfolder.TOURIST_INFORMATION.id to
            PoiFolderAppearance(R.string.poi_kind_tourist_information, Icons.Default.Info, PoiType.SHOP),
        PoiSubfolder.SCHOOLS_AND_OFFICES.id to
            PoiFolderAppearance(R.string.poi_kind_schools_and_offices, Icons.Default.AccountBalance, PoiType.GENERIC),
        PoiSubfolder.TOWNS_AND_VILLAGES.id to
            PoiFolderAppearance(R.string.poi_kind_towns_and_villages, Icons.Default.LocationCity, PoiType.GENERIC),
        PoiSubfolder.RADIO_MASTS.id to
            PoiFolderAppearance(R.string.poi_kind_radio_masts, Icons.Default.Sensors, PoiType.GENERIC),
        PoiSubfolder.MILITARY_AREAS.id to
            PoiFolderAppearance(R.string.poi_kind_military_areas, Icons.Default.Warning, PoiType.GENERIC),
        PoiSubfolder.OTHER_PLACES.id to
            PoiFolderAppearance(R.string.poi_kind_other_places, Icons.Default.LocationOn, PoiType.GENERIC),
    )
