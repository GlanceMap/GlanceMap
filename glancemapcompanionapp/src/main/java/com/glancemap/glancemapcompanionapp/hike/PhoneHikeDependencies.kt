package com.glancemap.glancemapcompanionapp.hike

import android.app.Application
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.library.routeActivity
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceDraftStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.glancemapcompanionapp.weather.FileWeatherForecastStore
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * Everything [PhoneHikeViewModel] reads or starts outside itself. [phoneHikeDependencies] builds it from the app;
 * tests pass in-memory stand-ins and test dispatchers.
 */
internal class PhoneHikeDependencies(
    val store: PhoneHikeStore,
    val routes: PhoneHikeRouteSource,
    val defaults: PhoneHikeDefaults,
    val weatherRepository: WeatherForecastRepository,
    val stopGuidance: () -> Unit,
    val dispatchers: PhoneHikeDispatchers = PhoneHikeDispatchers(),
)

internal class PhoneHikeRouteSource(
    val loadLibraryRoutes: suspend () -> List<RouteLibraryRoute>,
    /** The points of a library route's GPX, or only of [TripPlanDay]'s section of it. Called on IO. */
    val readLibraryRoutePoints: suspend (routeId: String, day: TripPlanDay?) -> List<TrailPoint>,
    val loadGuidanceDraft: () -> PhoneGuidanceRouteDraft?,
    /** A GPX's own Hike | Bike from the Library. Called on IO. */
    val activityOf: (PhoneLibraryItem) -> PhoneActivityProfile,
)

/** The settings a new route is paced with, and the names new breaks and checkpoints start with. */
internal class PhoneHikeDefaults(
    val loadGpxSettings: () -> PhoneMapGpxSettings,
    val loadGeneralSettings: () -> PhoneGeneralSettings,
    val breakName: () -> String,
    val checkpointName: (number: Int) -> String,
)

internal class PhoneHikeDispatchers(
    val io: CoroutineDispatcher = Dispatchers.IO,
    val default: CoroutineDispatcher = Dispatchers.Default,
)

internal fun phoneHikeDependencies(application: Application): PhoneHikeDependencies {
    val routes = RouteLibraryRepository(application)
    return PhoneHikeDependencies(
        store = PhoneHikeStore(File(application.filesDir, "hikes")),
        routes =
            PhoneHikeRouteSource(
                loadLibraryRoutes = { routes.load().routes },
                readLibraryRoutePoints = { routeId, day ->
                    val uri = if (day != null) routes.contentUriFor(day) else routes.contentUriFor(routeId)
                    requireNotNull(uri)
                    application.contentResolver
                        .openInputStream(uri)
                        ?.use(CompanionGpxRouteParser::parse)
                        ?.points ?: error("Missing route")
                },
                loadGuidanceDraft = { PhoneGuidanceDraftStore(application).loadRoute() },
                activityOf = { it.routeActivity(PhoneLibraryOrganizationStore(application).loadOrDefault()) },
            ),
        defaults =
            PhoneHikeDefaults(
                loadGpxSettings = { PhoneMapGpxSettingsPreferences(application).load() },
                loadGeneralSettings = { PhoneGeneralSettingsPreferences(application).load() },
                breakName = { application.getString(R.string.hike_break_default) },
                checkpointName = { number -> application.getString(R.string.hike_checkpoint_default, number) },
            ),
        weatherRepository =
            WeatherForecastRepository(OpenMeteoWeatherForecastProvider(), FileWeatherForecastStore(application)),
        stopGuidance = { PhoneRecordingService.request(application, PhoneRecordingService.ACTION_GUIDANCE_STOP) },
    )
}
