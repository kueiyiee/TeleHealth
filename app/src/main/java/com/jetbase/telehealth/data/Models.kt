package com.jetbase.telehealth.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val wireValue: String, val label: String) {
    PATIENT("patient", "Patient"),
    DOCTOR("doctor", "Doctor");

    companion object {
        fun fromWire(value: String?): UserRole =
            entries.firstOrNull { it.wireValue == value } ?: PATIENT
    }
}

enum class AppointmentStatus(val wireValue: String, val label: String) {
    SCHEDULED("scheduled", "Scheduled"),
    IN_PROGRESS("in_progress", "In Progress"),
    COMPLETED("completed", "Completed"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        fun fromWire(value: String?): AppointmentStatus =
            entries.firstOrNull { it.wireValue == value } ?: SCHEDULED
    }
}

enum class HealthRecordType(val wireValue: String, val label: String) {
    LAB_RESULT("lab_result", "Lab Result"),
    PRESCRIPTION("prescription", "Prescription"),
    VISIT_SUMMARY("visit_summary", "Visit Summary"),
    IMAGING("imaging", "Imaging"),
    UPLOADED_DOCUMENT("uploaded_document", "Uploaded Document");

    companion object {
        fun fromWire(value: String?): HealthRecordType =
            entries.firstOrNull { it.wireValue == value } ?: LAB_RESULT
    }
}

enum class VitalType(val wireValue: String, val label: String) {
    HEART_RATE("heart_rate", "Heart Rate"),
    BLOOD_PRESSURE("blood_pressure", "Blood Pressure");

    companion object {
        fun fromWire(value: String?): VitalType =
            entries.firstOrNull { it.wireValue == value } ?: HEART_RATE
    }
}

enum class FacilityType(val wireValue: String, val label: String) {
    CLINIC("clinic", "Clinic"),
    HOSPITAL("hospital", "Hospital"),
    PHARMACY("pharmacy", "Pharmacy");

