package com.glancemap.glancemapcompanionapp.discovery

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

class PublishedTrailLibraryTest {
    @Test
    fun aTrailIsSavedOnceWithItsSourceInTheStoredGpx() =
        runBlocking {
            val context = IsolatedContext(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                withContext(Dispatchers.IO) {
                    val repository = RouteLibraryRepository(context)
                    val trail =
                        PublishedTrail(
                            "fixture",
                            "Lake & Ridge",
                            TrailSource(
                                "Waymarked Trails",
                                "123",
                                "https://www.openstreetmap.org/relation/123",
                                "© OpenStreetMap contributors",
                                "ODbL 1.0",
                            ),
                            geometry = listOf(TrailPoint(GeoPoint(46.0, 7.0)), TrailPoint(GeoPoint(46.001, 7.001))),
                            geometryComplete = true,
                        )
                    val routeId = repository.savePublishedTrail(trail)
                    val route = repository.load().routes.single()
                    assertEquals(routeId, route.id)
                    assertEquals("fixture", route.publishedTrailId)
                    assertEquals("Lake & Ridge", route.displayName)
                    val restored = checkNotNull(RouteLibraryRepository(context).routeDetails(routeId))
                    assertEquals(trail.geometry, restored.profile.points)
                    val xml = File(PhoneOfflineStorage(context).routesDirectory(), route.storedFileName).readText()
                    assertTrue(xml.contains("© OpenStreetMap contributors"))
                    assertTrue(xml.contains("ODbL"))

                    assertEquals(routeId, repository.savePublishedTrail(trail))
                    assertEquals(1, repository.load().routes.size)
                }
            } finally {
                context.cleanup()
            }
        }

    private class IsolatedContext(
        base: Context,
    ) : ContextWrapper(base) {
        private val prefix = "discovery-test-${UUID.randomUUID()}"
        private val directory = File(base.cacheDir, prefix).apply { mkdirs() }
        private val preferenceNames = mutableSetOf<String>()

        override fun getApplicationContext(): Context = this

        override fun getFilesDir(): File = directory

        override fun getSharedPreferences(
            name: String,
            mode: Int,
        ): SharedPreferences {
            val isolated = "$prefix-$name"
            preferenceNames += isolated
            return super.getSharedPreferences(isolated, mode)
        }

        fun cleanup() {
            directory.deleteRecursively()
            preferenceNames.forEach { super.deleteSharedPreferences(it) }
        }
    }
}
