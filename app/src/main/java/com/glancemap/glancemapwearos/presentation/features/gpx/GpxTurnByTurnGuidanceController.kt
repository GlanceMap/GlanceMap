package com.glancemap.glancemapwearos.presentation.features.gpx

import android.content.res.Resources
import android.os.SystemClock
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.data.repository.GpxRepositoryImpl
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.GpxGuidanceSession
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.RouteInstructionSource
import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.buildGpxGuidanceSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class GpxGuidanceStartResult(
    val warningMessage: String? = null,
)

private fun String.telemetryToken(): String =
    replace(Regex("\\s+"), "_")
        .take(100)

private data class GpxGuidanceBuildResult(
    val session: GpxGuidanceSession,
    val warningMessage: String? = null,
    val guidanceMode: String = "exact_gpx",
)

internal fun buildTurnByTurnGuidanceSessionFromProfile(
    trackId: String,
    trackTitle: String,
    profile: TrackProfile,
    startReached: Boolean,
    reversed: Boolean,
): GpxGuidanceSession {
    val guidanceProfile =
        if (reversed) {
            buildProfile(
                sig = profile.sig,
                pts = reverseTrackPointsForProfile(profile.points),
                elevationFilterConfig = profile.elevationFilterConfig,
            )
        } else {
            profile
        }
    val session =
        buildGpxGuidanceSession(
            trackId = trackId,
            trackTitle = trackTitle,
            trackPoints = guidanceProfile.points,
            startReached = startReached,
            reversed = reversed,
            cumulativeDistancesMeters = guidanceProfile.cumDist.toList(),
        )
    val hasUsableElevation = guidanceProfile.points.count { it.elevation?.isFinite() == true } >= 2
    return session.copy(
        cumulativeAscentMeters = guidanceProfile.cumAscent.toList().takeIf { hasUsableElevation } ?: emptyList(),
        cumulativeDescentMeters = guidanceProfile.cumDescent.toList().takeIf { hasUsableElevation } ?: emptyList(),
    )
}

/**
 * Owns the turn-by-turn guidance session for [GpxViewModel]: build, start, pause/resume, reverse,
 * restore after restart, and the persisted session settings. The ViewModel passes in profile loading
 * and the list's display title so guidance shares its profile cache.
 */
