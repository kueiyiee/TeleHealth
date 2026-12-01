package com.jetbase.telehealth.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.jetbase.telehealth.data.Config
import com.jetbase.telehealth.data.VitalType
import java.time.Instant
import java.time.temporal.ChronoUnit

enum class HealthConnectAvailability {
    AVAILABLE,
    NOT_INSTALLED,
    NOT_SUPPORTED
}

data class ImportedHealthVital(
    val externalId: String,
    val vitalType: VitalType,
    val heartRateBpm: Int? = null,
    val systolicMmHg: Int? = null,
    val diastolicMmHg: Int? = null,
    val measuredAtMillis: Long,
    val sourcePackage: String
)

sealed interface HealthConnectSyncResult {
    data class Success(val readings: List<ImportedHealthVital>) : HealthConnectSyncResult
    data object PermissionsMissing : HealthConnectSyncResult
    data class Unavailable(val reason: String) : HealthConnectSyncResult
}

class HealthConnectManager(private val context: Context) {

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(BloodPressureRecord::class)
    )

    fun checkAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context.applicationContext)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.NOT_INSTALLED
            else -> HealthConnectAvailability.NOT_SUPPORTED
        }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) return null
        return runCatching { HealthConnectClient.getOrCreate(context.applicationContext) }.getOrNull()
    }

    suspend fun hasAllPermissions(): Boolean {
        val client = getClientOrNull() ?: return false
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(requiredPermissions)
        }.getOrDefault(false)
    }

    suspend fun readAuthorizedVitals(): HealthConnectSyncResult {
        val availability = checkAvailability()
        if (availability != HealthConnectAvailability.AVAILABLE) {
            return HealthConnectSyncResult.Unavailable(
                when (availability) {
                    HealthConnectAvailability.NOT_INSTALLED ->
                        "Health Connect is not installed or needs an update on this device."
                    HealthConnectAvailability.NOT_SUPPORTED ->
                        "Health Connect is not supported on this Android device."
                    else -> "Health Connect is currently unavailable."
                }
            )
        }

        val client = getClientOrNull()
            ?: return HealthConnectSyncResult.Unavailable("Unable to initialize Health Connect client.")

        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return HealthConnectSyncResult.PermissionsMissing
            }

            val endTime = Instant.now()
            val startTime = endTime.minus(Config.HEALTH_CONNECT_LOOKBACK_DAYS, ChronoUnit.DAYS)
            val imported = mutableListOf<ImportedHealthVital>()

            val hrResponse = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            hrResponse.records.forEach { record ->
                val sample = record.samples.lastOrNull() ?: return@forEach
                val bpm = sample.beatsPerMinute.toInt()
                if (bpm in 25..250) {
                    val safeId = "hc_hr_${record.metadata.id}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    imported.add(
                        ImportedHealthVital(
                            externalId = safeId.take(128),
                            vitalType = VitalType.HEART_RATE,
                            heartRateBpm = bpm,
                            measuredAtMillis = sample.time.toEpochMilli(),
                            sourcePackage = record.metadata.dataOrigin.packageName
                        )
                    )
                }
            }

            val bpResponse = client.readRecords(
                ReadRecordsRequest(
                    recordType = BloodPressureRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            bpResponse.records.forEach { record ->
                val systolic = record.systolic.inMillimetersOfMercury.toInt()
                val diastolic = record.diastolic.inMillimetersOfMercury.toInt()
                if (systolic in 50..260 && diastolic in 30..160 && systolic > diastolic) {
                    val safeId = "hc_bp_${record.metadata.id}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    imported.add(
                        ImportedHealthVital(
                            externalId = safeId.take(128),
                            vitalType = VitalType.BLOOD_PRESSURE,
                            systolicMmHg = systolic,
                            diastolicMmHg = diastolic,
                            measuredAtMillis = record.time.toEpochMilli(),
                            sourcePackage = record.metadata.dataOrigin.packageName
                        )
                    )
                }
            }

            HealthConnectSyncResult.Success(imported)
        } catch (e: Exception) {
            Log.w("HealthConnectMgr", "Failed to read Health Connect vitals: ${e.message}")
            HealthConnectSyncResult.Unavailable(
                e.localizedMessage ?: "Failed to read Health Connect data."
            )
        }
    }
}
