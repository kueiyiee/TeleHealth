package com.jetbase.telehealth.data

import com.example.BuildConfig

object Config {
    const val APP_NAME = "TeleHealth"
    const val JITSI_SERVER_URL = "https://meet.jit.si"
    const val MEETING_ROOM_PREFIX = "TeleHealthConsult"

    const val CHANNEL_APPOINTMENTS = "telehealth_appointments"
    const val CHANNEL_MEDICATIONS = "telehealth_medications"
    const val CHANNEL_EMERGENCY = "telehealth_emergency"
    const val CHANNEL_GEOFENCING = "telehealth_geofencing"

    const val DEFAULT_SOS_COUNTDOWN_SECONDS = 5
    const val HEALTH_CONNECT_LOOKBACK_DAYS = 14L
    const val DEFAULT_GEOFENCE_RADIUS_METERS = 150f

    const val COLLECTION_USERS = "users"
    const val COLLECTION_DOCTORS = "doctors"
    const val COLLECTION_CLINICS = "clinics"
    const val COLLECTION_DOCTOR_SLOTS = "doctor_slots"
    const val COLLECTION_APPOINTMENTS = "appointments"
    const val COLLECTION_CHATS = "chats"
    const val SUBCOLLECTION_MESSAGES = "messages"
    const val COLLECTION_HEALTH_RECORDS = "health_records"
    const val COLLECTION_VITALS = "vitals"
    const val COLLECTION_MEDICATIONS = "medications"
    const val COLLECTION_EMERGENCY_CONTACTS = "emergency_contacts"

    val mapsApiKey: String
        get() = BuildConfig.MAPS_API_KEY

    fun hasMapsApiKey(): Boolean {
        val key = mapsApiKey.trim()
        return key.isNotEmpty() && key != "YOUR_GOOGLE_MAPS_API_KEY"
    }
}
