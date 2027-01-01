package com.glancemap.glancemapcompanionapp.map.poi

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder

/** How the phone names and draws one of the shared POI folders. */
internal data class PhoneMapPoiFolderAppearance(
    @StringRes val label: Int,
    val icon: PhoneMapPoiIcon,
)

/** By folder id; a file's own categories have none and go by their name. */
internal val phoneMapPoiFolderAppearances: Map<Int, PhoneMapPoiFolderAppearance> =
    mapOf(
        PoiFolder.WATER.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_water, PhoneMapPoiIcon.WATER),
        PoiFolder.HUTS.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_huts, PhoneMapPoiIcon.HUT),
        PoiFolder.NATURE.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_nature, PhoneMapPoiIcon.PEAK),
        PoiFolder.FOOD.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_food, PhoneMapPoiIcon.FOOD),
        PoiFolder.TRANSPORT.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_transport, PhoneMapPoiIcon.TRANSPORT),
        PoiFolder.SIGHTS.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_sights, PhoneMapPoiIcon.VIEWPOINT),
        PoiFolder.SPORTS.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_sports, PhoneMapPoiIcon.CLIMBING),
        PoiFolder.HEALTH.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_health, PhoneMapPoiIcon.GENERIC),
        PoiFolder.OTHER.id to PhoneMapPoiFolderAppearance(R.string.poi_folder_other, PhoneMapPoiIcon.GENERIC),
        PoiSubfolder.DRINKING_WATER.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_drinking_water, PhoneMapPoiIcon.WATER),
        PoiSubfolder.SPRINGS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_springs, PhoneMapPoiIcon.WATER),
        PoiSubfolder.WELLS_AND_TROUGHS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_wells_and_troughs, PhoneMapPoiIcon.WATER),
        PoiSubfolder.ALPINE_HUTS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_alpine_huts, PhoneMapPoiIcon.HUT),
        PoiSubfolder.WILDERNESS_HUTS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_wilderness_huts, PhoneMapPoiIcon.SHELTER),
        PoiSubfolder.SHELTERS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_shelters, PhoneMapPoiIcon.SHELTER),
        PoiSubfolder.CAMPSITES.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_campsites, PhoneMapPoiIcon.CAMP),
        PoiSubfolder.PICNIC_AND_FIRE_PLACES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_picnic_and_fire_places, PhoneMapPoiIcon.CAMP),
        PoiSubfolder.HOTELS_AND_RENTALS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_hotels_and_rentals, PhoneMapPoiIcon.LODGING),
        PoiSubfolder.PEAKS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_peaks, PhoneMapPoiIcon.PEAK),
        PoiSubfolder.VIEWPOINTS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_viewpoints, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.WATERFALLS_AND_RAPIDS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_waterfalls_and_rapids, PhoneMapPoiIcon.WATER),
        PoiSubfolder.CAVES.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_caves, PhoneMapPoiIcon.CAVE),
        PoiSubfolder.NATURE_RESERVES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_nature_reserves, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.HUNTING_STANDS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_hunting_stands, PhoneMapPoiIcon.BUILDING),
        PoiSubfolder.RESTAURANTS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_restaurants, PhoneMapPoiIcon.FOOD),
        PoiSubfolder.CAFES_AND_BARS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_cafes_and_bars, PhoneMapPoiIcon.FOOD),
        PoiSubfolder.GROCERIES.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_groceries, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.OUTDOOR_AND_SPORTS_SHOPS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_outdoor_and_sports_shops, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.OTHER_SHOPS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_other_shops, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.PARKING.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_parking, PhoneMapPoiIcon.PARKING),
        PoiSubfolder.PUBLIC_TRANSPORT.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_public_transport, PhoneMapPoiIcon.TRANSPORT),
        PoiSubfolder.BIKES.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_bikes, PhoneMapPoiIcon.BIKE),
        PoiSubfolder.FUEL_AND_REST_AREAS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_fuel_and_rest_areas, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.CAR_SERVICES_AND_TAXIS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_car_services_and_taxis, PhoneMapPoiIcon.TRANSPORT),
        PoiSubfolder.AIRPORTS_AND_HELIPADS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_airports_and_helipads, PhoneMapPoiIcon.TRANSPORT),
        PoiSubfolder.PLACES_OF_WORSHIP.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_places_of_worship, PhoneMapPoiIcon.BUILDING),
        PoiSubfolder.CASTLES_AND_RUINS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_castles_and_ruins, PhoneMapPoiIcon.BUILDING),
        PoiSubfolder.MONUMENTS_AND_MEMORIALS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_monuments_and_memorials, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.MUSEUMS_AND_ART.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_museums_and_art, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.ATTRACTIONS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_attractions, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.OLD_SITES_AND_MINES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_old_sites_and_mines, PhoneMapPoiIcon.CAVE),
        PoiSubfolder.CROSSES_SHRINES_CEMETERIES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_crosses_shrines_cemeteries, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.FOUNTAINS_AND_MILLS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_fountains_and_mills, PhoneMapPoiIcon.WATER),
        PoiSubfolder.CLIMBING.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_climbing, PhoneMapPoiIcon.CLIMBING),
        PoiSubfolder.SWIMMING.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_swimming, PhoneMapPoiIcon.WATER),
        PoiSubfolder.BOATING_AND_WATER_SPORTS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_boating_and_water_sports, PhoneMapPoiIcon.WATER),
        PoiSubfolder.FREE_FLYING.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_free_flying, PhoneMapPoiIcon.PEAK),
        PoiSubfolder.SPORTS_GROUNDS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_sports_grounds, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.PARKS_AND_PLAYGROUNDS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_parks_and_playgrounds, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.GOING_OUT.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_going_out, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.TOILETS.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_toilets, PhoneMapPoiIcon.TOILET),
        PoiSubfolder.PHARMACIES.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_pharmacies, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.DOCTORS_AND_HOSPITALS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_doctors_and_hospitals, PhoneMapPoiIcon.BUILDING),
        PoiSubfolder.EMERGENCY.id to PhoneMapPoiFolderAppearance(R.string.poi_kind_emergency, PhoneMapPoiIcon.DANGER),
        PoiSubfolder.BANKS_AND_ATMS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_banks_and_atms, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.POST_AND_PHONES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_post_and_phones, PhoneMapPoiIcon.SHOP),
        PoiSubfolder.TOURIST_INFORMATION.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_tourist_information, PhoneMapPoiIcon.VIEWPOINT),
        PoiSubfolder.SCHOOLS_AND_OFFICES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_schools_and_offices, PhoneMapPoiIcon.BUILDING),
        PoiSubfolder.TOWNS_AND_VILLAGES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_towns_and_villages, PhoneMapPoiIcon.BUILDING),
        PoiSubfolder.RADIO_MASTS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_radio_masts, PhoneMapPoiIcon.GENERIC),
        PoiSubfolder.MILITARY_AREAS.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_military_areas, PhoneMapPoiIcon.DANGER),
        PoiSubfolder.OTHER_PLACES.id to
            PhoneMapPoiFolderAppearance(R.string.poi_kind_other_places, PhoneMapPoiIcon.GENERIC),
    )

/** A Library category row's name: translated for the shared folders, otherwise as the file has it. */
@Composable
internal fun phoneMapPoiCategoryLabel(category: PoiSqliteCategory): String {
    val shared = phoneMapPoiFolderAppearances[category.id] ?: return category.name
    return stringResource(shared.label)
}

/** A Library category row's icon. */
internal fun phoneMapPoiCategoryIcon(category: PoiSqliteCategory): PhoneMapPoiIcon {
    val shared = phoneMapPoiFolderAppearances[category.id] ?: return phoneMapPoiCategoryIcon(category.name)
    return shared.icon
}
