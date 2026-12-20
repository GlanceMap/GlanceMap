package com.glancemap.glancemapcompanionapp.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sends once, also while the app is closed. What fails stays pending until the app opens again. */
internal class HealthConnectAutoSendWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        HealthConnectAutoSend.get(applicationContext).sendPending()
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "health-connect-auto-send"

        /** Appended, so a recording stored while another is being sent gets its own run. */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<HealthConnectAutoSendWorker>().build(),
            )
        }
    }
}

internal class HealthConnectDestination(
    private val context: Context,
) : HealthSendDestination {
    override suspend fun canWrite(): Boolean =
        try {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE &&
                HEALTH_WORKOUT_PERMISSION in
                HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }

    override suspend fun send(
        file: HealthActivityFile,
        title: String,
    ): HealthShareResult = shareNewRecordingWithHealthConnect(context, file, title)
}

/** Reads the recording as the Library has it now, so a rename is followed and a deletion noticed. */
internal suspend fun storedHealthRecording(
    context: Context,
    routeId: String,
): StoredHealthRecording =
    withContext(Dispatchers.IO) {
        try {
            val library = RouteLibraryRepository(context)
            val route = library.load().routes.firstOrNull { it.id == routeId }
            val uri = route?.let { library.contentUriFor(it.id) }
            if (route == null || uri == null) {
                StoredHealthRecording.Deleted
            } else {
                context.contentResolver
                    .openInputStream(uri)
                    ?.use(CompanionGpxRouteParser::readBoundedGpx)
                    ?.let { StoredHealthRecording.Found(it, route.displayName) }
                    ?: StoredHealthRecording.Unavailable
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            StoredHealthRecording.Unavailable
        }
    }
