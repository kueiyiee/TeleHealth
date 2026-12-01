package com.jetbase.telehealth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.jetbase.telehealth.data.Appointment
import com.jetbase.telehealth.data.AppointmentStatus
import com.jetbase.telehealth.data.ChatMessage
import com.jetbase.telehealth.data.ChatThread
import com.jetbase.telehealth.data.Clinic
import com.jetbase.telehealth.data.Doctor
import com.jetbase.telehealth.data.EmergencyContact
import com.jetbase.telehealth.data.HealthRecord
import com.jetbase.telehealth.data.HealthRecordType
import com.jetbase.telehealth.data.Medication
import com.jetbase.telehealth.data.Repo
import com.jetbase.telehealth.data.SecurePrefs
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.data.UserAppPreferences
import com.jetbase.telehealth.data.UserProfile
import com.jetbase.telehealth.data.UserRole
import com.jetbase.telehealth.data.VitalReading
import com.jetbase.telehealth.data.VitalType
import com.jetbase.telehealth.health.HealthConnectManager
import com.jetbase.telehealth.health.HealthConnectSyncResult
import com.jetbase.telehealth.reminders.ReminderScheduler
import com.jetbase.telehealth.services.GeofenceSyncResult
import com.jetbase.telehealth.services.GeofencingManager
import com.jetbase.telehealth.services.SosDeliveryState
import com.jetbase.telehealth.services.SosService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TeleHealthViewModel(
    private val repo: Repo,
    private val currentUserId: String,
    private val securePrefs: SecurePrefs,
    private val reminderScheduler: ReminderScheduler,
    private val healthConnectManager: HealthConnectManager,
    private val geofencingManager: GeofencingManager,
    private val sosService: SosService
) : ViewModel() {

    val preferences: StateFlow<UserAppPreferences> = securePrefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserAppPreferences())

    val userProfile: StateFlow<UiState<UserProfile?>> = repo.observeUserProfile(currentUserId)
        .toUiStateFlow("Failed to load profile")

    val doctors: StateFlow<UiState<List<Doctor>>> = repo.observeDoctors()
        .toUiStateFlow("Failed to load doctors")

    val clinics: StateFlow<UiState<List<Clinic>>> = repo.observeClinics()
        .toUiStateFlow("Failed to load healthcare facilities")

    val appointments: StateFlow<UiState<List<Appointment>>> = repo.observeAppointments(currentUserId)
        .toUiStateFlow("Failed to load appointments")

    val chats: StateFlow<UiState<List<ChatThread>>> = repo.observeChats(currentUserId)
        .toUiStateFlow("Failed to load conversations")

    val healthRecords: StateFlow<UiState<List<HealthRecord>>> = repo.observeHealthRecords(currentUserId)
        .toUiStateFlow("Failed to load medical records")

    val vitals: StateFlow<UiState<List<VitalReading>>> = repo.observeVitals(currentUserId)
        .toUiStateFlow("Failed to load vitals")

    val medications: StateFlow<UiState<List<Medication>>> = repo.observeMedications(currentUserId)
        .toUiStateFlow("Failed to load medications")

    val emergencyContacts: StateFlow<UiState<List<EmergencyContact>>> = repo.observeEmergencyContacts(currentUserId)
        .toUiStateFlow("Failed to load emergency contacts")

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _geofenceStatus = MutableStateFlow<GeofenceSyncResult>(GeofenceSyncResult.ConsentRequired)
    val geofenceStatus: StateFlow<GeofenceSyncResult> = _geofenceStatus.asStateFlow()

    private val _healthConnectMessage = MutableStateFlow<String?>(null)
    val healthConnectMessage: StateFlow<String?> = _healthConnectMessage.asStateFlow()

    private val _sosState = MutableStateFlow<SosDeliveryState>(SosDeliveryState.Idle)
    val sosState: StateFlow<SosDeliveryState> = _sosState.asStateFlow()

    private var sosJob: Job? = null

    init {
        viewModelScope.launch {
            repo.syncFcmToken()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearHealthConnectMessage() {
        _healthConnectMessage.value = null
    }

    fun observeMessages(chatId: String): Flow<UiState<List<ChatMessage>>> =
        repo.observeChatMessages(chatId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load messages"))
            }

    fun createProfileIfNeeded(
        displayName: String,
        role: UserRole,
        specialty: String? = null,
        licenseNumber: String? = null,
        bloodType: String? = null,
        allergies: String? = null
    ) {
        viewModelScope.launch {
            val result = repo.ensureUserProfile(displayName, role, specialty, licenseNumber, bloodType, allergies)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save profile."
            }
        }
    }

    fun updateProfile(
        displayName: String,
        phone: String?,
        dateOfBirth: String?,
        bloodType: String?,
        allergies: String?,
        specialty: String?,
        licenseNumber: String?,
        notificationsEnabled: Boolean,
        geofencingEnabled: Boolean
    ) {
        viewModelScope.launch {
            securePrefs.setNotificationsEnabled(notificationsEnabled)
            securePrefs.setGeofencingConsent(geofencingEnabled)
            val result = repo.updateUserProfile(
                userId = currentUserId,
                displayName = displayName,
                phone = phone,
                dateOfBirth = dateOfBirth,
                bloodType = bloodType,
                allergies = allergies,
                specialty = specialty,
                licenseNumber = licenseNumber,
                notificationsEnabled = notificationsEnabled,
                geofencingEnabled = geofencingEnabled
            )
            _statusMessage.value = if (result.isSuccess) {
                "Profile settings saved."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update profile."
            }
        }
    }

    fun setDarkModeOverride(enabled: Boolean?) {
        viewModelScope.launch {
            securePrefs.setDarkModeOverride(enabled)
        }
    }

    fun setSosCountdownSeconds(seconds: Int) {
        viewModelScope.launch {
            securePrefs.setSosCountdownSeconds(seconds)
        }
    }

    fun bookAppointment(
        doctor: Doctor,
        slotIso: String,
        reason: String,
        onBooked: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val profileName = (userProfile.value as? UiState.Success)?.data?.displayName ?: "Patient"
            val result = repo.bookAppointment(profileName, doctor, slotIso, reason)
            result.onSuccess { apptId ->
                _statusMessage.value = "Appointment booked with ${doctor.fullName}."
                onBooked(apptId)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Unable to book appointment."
            }
        }
    }

    fun updateAppointmentStatus(appointment: Appointment, newStatus: AppointmentStatus) {
        viewModelScope.launch {
            val result = repo.updateAppointmentStatus(appointment, newStatus)
            _statusMessage.value = if (result.isSuccess) {
                "Appointment updated to ${newStatus.label}."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update appointment."
            }
        }
    }

    suspend fun loadAuthorizedAppointment(appointmentId: String): Result<Appointment?> {
        return repo.getAppointmentById(appointmentId)
    }

    fun openOrStartChat(doctor: Doctor, appointmentId: String? = null, onOpened: (ChatThread) -> Unit) {
        viewModelScope.launch {
            val profileName = (userProfile.value as? UiState.Success)?.data?.displayName ?: "Patient"
            val result = repo.getOrCreateChatThread(doctor, profileName, appointmentId)
            result.onSuccess { onOpened(it) }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Unable to open conversation." }
        }
    }

    fun sendChatMessage(thread: ChatThread, body: String, onSent: () -> Unit = {}) {
        viewModelScope.launch {
            val senderName = (userProfile.value as? UiState.Success)?.data?.displayName ?: "TeleHealth User"
            val result = repo.sendChatMessage(thread, senderName, body)
            if (result.isSuccess) {
                onSent()
            } else {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to send message."
            }
        }
    }

    fun addHealthRecord(
        title: String,
        recordType: HealthRecordType,
        providerName: String,
        source: String,
        summary: String,
        recordedDate: String,
        attachmentUri: String?
    ) {
        viewModelScope.launch {
            val result = repo.addHealthRecord(
                title = title,
                recordType = recordType,
                providerName = providerName,
                source = source,
                summary = summary,
                recordedDate = recordedDate,
                attachmentUri = attachmentUri
            )
            _statusMessage.value = if (result.isSuccess) {
                "Medical record added securely."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to save record."
            }
        }
    }

    fun deleteHealthRecord(recordId: String) {
        viewModelScope.launch {
            val result = repo.deleteHealthRecord(recordId)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete record."
            }
        }
    }

    fun addManualVital(
        vitalType: VitalType,
        heartRateBpm: Int?,
        systolicMmHg: Int?,
        diastolicMmHg: Int?,
        notes: String?
    ) {
        viewModelScope.launch {
            val result = repo.saveVitalReading(
                vitalType = vitalType,
                heartRateBpm = heartRateBpm,
                systolicMmHg = systolicMmHg,
                diastolicMmHg = diastolicMmHg,
                source = "Manual Entry",
                measuredAtMillis = System.currentTimeMillis(),
                notes = notes
            )
            _statusMessage.value = if (result.isSuccess) {
                "Vital measurement saved."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to save vital."
            }
        }
    }

    fun deleteVital(vitalId: String) {
        viewModelScope.launch {
            val result = repo.deleteVitalReading(vitalId)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Unable to delete vital."
            }
        }
    }

    fun syncHealthConnectVitals(onPermissionsNeeded: () -> Unit) {
        viewModelScope.launch {
            when (val syncResult = healthConnectManager.readAuthorizedVitals()) {
                is HealthConnectSyncResult.PermissionsMissing -> onPermissionsNeeded()
                is HealthConnectSyncResult.Unavailable -> _healthConnectMessage.value = syncResult.reason
                is HealthConnectSyncResult.Success -> {
                    if (syncResult.readings.isEmpty()) {
                        _healthConnectMessage.value = "Connected to Health Connect. No heart rate or blood pressure records found in the past 14 days."
                    } else {
                        var importedCount = 0
                        syncResult.readings.forEach { reading ->
                            val saveResult = repo.saveVitalReading(
                                vitalType = reading.vitalType,
                                heartRateBpm = reading.heartRateBpm,
                                systolicMmHg = reading.systolicMmHg,
                                diastolicMmHg = reading.diastolicMmHg,
                                source = "Health Connect (${reading.sourcePackage})",
                                measuredAtMillis = reading.measuredAtMillis,
                                notes = "Imported from Health Connect",
                                deterministicDocId = reading.externalId
                            )
                            if (saveResult.isSuccess) importedCount++
                        }
                        _healthConnectMessage.value = "Synced $importedCount vital reading(s) from Health Connect."
                    }
                }
            }
        }
    }

    fun saveMedication(
        existingId: String?,
        name: String,
        dosage: String,
        frequency: String,
        reminderHour: Int,
        reminderMinute: Int,
        startDate: String,
        endDate: String?,
        active: Boolean,
        instructions: String?
    ) {
        viewModelScope.launch {
            val result = repo.saveMedication(
                existingId = existingId,
                name = name,
                dosage = dosage,
                frequency = frequency,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                startDate = startDate,
                endDate = endDate,
                active = active,
                instructions = instructions
            )
            result.onSuccess { medId ->
                val status = reminderScheduler.scheduleMedicationReminder(
                    Medication(
                        id = medId,
                        userId = currentUserId,
                        name = name,
                        dosage = dosage,
                        frequency = frequency,
                        reminderHour = reminderHour.toLong(),
                        reminderMinute = reminderMinute.toLong(),
                        startDate = startDate,
                        endDate = endDate,
                        active = active,
                        instructions = instructions
                    )
                )
                _statusMessage.value = when {
                    !active -> "Medication saved (reminder paused)."
                    status.notificationPermissionMissing -> "Medication saved. Enable notification permission to receive alerts."
                    !status.exactAlarmUsed -> "Medication saved with battery-aware reminder schedule."
                    else -> "Medication saved & daily reminder scheduled."
                }
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save medication."
            }
        }
    }

    fun markMedicationTaken(medication: Medication) {
        viewModelScope.launch {
            val result = repo.markMedicationTaken(medication)
            _statusMessage.value = if (result.isSuccess) {
                "Logged dose of ${medication.name}."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to log dose."
            }
        }
    }

    fun deleteMedication(medicationId: String) {
        viewModelScope.launch {
            reminderScheduler.cancelMedicationReminder(medicationId)
            val result = repo.deleteMedication(medicationId)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete medication."
            }
        }
    }

    fun addEmergencyContact(name: String, relationship: String, phoneNumber: String, primaryContact: Boolean) {
        viewModelScope.launch {
            val result = repo.saveEmergencyContact(name, relationship, phoneNumber, primaryContact)
            _statusMessage.value = if (result.isSuccess) {
                "Emergency contact saved."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to save emergency contact."
            }
        }
    }

    fun deleteEmergencyContact(contactId: String) {
        viewModelScope.launch {
            val result = repo.deleteEmergencyContact(contactId)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete contact."
            }
        }
    }

    fun updateGeofencingConsent(granted: Boolean, clinicList: List<Clinic>) {
        viewModelScope.launch {
            securePrefs.setGeofencingConsent(granted)
            _geofenceStatus.value = geofencingManager.registerClinicGeofences(clinicList, granted)
        }
    }

    fun refreshGeofencesIfConsented(clinicList: List<Clinic>) {
        viewModelScope.launch {
            val consented = preferences.value.geofencingConsentGranted
            _geofenceStatus.value = geofencingManager.registerClinicGeofences(clinicList, consented)
        }
    }

    fun startSosCountdown() {
        val contacts = (emergencyContacts.value as? UiState.Success)?.data.orEmpty()
        if (contacts.isEmpty()) {
            _sosState.value = SosDeliveryState.Failed("Please add at least one emergency contact before activating SOS.")
            return
        }
        sosJob?.cancel()
        val totalSeconds = preferences.value.sosCountdownSeconds
        sosJob = viewModelScope.launch {
            for (remaining in totalSeconds downTo 1) {
                _sosState.value = SosDeliveryState.Countdown(remaining)
                delay(1000L)
            }
            _sosState.value = SosDeliveryState.AcquiringLocation
            val location = sosService.fetchCurrentLocationOrNull()
            val profile = (userProfile.value as? UiState.Success)?.data
            val patientName = profile?.displayName ?: "TeleHealth User"
            _sosState.value = sosService.sendEmergencyAlerts(
                patientName = patientName,
                contacts = contacts,
                location = location,
                bloodType = profile?.bloodType,
                allergies = profile?.allergies
            )
        }
    }

    fun cancelSosCountdown() {
        sosJob?.cancel()
        sosJob = null
        _sosState.value = SosDeliveryState.Cancelled()
    }

    fun resetSosState() {
        sosJob?.cancel()
        sosJob = null
        _sosState.value = SosDeliveryState.Idle
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
