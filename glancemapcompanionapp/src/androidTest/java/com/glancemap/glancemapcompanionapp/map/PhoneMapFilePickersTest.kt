package com.glancemap.glancemapcompanionapp.map

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFilePickerHandlers
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFilePickers
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneMapFilePickers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapFilePickersTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun allPickersDeliverOnlyNonemptyResultsToTheLatestHandlers() {
        val registry = TestRegistry()
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            }
        val version = mutableIntStateOf(0)
        val events = mutableListOf<String>()
        lateinit var pickers: PhoneMapFilePickers
        val uri = Uri.parse("content://fixture/map")
        compose.setContent {
            val current = version.intValue
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                pickers = rememberPhoneMapFilePickers(handlers(events, current))
            }
        }
        compose.runOnIdle {
            pickers.map.launch(arrayOf("application/octet-stream"))
            assertEquals("OpenDocument", registry.contractName)
            registry.dispatchResult<Uri?>(registry.requestCode, null)
            pickers.elevationFiles.launch(arrayOf("application/zip"))
            assertEquals("OpenMultipleDocuments", registry.contractName)
            registry.dispatchResult(registry.requestCode, emptyList<Uri>())
            pickers.elevationFolder.launch(null)
            assertEquals("OpenDocumentTree", registry.contractName)
            registry.dispatchResult<Uri?>(registry.requestCode, null)
            version.intValue = 1
        }
        compose.runOnIdle {
            pickers.map.launch(arrayOf("application/octet-stream"))
            registry.dispatchResult(registry.requestCode, uri)
            pickers.elevationFiles.launch(arrayOf("application/zip"))
            registry.dispatchResult(registry.requestCode, listOf(uri))
            pickers.elevationFolder.launch(null)
            registry.dispatchResult(registry.requestCode, uri)
            pickers.routingFolder.launch(null)
            registry.dispatchResult(registry.requestCode, uri)
            pickers.mapFolder.launch(null)
            registry.dispatchResult(registry.requestCode, uri)
            pickers.gpxFolder.launch(null)
            registry.dispatchResult(registry.requestCode, uri)
            assertEquals(
                listOf("map:1", "elevation-files:1", "elevation:1", "routing:1", "map-folder:1", "gpx:1"),
                events,
            )
        }
    }

    @Test
    fun pendingPickerResultSurvivesCompositionStateRestoration() {
        val registry = TestRegistry()
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            }
        val restoration = StateRestorationTester(compose)
        val events = mutableListOf<String>()
        lateinit var pickers: PhoneMapFilePickers
        restoration.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                pickers = rememberPhoneMapFilePickers(handlers(events, 7))
            }
        }
        compose.runOnIdle { pickers.map.launch(arrayOf("application/octet-stream")) }
        val requestCode = registry.requestCode
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertTrue(registry.dispatchResult(requestCode, Uri.parse("content://fixture/map")))
            assertEquals(listOf("map:7"), events)
        }
    }

    private fun handlers(
        events: MutableList<String>,
        version: Int,
    ) = PhoneMapFilePickerHandlers(
        map = { events += "map:$version" },
        elevationFiles = { events += "elevation-files:$version" },
        elevationFolder = { events += "elevation:$version" },
        routingFolder = { events += "routing:$version" },
        mapFolder = { events += "map-folder:$version" },
        gpxFolder = { events += "gpx:$version" },
    )

    private class TestRegistry : ActivityResultRegistry() {
        var requestCode = 0
        var contractName = ""

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            this.requestCode = requestCode
            contractName = contract.javaClass.simpleName
        }
    }
}
