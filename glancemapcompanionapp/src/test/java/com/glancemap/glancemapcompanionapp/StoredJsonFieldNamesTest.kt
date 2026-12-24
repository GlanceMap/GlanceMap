package com.glancemap.glancemapcompanionapp

import com.google.gson.annotations.SerializedName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType

/**
 * Release builds rename fields, so every class stored as JSON needs `@SerializedName` or a keep rule. Without
 * one, data written by one build cannot be read by the next, and debug builds and other tests do not notice.
 */
class StoredJsonFieldNamesTest {
    private val storedClasses =
        listOf(
            "hike.PhoneHikeRoute",
            "hike.PhoneHikeWorkspaceData",
            "library.PhoneLibraryOrganization",
            "library.PhoneOfflineDataCheckCache\$Entry",
            "map.gpx.PhoneGpxCustomizationState",
            "map.guidance.PhoneGuidanceProgressDraft",
            "map.guidance.PhoneGuidanceRouteDraft",
            "map.offline.bundle.PhoneOfflineRemoteFileRecords\$Record",
            "map.recording.PhoneRecordingDraft",
            "map.recording.PhoneRecordingDraftStore\$DraftIndex",
            "map.storage.RouteLibraryStorageIndex",
            "map.storage.TripPlanStorageIndex",
            "routes.RouteLibraryRepository\$RouteLibraryIndex",
            "routes.SavedTripLibraryLinks",
            "routes.SavedTripPlanIndex",
            "transfer.FileTransferHistoryItem",
            "weather.WeatherForecast",
            "weather.FileWeatherForecastStore\$WeatherForecastSnapshotIndex",
        )

    @Test
    fun everyStoredFieldKeepsItsNameInReleaseBuilds() {
        val kept =
            Regex("""-keep class ([\w.$]+) \{ \*; }""")
                .findAll(File("proguard-rules.pro").readText())
                .map { it.groupValues[1] }
                .toSet()
        val visited = mutableSetOf<Class<*>>()
        val unprotected = mutableListOf<String>()
        val pending = ArrayDeque(storedClasses.map { Class.forName("$APP_PACKAGE.$it") })
        while (pending.isNotEmpty()) {
            val type = pending.removeFirst()
            if (type.isEnum || type.name.startsWith(PROJECT_PACKAGE).not() || !visited.add(type)) continue
            type.declaredFields
                .filterNot { Modifier.isStatic(it.modifiers) || Modifier.isTransient(it.modifiers) || it.isSynthetic }
                .forEach { field ->
                    if (type.name !in kept && field.getAnnotation(SerializedName::class.java) == null) {
                        unprotected += "${type.name}.${field.name}"
                    }
                    pending += classesIn(field.genericType)
                }
        }

        assertEquals(emptyList<String>(), unprotected)
    }

    @Test
    fun everyClassReadWithGsonIsCheckedHere() {
        val readClasses =
            File("src/main/java")
                .walkTopDown()
                .filter { it.extension == "kt" }
                .flatMap { file ->
                    val source = file.readText()
                    READ_CLASS.findAll(source).map { it.groupValues[1] } +
                        READ_TYPE.findAll(source).map { it.groupValues[1] }
                }.toSet()
        val checked = storedClasses.map { it.substringAfterLast('.').substringAfterLast('$') } + "RecordingPoint"

        assertTrue("Add to storedClasses: ${readClasses - checked.toSet()}", checked.containsAll(readClasses))
    }

    private fun classesIn(type: Type): List<Class<*>> =
        when (type) {
            is Class<*> -> listOf(type.componentType ?: type)
            is ParameterizedType -> (type.actualTypeArguments.toList() + type.rawType).flatMap(::classesIn)
            is WildcardType -> type.upperBounds.flatMap(::classesIn)
            else -> emptyList()
        }

    private companion object {
        const val PROJECT_PACKAGE = "com.glancemap."
        const val APP_PACKAGE = "com.glancemap.glancemapcompanionapp"
        val READ_CLASS = Regex("""fromJson\([^;{}]*?(\w+)::class\.java""")
        val READ_TYPE = Regex("""TypeToken<(?:\w+<(?:\w+,\s*)?)?(\w+)>+\(\)""")
    }
}
