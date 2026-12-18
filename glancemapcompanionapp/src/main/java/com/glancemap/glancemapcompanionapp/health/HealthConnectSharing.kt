package com.glancemap.glancemapcompanionapp.health

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.health.connect.client.HealthConnectClient
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import com.glancemap.glancemapcompanionapp.routes.recordedActivityGeometry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/** With [HEALTH_SAMPLES_PER_RECORD], a request stays well under Health Connect's limit of about 5 MB. */
private const val RECORDS_PER_REQUEST = 8

internal sealed interface HealthShareResult {
    /** [notSent] is what the recording has but the user does not allow. */
    data class Sent(
        val notSent: List<HealthDataType>,
    ) : HealthShareResult

    enum class Failure(
        @param:StringRes val messageRes: Int,
    ) : HealthShareResult {
        UNAVAILABLE(R.string.health_connect_unavailable),
        PERMISSION_REQUIRED(R.string.health_connect_permission_required),
        INVALID_ACTIVITY(R.string.health_connect_invalid_activity),
        FAILED(R.string.health_connect_failed),
    }
}

/** A recording read from its GPX. [statistics] holds the same totals as the activity's details show. */
internal class HealthActivityFile(
    val activity: HealthRecordedActivity,
    val statistics: RecordedActivityStatistics,
) {
    val lastPointTime: Instant = activity.points.last().time

    /** Without the pauses when the recording says so. */
    val activeTime: Duration =
        statistics.durationSeconds?.let { Duration.ofMillis((it * 1_000).toLong()) }
            ?: Duration.between(activity.points.first().time, lastPointTime)
}

/** Null for a GPX that Health Connect cannot take; see [parseHealthConnectActivity]. */
internal fun readHealthActivityFile(gpx: ByteArray): HealthActivityFile? =
    parseHealthConnectActivity(gpx)?.let { activity ->
        val route = CompanionGpxRouteParser.parse(gpx.inputStream())
        HealthActivityFile(activity, route.activityStatistics ?: recordedActivityGeometry(route.points))
    }

/** Sends the activity because the user asked for it. */
internal suspend fun shareActivityWithHealthConnect(
    context: Context,
    uri: Uri,
    title: String,
): HealthShareResult =
    withHealthConnect(context, HealthSendTrigger.MANUAL) { granted ->
        val gpx = context.contentResolver.openInputStream(uri)?.use(CompanionGpxRouteParser::readBoundedGpx)
        val file = gpx?.let(::readHealthActivityFile)
        if (file == null) {
            HealthShareResult.Failure.INVALID_ACTIVITY
        } else {
            send(file, title, granted, HealthSendTrigger.MANUAL)
        }
    }

/** Sends a new recording while automatic sending is on. Its records are the same as when the user sends it. */
internal suspend fun shareNewRecordingWithHealthConnect(
    context: Context,
    file: HealthActivityFile,
    title: String,
): HealthShareResult =
    withHealthConnect(context, HealthSendTrigger.AUTOMATIC) { granted ->
        send(file, title, granted, HealthSendTrigger.AUTOMATIC)
    }

@Suppress("TooGenericExceptionCaught") // Any failure means the activity was not sent; its type is logged.
private suspend fun withHealthConnect(
    context: Context,
    trigger: HealthSendTrigger,
    share: suspend HealthConnectClient.(granted: Set<String>) -> HealthShareResult,
): HealthShareResult =
    withContext(Dispatchers.IO) {
        HealthConnectDiagnostics.started(trigger)
        val result =
            try {
                if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                    val client = HealthConnectClient.getOrCreate(context)
                    val granted = client.permissionController.getGrantedPermissions()
                    if (HEALTH_WORKOUT_PERMISSION in granted) {
                        client.share(granted)
                    } else {
                        HealthShareResult.Failure.PERMISSION_REQUIRED
                    }
                } else {
                    HealthShareResult.Failure.UNAVAILABLE
                }
            } catch (error: SecurityException) {
                HealthConnectDiagnostics.failed(trigger, captureErrorClass(error))
                return@withContext HealthShareResult.Failure.PERMISSION_REQUIRED
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                HealthConnectDiagnostics.failed(trigger, captureErrorClass(error))
                return@withContext HealthShareResult.Failure.FAILED
            }
        (result as? HealthShareResult.Failure)?.let { HealthConnectDiagnostics.failed(trigger, it.name) }
        result
    }

private suspend fun HealthConnectClient.send(
    file: HealthActivityFile,
    title: String,
    granted: Set<String>,
    trigger: HealthSendTrigger,
): HealthShareResult {
    val upload = healthConnectUpload(file.activity, file.statistics, title, granted)
    upload.records.chunked(RECORDS_PER_REQUEST).forEach { insertRecords(it) }
    HealthConnectDiagnostics.sent(trigger, upload.records.size, upload.notSent.size)
    return HealthShareResult.Sent(upload.notSent)
}
