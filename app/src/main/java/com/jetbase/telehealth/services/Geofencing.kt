package com.jetbase.telehealth.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.jetbase.telehealth.data.Clinic
import com.jetbase.telehealth.data.Config
import kotlinx.coroutines.tasks.await

sealed interface GeofenceSyncResult {
    data class Active(val count: Int) : GeofenceSyncResult
    data object ConsentRequired : GeofenceSyncResult
    data object PermissionMissing : GeofenceSyncResult
    data class Unavailable(val reason: String) : GeofenceSyncResult
}

class GeofencingManager(private val context: Context) {

    private val geofencingClient: GeofencingClient =
        LocationServices.getGeofencingClient(context.applicationContext)

    private val geofencePendingIntent: PendingIntent by lazy {
        val intent = Intent(context.applicationContext, GeofenceBroadcastReceiver::class.java)
        PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun registerClinicGeofences(
        clinics: List<Clinic>,
        userConsentGranted: Boolean
    ): GeofenceSyncResult {
        if (!userConsentGranted) {
            removeGeofences()
            return GeofenceSyncResult.ConsentRequired
        }
        if (!hasFineLocationPermission()) {
            return GeofenceSyncResult.PermissionMissing
        }
        if (clinics.isEmpty()) {
            return GeofenceSyncResult.Unavailable("No clinics available to monitor.")
        }

        val geofences = clinics.take(20).map { clinic ->
            Geofence.Builder()
                .setRequestId(clinic.name.take(80))
                .setCircularRegion(
                    clinic.latitude,
                    clinic.longitude,
                    clinic.geofenceRadiusMeters.toFloat().coerceAtLeast(Config.DEFAULT_GEOFENCE_RADIUS_METERS)
                )
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setNotificationResponsiveness(60_000)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()
        }

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofences(geofences)
            .build()

        return try {
            geofencingClient.addGeofences(request, geofencePendingIntent).await()
            GeofenceSyncResult.Active(geofences.size)
        } catch (e: Exception) {
            Log.w(TAG, "Geofence registration unavailable: ${e.message}")
            GeofenceSyncResult.Unavailable(
                e.localizedMessage ?: "Location services unavailable for geofencing."
            )
        }
    }

    suspend fun removeGeofences() {
        runCatching {
            geofencingClient.removeGeofences(geofencePendingIntent).await()
        }
    }

    companion object {
        private const val TAG = "TeleHealthGeofence"
        private const val REQUEST_CODE = 4402
    }
}

class GeofenceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            val errorMessage = GeofenceStatusCodes.getStatusCodeString(event.errorCode)
            Log.w("GeofenceReceiver", "Geofencing error: $errorMessage")
            return
        }

        val transition = event.geofenceTransition
        val triggering = event.triggeringGeofences ?: return
        val facilityNames = triggering.joinToString(", ") { it.requestId }

        val (title, body) = when (transition) {
            Geofence.GEOFENCE_TRANSITION_ENTER ->
                "Near Healthcare Facility" to "You arrived near $facilityNames. Open TeleHealth for check-in or records."
            Geofence.GEOFENCE_TRANSITION_EXIT ->
                "Left Healthcare Facility Area" to "You exited the proximity zone for $facilityNames."
            else -> return
        }

        FcmService.showNotification(
            context = context,
            channelId = Config.CHANNEL_GEOFENCING,
            title = title,
            body = body
        )
    }
}
