package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneOfflineBundlePersistenceTest {
    @Test
    fun expectedAndDownloadedDemCoverageSurviveReloadSeparately() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("phone_oam_bundles", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val bundle =
            PhoneInstalledBundle(
                areaId = "dem-coverage-test",
                areaLabel = "DEM coverage test",
                mapFileName = "Area.map",
                poiFileName = "Area.poi",
                demTileIds = listOf("N45E006", "N45E007"),
                downloadedDemTileIds = listOf("N45E006"),
                unavailableDemTileIds = listOf("N45E007"),
                installedAtMillis = 1L,
            )

        try {
            PhoneOfflineBundleStore(context).upsert(bundle)

            assertEquals(bundle, PhoneOfflineBundleStore(context).find(bundle.areaId))
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test
    fun poiSourceAndFetchTimeSurviveReloadAndOlderBundlesReadAsOpenAndroMaps() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("phone_oam_bundles", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val osmBundle =
            PhoneInstalledBundle(
                areaId = "poi-source-test",
                areaLabel = "POI source test",
                mapFileName = "Area.map",
                poiFileName = "Area-osm.poi",
                installedAtMillis = 1L,
                poiSource = PhoneOfflineBundlePoiSource.osm(setOf("huts", "camping")),
                poiFetchedAtMillis = 1_234L,
            )

        try {
            val store = PhoneOfflineBundleStore(context)
            store.upsert(osmBundle)
            assertEquals(osmBundle, PhoneOfflineBundleStore(context).find(osmBundle.areaId))

            // A bundle saved before the POI choice existed has neither key.
            preferences
                .edit()
                .remove("${osmBundle.areaId}.poi_source")
                .remove("${osmBundle.areaId}.poi_fetched_at")
                .commit()
            val migrated = PhoneOfflineBundleStore(context).find(osmBundle.areaId)
            assertEquals(PhoneOfflineBundlePoiSource.ALL, migrated?.poiSource)
            assertEquals(null, migrated?.poiFetchedAtMillis)
        } finally {
            preferences.edit().clear().commit()
        }
    }
}
