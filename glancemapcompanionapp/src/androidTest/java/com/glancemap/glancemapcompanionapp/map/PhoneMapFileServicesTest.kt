package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderError
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.settings.rememberPhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFolderState
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneMapFolderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapFileServicesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun servicesAndFolderStateSurviveRecomposition() {
        val revision = mutableIntStateOf(0)
        lateinit var services: PhoneMapFileServices
        lateinit var preferences: PhoneMapPreferences
        lateinit var folders: PhoneMapFolderState
        compose.setContent {
            if (revision.intValue >= 0) {
                services = rememberPhoneMapFileServices(compose.activity)
                preferences = rememberPhoneMapPreferences(compose.activity)
                folders = rememberPhoneMapFolderState(services)
            }
        }
        lateinit var initialServices: PhoneMapFileServices
        lateinit var initialPreferences: PhoneMapPreferences
        lateinit var initialFolders: PhoneMapFolderState
        compose.runOnIdle {
            initialServices = services
            initialPreferences = preferences
            initialFolders = folders
            folders.gpxScan.value = PhoneGpxFolderScanResult(error = PhoneGpxFolderError.SCAN_FAILED)
            revision.intValue++
        }
        compose.runOnIdle {
            assertSame(initialServices.offlineMaps, services.offlineMaps)
            assertSame(initialServices.mapFolder, services.mapFolder)
            assertSame(initialServices.gpxFolder, services.gpxFolder)
            assertSame(initialServices.elevationFolder, services.elevationFolder)
            assertSame(initialServices.routingFolder, services.routingFolder)
            assertSame(initialServices.data.elevationRepository, services.data.elevationRepository)
            assertSame(initialPreferences.map, preferences.map)
            assertSame(initialPreferences.source, preferences.source)
            assertSame(initialFolders.gpxScan, folders.gpxScan)
            assertSame(initialFolders.mapSelected, folders.mapSelected)
            assertEquals(PhoneGpxFolderError.SCAN_FAILED, folders.gpxScan.value.error)
        }
    }
}
