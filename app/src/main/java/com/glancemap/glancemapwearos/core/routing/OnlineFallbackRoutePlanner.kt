package com.glancemap.glancemapwearos.core.routing

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import kotlinx.coroutines.CancellationException

/**
 * Routes with the routing files on the watch when they cover the route, as the phone app does. With online routing
 * on, BRouter's server answers when they do not, or when they give no route.
 */
internal class OnlineFallbackRoutePlanner(
    private val offline: RoutePlanner,
    private val online: RoutePlanner,
    private val isOnlineAllowed: () -> Boolean,
    private val isOnWatch: (routingFile: String) -> Boolean,
) : RoutePlanner {
    override suspend fun createRoute(request: RoutePlannerRequest): RoutePlannerOutput {
        val points = listOf(request.origin) + request.viaPoints + request.destination
        return plan(requiredRoutingSegmentFileNames(points)) { createRoute(request) }
    }

    override suspend fun createLoop(request: RoundTripPlannerRequest): RoutePlannerOutput {
        val radius =
            estimateLoopCoverageRadiusMeters(
                targetDistanceMeters = request.targetDistanceMeters,
                defaultPointCount = request.pointCount,
                allowOutAndBack = request.allowOutAndBack,
            )
        return plan(requiredRoundTripSegmentFileNames(request.start, radius)) { createLoop(request) }
    }

    private suspend fun plan(
        routingFiles: List<String>,
        create: suspend RoutePlanner.() -> RoutePlannerOutput,
    ): RoutePlannerOutput =
        when {
            !isOnlineAllowed() -> offline.create()
            !routingFiles.all(isOnWatch) -> logged("online") { online.create() }
            else -> planOfflineThenOnline(create)
        }

    private suspend fun planOfflineThenOnline(
        create: suspend RoutePlanner.() -> RoutePlannerOutput,
    ): RoutePlannerOutput =
        try {
            logged("offline") { offline.create() }
        } catch (error: CancellationException) {
            throw error
        } catch (suggestion: LoopRouteSuggestionException) {
            // An answer, not a failure: it proposes other distances that do work here.
            throw suggestion
        } catch (
            @Suppress("TooGenericExceptionCaught") offlineError: Exception,
        ) {
            planOnlineAfter(offlineError, create)
        }

    private suspend fun planOnlineAfter(
        offlineError: Exception,
        create: suspend RoutePlanner.() -> RoutePlannerOutput,
    ): RoutePlannerOutput =
        try {
            logged("offline_then_online") { online.create() }
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") onlineError: Exception,
        ) {
            onlineError.addSuppressed(offlineError)
            throw onlineError
        }

    /** Leaves out coordinates and server text, which would show where the wearer was. */
    private suspend fun logged(
        source: String,
        create: suspend () -> RoutePlannerOutput,
    ): RoutePlannerOutput {
        val startedNs = System.nanoTime()
        var result = "failed"
        try {
            return create().also { result = "ok" }
        } finally {
            val tookMs = (System.nanoTime() - startedNs) / 1_000_000
            DebugTelemetry.log("RouteTools") { "event=route source=$source result=$result ms=$tookMs" }
        }
    }
}
