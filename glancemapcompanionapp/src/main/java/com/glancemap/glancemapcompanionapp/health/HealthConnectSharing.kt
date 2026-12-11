package com.glancemap.glancemapcompanionapp.health

import android.content.Context
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Length
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val healthConnectPermissions =
    setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE,
    )

internal enum class HealthShareResult { SUCCESS, UNAVAILABLE, PERMISSION_REQUIRED, INVALID_ACTIVITY, FAILED }

internal suspend fun shareActivityWithHealthConnect(
    context: Context,
    uri: Uri,
    title: String,
): HealthShareResult =
    withContext(Dispatchers.IO) {
        if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) {
            return@withContext HealthShareResult.UNAVAILABLE
        }
        try {
            val client = HealthConnectClient.getOrCreate(context)
            if (!client.permissionController.getGrantedPermissions().containsAll(healthConnectPermissions)) {
                return@withContext HealthShareResult.PERMISSION_REQUIRED
            }
            val input =
                context.contentResolver.openInputStream(uri)
                    ?: return@withContext HealthShareResult.INVALID_ACTIVITY
            val bytes = input.use(CompanionGpxRouteParser::readBoundedGpx)
            val activity = parseHealthConnectActivity(bytes) ?: return@withContext HealthShareResult.INVALID_ACTIVITY
            val route =
                ExerciseRoute(
                    activity.points.map { point ->
                        ExerciseRoute.Location(
                            time = point.time,
                            latitude = point.latitude,
                            longitude = point.longitude,
                            altitude = point.altitudeMeters?.let(Length::meters),
                        )
                    },
                )
            val type =
                when (activity.profile?.uppercase()) {
                    "BIKE" -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
                    "HIKE" -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
                    else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
                }
            val session =
                ExerciseSessionRecord(
                    startTime = activity.points.first().time,
                    endTime = healthSessionEnd(activity),
                    startZoneOffset = null,
                    endZoneOffset = null,
                    exerciseType = type,
                    title = title,
                    exerciseRoute = route,
                    metadata =
                        Metadata.activelyRecorded(
                            device = Device(type = Device.TYPE_UNKNOWN),
                            clientRecordId = healthActivityId(activity),
                            clientRecordVersion = System.currentTimeMillis(),
                        ),
                )
            client.insertRecords(listOf(session))
            HealthShareResult.SUCCESS
        } catch (_: SecurityException) {
            HealthShareResult.PERMISSION_REQUIRED
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            HealthShareResult.FAILED
        }
    }