internal class GpxTurnByTurnGuidanceController(
    private val scope: CoroutineScope,
    private val resources: Resources,
    private val gpxRepository: GpxRepositoryImpl,
    private val settingsRepository: SettingsRepository,
    private val loadProfile: (absolutePath: String, file: File) -> TrackProfile,
    private val displayTitleFor: (absolutePath: String) -> String?,
) {
    private val _session = MutableStateFlow<GpxGuidanceSession?>(null)
    val session: StateFlow<GpxGuidanceSession?> = _session.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    @Volatile private var followedFile: FileSig? = null

    // Resource-call wrapping increases line count; keep the existing flow together.
    @Suppress("LongMethod")
    fun start(
        path: String,
        onComplete: (Result<GpxGuidanceStartResult>) -> Unit,
    ) {
        scope.launch {
            val buildStartElapsedMs = SystemClock.elapsedRealtime()
            DebugTelemetry.log(
                "TurnByTurnStart",
                "event=build_start file=${File(
                    path,
                ).name.telemetryToken()} activeSession=${_session.value?.trackId?.let {
                    File(
                        it,
                    ).name.telemetryToken()
                } ?: "none"}",
            )
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        buildSession(
                            path = path,
                            startReached = false,
                            reversed = false,
                        )
                    }
                }

            result
                .onSuccess { buildResult ->
                    val session = buildResult.session
                    _session.value = session
                    _paused.value = false
                    persist(
                        trackPath = session.trackId,
                        startReached = session.startReached,
                        reversed = session.reversed,
                    )
                    val currentActive = gpxRepository.getActiveGpxFiles().first()
                    if (session.trackId !in currentActive) {
                        gpxRepository.setActiveGpxFiles(currentActive + session.trackId)
                    }
                    DebugTelemetry.log(
                        "TurnByTurnStart",
                        "event=build_success elapsedMs=${(SystemClock.elapsedRealtime() - buildStartElapsedMs).coerceAtLeast(
                            0L,
                        )} " +
                            "file=${File(path).name.telemetryToken()} points=${session.trackPoints.size} " +
                            "instructions=${session.instructions.size} " +
                            "distanceMeters=${session.totalDistanceMeters.toInt()} " +
                            "guidanceMode=${buildResult.guidanceMode} geometry=original_gpx " +
                            "embeddedHints=${session.instructions.count {
                                it.source == RouteInstructionSource.BROUTER_HINT
                            }} " +
                            "generatedTurns=${session.instructions.count {
                                it.source == RouteInstructionSource.GPX_GEOMETRY
                            }} " +
                            "warning=${buildResult.warningMessage?.telemetryToken() ?: "none"}",
                    )
                }.onFailure { error ->
                    DebugTelemetry.log(
                        "TurnByTurnStart",
                        "event=build_failure elapsedMs=${(SystemClock.elapsedRealtime() - buildStartElapsedMs).coerceAtLeast(
                            0L,
                        )} " +
                            "file=${File(
                                path,
                            ).name.telemetryToken()} error=${error.javaClass.simpleName.telemetryToken()} " +
                            "message=${error.localizedMessage?.telemetryToken() ?: "na"}",
                    )
                }
            onComplete(result.map { GpxGuidanceStartResult(warningMessage = it.warningMessage) })
        }
    }

    fun stop() {
        scope.launch {
            clear()
        }
    }

    fun setPaused(paused: Boolean) {
        if (_session.value == null) return
        _paused.value = paused
    }

    fun markStartReached() {
        val current = _session.value ?: return
        if (current.startReached) return
        val updated = current.copy(startReached = true)
        _session.value = updated
        scope.launch {
            settingsRepository.setTurnByTurnStartReached(true)
        }
    }

    fun reverse() {
        val current = _session.value ?: return
        scope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        buildSession(
                            path = current.trackId,
                            startReached = false,
                            reversed = !current.reversed,
                        )
                    }
                }
            result.onSuccess { buildResult ->
                val session = buildResult.session
                _session.value = session
                _paused.value = false
                persist(
                    trackPath = session.trackId,
                    startReached = session.startReached,
                    reversed = session.reversed,
                )
            }
        }
    }

    suspend fun restore() {
        val persistedPath = settingsRepository.turnByTurnActiveTrackPath.first() ?: return
        val startReached = settingsRepository.turnByTurnStartReached.first()
        val reversed = settingsRepository.turnByTurnActiveTrackReversed.first()
        val result =
            withContext(Dispatchers.IO) {
                runCatching {
                    buildSession(
                        path = persistedPath,
                        startReached = startReached,
                        reversed = reversed,
                    )
                }
            }

        result
            .onSuccess { buildResult ->
                val session = buildResult.session
                _session.value = session
                _paused.value = false
                val currentActive = gpxRepository.getActiveGpxFiles().first()
                if (session.trackId !in currentActive) {
                    gpxRepository.setActiveGpxFiles(currentActive + session.trackId)
                }
            }.onFailure {
                clear()
            }
    }

    /** Rebuilds guidance once its route is edited in place or sent again, so alerts follow the route on the map. */
    suspend fun followReplacedRoute() {
        val followed = _session.value ?: return
        val rebuilt =
            withContext(Dispatchers.IO) {
                if (sigOf(File(followed.trackId)) == followedFile) return@withContext null
                runCatching {
                    buildSession(
                        path = followed.trackId,
                        startReached = followed.startReached,
                        reversed = followed.reversed,
                    )
                }.getOrNull()
            } ?: return
        val current = _session.value
        if (current?.trackId == followed.trackId && current.reversed == followed.reversed) {
            _session.value = rebuilt.session.copy(startReached = current.startReached)
        }
    }

    private suspend fun buildSession(
        path: String,
        startReached: Boolean,
        reversed: Boolean,
    ): GpxGuidanceBuildResult {
        val file = File(path)
        require(file.exists()) { resources.getString(R.string.gpx_the_gpx_could_not_be_found_on_disk) }

        val absolutePath = file.absolutePath
        val profile = loadProfile(absolutePath, file)
        require(profile.points.size >= 2) {
            resources.getString(R.string.gpx_the_gpx_does_not_contain_enough_points_for_guidance)
        }
        followedFile = profile.sig
        val displayTitle =
            displayTitleFor(absolutePath)
                ?: normalizeUserFacingGpxText(file.nameWithoutExtension)
                ?: file.nameWithoutExtension
        return GpxGuidanceBuildResult(
            session =
                buildTurnByTurnGuidanceSessionFromProfile(
                    trackId = absolutePath,
                    trackTitle =
                        if (reversed) {
                            resources.getString(
                                R.string.gpx_reverse,
                                displayTitle,
                            )
                        } else {
                            displayTitle
                        },
                    profile = profile,
                    startReached = startReached,
                    reversed = reversed,
                ),
        )
    }

    private suspend fun persist(
        trackPath: String,
        startReached: Boolean,
        reversed: Boolean,
    ) {
        settingsRepository.setTurnByTurnActiveTrackPath(trackPath)
        settingsRepository.setTurnByTurnStartReached(startReached)
        settingsRepository.setTurnByTurnActiveTrackReversed(reversed)
    }

    suspend fun clear() {
        _session.value = null
        _paused.value = false
        settingsRepository.setTurnByTurnActiveTrackPath(null)
        settingsRepository.setTurnByTurnStartReached(false)
        settingsRepository.setTurnByTurnActiveTrackReversed(false)
    }
}
