package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.inferGpxWaypointPoiTag
import com.glancemap.glancemapcompanionapp.refuges.normalizeFileName
import com.glancemap.glancemapcompanionapp.refuges.normalizeOsmOverpassFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePoiFileImportTest {
    @Test
    fun theFormatComesFromTheNameThenFromTheFirstBytes() {
        assertEquals(PhonePoiFileKind.GPX, phonePoiFileKind("points-refuges-info-garmin_HRP.gpx", ByteArray(0)))
        assertEquals(PhonePoiFileKind.POI, phonePoiFileKind("alps.POI", ByteArray(0)))
        assertEquals(PhonePoiFileKind.GEOJSON, phonePoiFileKind("springs.geojson", ByteArray(0)))
        assertEquals(PhonePoiFileKind.POI, phonePoiFileKind("download", "SQLite format 3\u0000".toByteArray()))
        assertEquals(
            PhonePoiFileKind.GPX,
            phonePoiFileKind("download", "﻿<?xml version=\"1.0\"?>\n<gpx version=\"1.1\">".toByteArray()),
        )
        val geoJson = " {\"type\":\"FeatureCollection\"".toByteArray()
        assertEquals(PhonePoiFileKind.GEOJSON, phonePoiFileKind("download", geoJson))
        assertNull(phonePoiFileKind("photo.jpg", byteArrayOf(-1, -40, -1)))
    }

    @Test
    fun thePoiFolderPicksUpPoiAndGeoJsonFilesOnly() {
        assertTrue(isPhonePoiFolderFileName("Alps.POI"))
        assertTrue(isPhonePoiFolderFileName("springs.geojson"))
        // GPX waypoints come from the GPX folder; other files are ignored.
        assertFalse(isPhonePoiFolderFileName("tour.gpx"))
        assertFalse(isPhonePoiFolderFileName("notes.json"))
        assertFalse(isPhonePoiFolderFileName(null))
    }

    @Test
    fun importedFilesAreNamedAfterTheChosenFile() {
        assertEquals("points-refuges-info-garmin_HRP.poi", phonePoiImportFileName("points-refuges-info-garmin_HRP.gpx"))
        assertEquals("Refuges_Pyr_n_es.poi", phonePoiImportFileName("Refuges Pyrénées.geojson"))
        assertEquals("imported-places.poi", phonePoiImportFileName(".gpx"))
    }

    @Test
    fun anImportNeverTakesTheNameOfTheSavedPlaces() {
        listOf("my-places.poi", "my-places.gpx", "My-Places.geojson").forEach { name ->
            assertEquals("my-places-imported.poi", phonePoiImportFileName(name))
        }
        assertEquals("my-places-imported.poi", normalizeFileName("my-places"))
        assertEquals("my-places-imported.poi", normalizeOsmOverpassFileName("my-places.poi"))
        assertEquals("my-places-2.poi", phonePoiImportFileName("my-places-2.poi"))
    }

    @Test
    fun aWaypointTypeDecidesBeforeItsDescription() {
        // Refuges.info Garmin export: a hut whose text mentions a summit and a spring stays a hut.
        assertEquals(
            "tourism" to "alpine_hut",
            inferGpxWaypointPoiTag(
                "cabane non gardée Fishing Hot Spot Facility",
                "Cabane de la Devèze",
                "Au pied du sommet, source à 100 m",
            ),
        )
        assertEquals("tourism" to "alpine_hut", inferGpxWaypointPoiTag("gîte d'étape Flag, Red", "Gîte", ""))
        assertEquals("natural" to "peak", inferGpxWaypointPoiTag("sommet Summit", "Pic du Midi", ""))
        assertEquals("amenity" to "drinking_water", inferGpxWaypointPoiTag("point d'eau Drinking Water", "Source", ""))
        // Without a known type, name and description still decide as before.
        assertEquals("natural" to "peak", inferGpxWaypointPoiTag("", "Summit cairn", ""))
        assertEquals("tourism" to "information", inferGpxWaypointPoiTag("", "WP 12", ""))
    }
}
