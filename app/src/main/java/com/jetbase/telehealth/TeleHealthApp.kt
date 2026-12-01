package com.jetbase.telehealth

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseApp
import com.jetbase.telehealth.data.Config

class TeleHealthApp : Application() {

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channels = listOf(
            NotificationChannel(
                Config.CHANNEL_APPOINTMENTS,
                "Appointments & Care Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Consultation confirmations, updates, and doctor-patient messages."
            },
            NotificationChannel(
                Config.CHANNEL_MEDICATIONS,
                "Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Scheduled daily medication reminders and follow-ups."
            },
            NotificationChannel(
                Config.CHANNEL_EMERGENCY,
                "Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Emergency SOS notifications and urgent alerts."
            },
            NotificationChannel(
                Config.CHANNEL_GEOFENCING,
                "Clinic Proximity Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Optional check-in reminders when entering or leaving nearby clinics."
            }
        )
        manager.createNotificationChannels(channels)
    }
}