    companion object {
        fun fromWire(value: String?): FacilityType =
            entries.firstOrNull { it.wireValue == value } ?: CLINIC
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val role: String = UserRole.PATIENT.wireValue,
    val doctorVerified: Boolean = false,
    val accountStatus: String = "pending",
    val approvalStatus: String = "pending",
    val specialty: String? = null,
    val licenseNumber: String? = null,
    val phone: String? = null,
    val dateOfBirth: String? = null,
    val bloodType: String? = null,
    val allergies: String? = null,
    val notificationsEnabled: Boolean = true,
    val geofencingEnabled: Boolean = false,
    val fcmToken: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = UserRole.fromWire(role)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "displayName" to displayName.trim().take(80),
        "email" to email?.trim()?.take(120),
        "role" to role,
        "doctorVerified" to false,
        "accountStatus" to "pending",
        "approvalStatus" to "pending",
        "specialty" to specialty?.trim()?.take(80),
        "licenseNumber" to licenseNumber?.trim()?.take(60),
        "phone" to phone?.trim()?.take(30),
        "dateOfBirth" to dateOfBirth?.trim()?.take(20),
        "bloodType" to bloodType?.trim()?.take(10),
        "allergies" to allergies?.trim()?.take(300),
        "notificationsEnabled" to notificationsEnabled,
        "geofencingEnabled" to geofencingEnabled,
        "fcmToken" to fcmToken,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class Doctor(
    @DocumentId val id: String = "",
    val doctorId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val specialty: String = "",
    val bio: String = "",
    val clinicId: String = "",
    val clinicName: String = "",
    val yearsExperience: Long = 0L,
    val consultationFeeUsd: Double = 0.0,
    val availableSlots: List<String> = emptyList(),
    val verified: Boolean = false,
    val demoData: Boolean = false,
    val rating: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Clinic(
    @DocumentId val id: String = "",
    val name: String = "",
    val facilityType: String = FacilityType.CLINIC.wireValue,
    val address: String = "",
    val phone: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val hours: String = "",
    val geofenceRadiusMeters: Long = 150L,
    val demoData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val type: FacilityType get() = FacilityType.fromWire(facilityType)
}

@Keep
@IgnoreExtraProperties
data class Appointment(
    @DocumentId val id: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val doctorId: String = "",
    val doctorUserId: String = "",
    val doctorName: String = "",
    val specialty: String = "",
    val slotIso: String = "",
    val slotKey: String = "",
    val reason: String = "",
    val status: String = AppointmentStatus.SCHEDULED.wireValue,
    val meetingRoomId: String = "",
    val participantUids: List<String> = emptyList(),
    val demoConsultation: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val appointmentStatus: AppointmentStatus get() = AppointmentStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val appointmentId: String? = null,
    val patientId: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val patientName: String = "",
    val participantUids: List<String> = emptyList(),
    val lastMessage: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HealthRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val recordType: String = HealthRecordType.LAB_RESULT.wireValue,
    val providerName: String = "",
    val source: String = "",
    val summary: String = "",
    val recordedDate: String = "",
    val attachmentUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val type: HealthRecordType get() = HealthRecordType.fromWire(recordType)
}

@Keep
@IgnoreExtraProperties
data class VitalReading(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vitalType: String = VitalType.HEART_RATE.wireValue,
    val heartRateBpm: Long? = null,
    val systolicMmHg: Long? = null,
    val diastolicMmHg: Long? = null,
    val source: String = "Manual Entry",
    val measuredAtMillis: Long = 0L,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val type: VitalType get() = VitalType.fromWire(vitalType)
}

@Keep
@IgnoreExtraProperties
data class Medication(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val dosage: String = "",
    val frequency: String = "",
    val reminderHour: Long = 8L,
    val reminderMinute: Long = 0L,
    val startDate: String = "",
    val endDate: String? = null,
    val active: Boolean = true,
    val instructions: String? = null,
    val lastTakenAtMillis: Long? = null,
    val adherenceCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmergencyContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val relationship: String = "",
    val phoneNumber: String = "",
    val primaryContact: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class SymptomUrgency(val label: String) {
    SELF_CARE("Self-Care & Monitor"),
    SCHEDULE_CLINICIAN("Schedule Telehealth Visit"),
    URGENT_CARE("Seek Prompt In-Person Care"),
    EMERGENCY_CALL("Urgent Emergency Warning")
}

data class SymptomAssessmentResult(
    val urgency: SymptomUrgency,
    val summary: String,
    val recommendations: List<String>,
    val disclaimer: String
)

object TeleHealthValidators {
    val BLOOD_GROUPS = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")
    private val safeIdRegex = Regex("^[a-zA-Z0-9_\\-]+$")
    private val phoneRegex = Regex("^[+0-9()\\-\\s]{5,30}$")

    fun buildSlotKey(doctorId: String, slotIso: String): String {
        val raw = "${doctorId}_${slotIso}".replace(":", "_").replace(" ", "_")
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
    }

    fun buildChatId(patientId: String, doctorId: String): String {
        val raw = "chat_${patientId}_${doctorId}"
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
    }

    fun buildMeetingRoomId(appointmentId: String): String {
        val clean = appointmentId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        return "${Config.MEETING_ROOM_PREFIX}_${clean}".take(128)
    }

    fun isValidId(id: String): Boolean = id.length in 1..128 && safeIdRegex.matches(id)

    fun validateVitalInput(
        vitalType: VitalType,
        heartRateBpm: Int?,
        systolicMmHg: Int?,
        diastolicMmHg: Int?
    ): String? {
        return when (vitalType) {
            VitalType.HEART_RATE -> {
                when {
                    heartRateBpm == null -> "Enter a heart rate in BPM."
                    heartRateBpm !in 25..250 -> "Heart rate must be between 25 and 250 bpm."
                    else -> null
                }
            }
            VitalType.BLOOD_PRESSURE -> {
                when {
                    systolicMmHg == null || diastolicMmHg == null ->
                        "Enter both systolic and diastolic blood pressure values."
                    systolicMmHg !in 50..260 -> "Systolic pressure must be between 50 and 260 mmHg."
                    diastolicMmHg !in 30..160 -> "Diastolic pressure must be between 30 and 160 mmHg."
                    diastolicMmHg >= systolicMmHg -> "Systolic value must exceed diastolic value."
                    else -> null
                }
            }
        }
    }

    fun validateMedicationInput(
        name: String,
        dosage: String,
        frequency: String,
        hour: Int,
        minute: Int,
        startDate: String
    ): String? = when {
        name.trim().isEmpty() || name.trim().length > 100 -> "Medication name must be 1–100 characters."
        dosage.trim().isEmpty() || dosage.trim().length > 60 -> "Dosage must be 1–60 characters."
        frequency.trim().isEmpty() || frequency.trim().length > 60 -> "Frequency must be 1–60 characters."
        hour !in 0..23 || minute !in 0..59 -> "Reminder time is invalid."
        startDate.trim().length < 4 -> "Start date is required."
        else -> null
    }

    fun validateEmergencyContact(
        name: String,
        relationship: String,
        phoneNumber: String
    ): String? = when {
        name.trim().isEmpty() || name.trim().length > 80 -> "Contact name must be 1–80 characters."
        relationship.trim().isEmpty() || relationship.trim().length > 50 -> "Relationship is required."
        !phoneRegex.matches(phoneNumber.trim()) -> "Enter a valid phone number (5–30 characters)."
        else -> null
    }

    fun validateHealthRecord(
        title: String,
        providerName: String,
        recordedDate: String,
        summary: String
    ): String? = when {
        title.trim().isEmpty() || title.trim().length > 120 -> "Record title must be 1–120 characters."
        providerName.trim().isEmpty() || providerName.trim().length > 100 -> "Provider or clinic name is required."
        recordedDate.trim().length < 4 -> "Recorded date is required."
        summary.trim().length > 1000 -> "Summary must be 1000 characters or fewer."
        else -> null
    }

    fun validateAppointmentBooking(
        doctorId: String,
        slotIso: String,
        reason: String
    ): String? = when {
        doctorId.isBlank() -> "Please select a clinician."
        slotIso.isBlank() -> "Please select an available time slot."
        reason.trim().isEmpty() || reason.trim().length > 300 -> "Consultation reason must be 1–300 characters."
        else -> null
    }

    fun evaluateSymptoms(
        selectedSymptoms: Set<String>,
        redFlags: Set<String>,
        durationLabel: String,
        severity: Int
    ): SymptomAssessmentResult {
        val disclaimer =
            "Important: This guided check does not provide a medical diagnosis and does not replace evaluation by a licensed clinician."

        if (redFlags.isNotEmpty()) {
            return SymptomAssessmentResult(
                urgency = SymptomUrgency.EMERGENCY_CALL,
                summary = "Potential warning signs selected (${redFlags.joinToString(", ")}). Seek immediate in-person emergency medical attention.",
                recommendations = listOf(
                    "Call your local emergency number immediately or go to the nearest emergency department.",
                    "Do not drive yourself if experiencing chest pain, severe shortness of breath, fainting, or neurological weakness.",
                    "You can also use the Emergency SOS screen to alert your saved personal contacts."
                ),
                disclaimer = disclaimer
            )
        }

        if (severity >= 8 || (severity >= 6 && durationLabel == "More than 7 days")) {
            return SymptomAssessmentResult(
                urgency = SymptomUrgency.URGENT_CARE,
                summary = "Reported symptom severity ($severity/10) over $durationLabel warrants prompt clinical evaluation.",
                recommendations = listOf(
                    "Visit an urgent care clinic today or schedule a same-day medical evaluation.",
                    "Monitor your temperature, heart rate, and blood pressure in Vitals.",
                    "Seek emergency care immediately if breathing difficulty, chest pain, or confusion develops."
                ),
                disclaimer = disclaimer
            )
        }

        if (severity >= 4 || selectedSymptoms.size >= 2 || durationLabel != "Less than 24 hours") {
            return SymptomAssessmentResult(
                urgency = SymptomUrgency.SCHEDULE_CLINICIAN,
                summary = "Your symptoms (${selectedSymptoms.joinToString(", ").ifEmpty { "general discomfort" }}) can be reviewed in a TeleHealth consultation.",
                recommendations = listOf(
                    "Book a video or chat consultation with a clinician in the Care tab.",
                    "Record current vitals (heart rate / blood pressure) beforehand to share with your clinician.",
                    "Escalate to urgent care if symptoms worsen rapidly."
                ),
                disclaimer = disclaimer
            )
        }

        return SymptomAssessmentResult(
            urgency = SymptomUrgency.SELF_CARE,
            summary = "Mild, short-duration symptoms reported ($severity/10 for $durationLabel).",
            recommendations = listOf(
                "Rest, stay hydrated, and monitor symptoms over the next 24–48 hours.",
                "Track any new symptoms or vital sign changes in TeleHealth.",
                "Book a clinician appointment if symptoms persist or intensify."
            ),
            disclaimer = disclaimer
        )
    }
}

object DemoFallbackCatalog {
    val clinics: List<Clinic> = listOf(
        Clinic(
            id = "demo_clinic_greenwood",
            name = "Greenwood Family Care Clinic (Demo)",
            facilityType = FacilityType.CLINIC.wireValue,
            address = "420 Oakridge Ave, Suite 200",
            phone = "+1-555-0101",
            latitude = 37.7749,
            longitude = -122.4194,
            hours = "Mon-Sat 08:00 - 20:00",
            geofenceRadiusMeters = 150L,
            demoData = true
        ),
        Clinic(
            id = "demo_hospital_bayview",
            name = "Bayview General Medical Center (Demo)",
            facilityType = FacilityType.HOSPITAL.wireValue,
            address = "1100 Harbor Blvd",
            phone = "+1-555-0144",
            latitude = 37.7812,
            longitude = -122.4098,
            hours = "Open 24 Hours (Emergency & Outpatient)",
            geofenceRadiusMeters = 200L,
            demoData = true
        ),
        Clinic(
            id = "demo_pharmacy_cedar",
            name = "Cedar Health Pharmacy (Demo)",
            facilityType = FacilityType.PHARMACY.wireValue,
            address = "85 Market St, Ground Floor",
            phone = "+1-555-0199",
            latitude = 37.7897,
            longitude = -122.4014,
            hours = "Daily 07:30 - 22:00",
            geofenceRadiusMeters = 150L,
            demoData = true
        )
    )

    val doctors: List<Doctor> = listOf(
        Doctor(
            id = "demo_doc_elena_rostova",
            doctorId = "demo_doc_elena_rostova",
            userId = "",
            fullName = "Dr. Elena Rostova, MD (Demo)",
            specialty = "Primary Care",
            bio = "Demonstration clinician profile for preventive primary care and general telehealth triage.",
            clinicId = "demo_clinic_greenwood",
            clinicName = "Greenwood Family Care Clinic (Demo)",
            yearsExperience = 11L,
            consultationFeeUsd = 65.0,
            availableSlots = listOf("2026-12-01T09:00", "2026-12-01T11:30", "2026-12-02T14:00"),
            verified = false,
            demoData = true,
            rating = 4.9
        ),
        Doctor(
            id = "demo_doc_marcus_chen",
            doctorId = "demo_doc_marcus_chen",
            userId = "",
            fullName = "Dr. Marcus Chen, MD (Demo)",
            specialty = "Cardiology",
            bio = "Demonstration clinician profile focused on blood pressure and heart rate follow-ups.",
            clinicId = "demo_hospital_bayview",
            clinicName = "Bayview General Medical Center (Demo)",
            yearsExperience = 14L,
            consultationFeeUsd = 95.0,
            availableSlots = listOf("2026-12-01T10:30", "2026-12-02T09:30", "2026-12-03T15:30"),
            verified = false,
            demoData = true,
            rating = 4.8
        ),
        Doctor(
            id = "demo_doc_amara_okafor",
            doctorId = "demo_doc_amara_okafor",
            userId = "",
            fullName = "Dr. Amara Okafor, MD (Demo)",
            specialty = "Pediatrics & Family",
            bio = "Demonstration clinician profile covering family wellness and routine follow-ups.",
            clinicId = "demo_clinic_greenwood",
            clinicName = "Greenwood Family Care Clinic (Demo)",
            yearsExperience = 9L,
            consultationFeeUsd = 70.0,
            availableSlots = listOf("2026-12-01T13:00", "2026-12-02T11:00", "2026-12-04T09:00"),
            verified = false,
            demoData = true,
            rating = 4.9
        )
    )
}
