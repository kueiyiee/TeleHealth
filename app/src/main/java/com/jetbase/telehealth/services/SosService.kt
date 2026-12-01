package com.jetbase.telehealth.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.jetbase.telehealth.data.EmergencyContact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

sealed interface SosDeliveryState {
    data object Idle : SosDeliveryState
    data class Countdown(val secondsRemaining: Int) : SosDeliveryState
    data object AcquiringLocation : SosDeliveryState
    data class Dispatched(
        val recipientCount: Int,
        val locationIncluded: Boolean,
        val deliveryMethod: String,
        val statusDetail: String
    ) : SosDeliveryState
    data class Cancelled(val message: String = "Emergency SOS cancelled. No messages were sent.") : SosDeliveryState
    data class Failed(val reason: String) : SosDeliveryState
}

object SosDeliveryTracker {
    private val _lastSmsStatus = MutableStateFlow<String?>(null)
    val lastSmsStatus: StateFlow<String?> = _lastSmsStatus.asStateFlow()

    fun updateStatus(status: String) {
        _lastSmsStatus.value = status
    }
}

class SmsDeliveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = when (resultCode) {
            Activity.RESULT_OK -> "SMS handed off to mobile carrier successfully."
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "SMS delivery failed (carrier generic error)."
            SmsManager.RESULT_ERROR_NO_SERVICE -> "SMS delivery failed: no cellular service."
            SmsManager.RESULT_ERROR_NULL_PDU -> "SMS delivery failed: invalid message payload."
            SmsManager.RESULT_ERROR_RADIO_OFF -> "SMS delivery failed: cellular radio is off."
            else -> "SMS dispatch status code: $resultCode"
        }
        SosDeliveryTracker.updateStatus(status)
    }
}

class SosService(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocationOrNull(): Location? {
        if (!hasLocationPermission()) return null
        val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
        return runCatching {
            val tokenSource = CancellationTokenSource()
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token).await()
                ?: client.lastLocation.await()
        }.getOrNull()
    }

    fun buildSosMessage(
        patientName: String,
        location: Location?,
        bloodType: String? = null,
        allergies: String? = null
    ): String {
        val who = patientName.ifBlank { "A TeleHealth user" }
        val medicalDetails = buildList {
            if (!bloodType.isNullOrBlank()) add("Blood Group: ${bloodType.trim()}")
            if (!allergies.isNullOrBlank()) add("Allergies: ${allergies.trim()}")
        }.joinToString(" | ")
        val medicalSegment = if (medicalDetails.isNotEmpty()) " [$medicalDetails]" else ""
        val locationText = if (location != null) {
            "Approximate location: https://maps.google.com/?q=${location.latitude},${location.longitude} (accuracy ~${location.accuracy.toInt()}m)."
        } else {
            "Live GPS location was unavailable at the time of alert."
        }
        return "TELEHEALTH EMERGENCY ALERT from $who$medicalSegment: I need urgent assistance. $locationText Please contact me immediately. (Sent to personal contacts; local emergency services were NOT automatically called.)"
    }

    fun sendEmergencyAlerts(
        patientName: String,
        contacts: List<EmergencyContact>,
        location: Location?,
        bloodType: String? = null,
        allergies: String? = null
    ): SosDeliveryState {
        if (contacts.isEmpty()) {
            return SosDeliveryState.Failed("No emergency contacts configured. Add at least one contact before triggering SOS.")
        }

        val message = buildSosMessage(patientName, location, bloodType, allergies)
        val locationIncluded = location != null

        if (hasSmsPermission()) {
            val smsManager: SmsManager? = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
            }.getOrNull()

            if (smsManager != null) {
                var sentCount = 0
                val sentIntent = PendingIntent.getBroadcast(
                    context,
                    7701,
                    Intent(context, SmsDeliveryReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                for (contact in contacts) {
                    val sentResult = runCatching {
                        val parts = smsManager.divideMessage(message)
                        if (parts.size > 1) {
                            smsManager.sendMultipartTextMessage(
                                contact.phoneNumber,
                                null,
                                parts,
                                arrayListOf(sentIntent),
                                null
                            )
                        } else {
                            smsManager.sendTextMessage(
                                contact.phoneNumber,
                                null,
                                message,
                                sentIntent,
                                null
                            )
                        }
                    }
                    if (sentResult.isSuccess) {
                        sentCount++
                    }
                }
                if (sentCount > 0) {
                    return SosDeliveryState.Dispatched(
                        recipientCount = sentCount,
                        locationIncluded = locationIncluded,
                        deliveryMethod = "Direct SMS",
                        statusDetail = "Alert submitted to carrier for $sentCount contact(s). Emergency services (911/112) were NOT automatically called."
                    )
                }
            }
        }

        // Graceful fallback when SEND_SMS is denied or telephony is unavailable: open SMS composer Intent
        val recipients = contacts.joinToString(";") { it.phoneNumber }
        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$recipients")
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(smsIntent)
            true
        }.getOrDefault(false)

        return if (launched) {
            SosDeliveryState.Dispatched(
                recipientCount = contacts.size,
                locationIncluded = locationIncluded,
                deliveryMethod = "SMS Composer",
                statusDetail = "Direct SMS permission/telephony was unavailable, so your SMS app was opened with your pre-filled alert. Tap Send in your messaging app."
            )
        } else {
            SosDeliveryState.Failed(
                "Unable to send SMS automatically (SEND_SMS permission denied or no SMS app/telephony service found on this device)."
            )
        }
    }
}
