package com.glancemap.glancemapcompanionapp.health

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.health.connect.client.HealthConnectClient
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.recordedActivityGeometry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

internal suspend fun shareActivityWithHealthConnect(
    context: Context,
    uri: Uri,
    title: String,
): HealthShareResult =
    withContext(Dispatchers.IO) {
        try {
            if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                HealthConnectClient.getOrCreate(context).share(context, uri, title)
            } else {
                HealthShareResult.Failure.UNAVAILABLE
            }
        } catch (_: SecurityException) {
            HealthShareResult.Failure.PERMISSION_REQUIRED
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            HealthShareResult.Failure.FAILED
        }
    }

private suspend fun HealthConnectClient.share(
    context: Context,
    uri: Uri,
    title: String,
): HealthShareResult {
    val granted = permissionController.getGrantedPermissions()
    val bytes = context.contentResolver.openInputStream(uri)?.use(CompanionGpxRouteParser::readBoundedGpx)
    val activity = bytes?.let(::parseHealthConnectActivity)
    return when {
        HEALTH_WORKOUT_PERMISSION !in granted -> HealthShareResult.Failure.PERMISSION_REQUIRED
        activity == null -> HealthShareResult.Failure.INVALID_ACTIVITY
        else -> {
            // The same totals as the activity's details show.
            val route = CompanionGpxRouteParser.parse(bytes.inputStream())
            val statistics = route.activityStatistics ?: recordedActivityGeometry(route.points)
            val upload = healthConnectUpload(activity, statistics, title, granted)
            upload.records.chunked(RECORDS_PER_REQUEST).forEach { insertRecords(it) }
            HealthShareResult.Sent(upload.notSent)
        }
    }
}
