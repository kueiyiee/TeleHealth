package com.jetbase.telehealth.services

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.jetbase.telehealth.MainActivity
import com.jetbase.telehealth.data.Config
import com.jetbase.telehealth.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FcmService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "Refreshed FCM registration token")
        serviceScope.launch {
            runCatching {
                Repo(applicationContext).updateFcmTokenDirect(token)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"] ?: "appointment"
        val channelId = when (type) {
            "medication" -> Config.CHANNEL_MEDICATIONS
            "emergency" -> Config.CHANNEL_EMERGENCY
            "geofence" -> Config.CHANNEL_GEOFENCING
            else -> Config.CHANNEL_APPOINTMENTS
        }
        val title = message.notification?.title ?: data["title"] ?: when (type) {
            "medication" -> "Medication Reminder"
            "emergency" -> "Emergency Alert"
            "chat" -> "New Care Message"
            else -> "TeleHealth Appointment"
        }
        val body = message.notification?.body ?: data["body"] ?: "You have a TeleHealth update."
        showNotification(this, channelId, title, body, data["appointmentId"], data["chatId"])
    }

    companion object {
        private const val TAG = "TeleHealthFcm"
        const val EXTRA_APPOINTMENT_ID = "navigate_appointment_id"
        const val EXTRA_CHAT_ID = "navigate_chat_id"

        fun showNotification(
            context: Context,
            channelId: String,
            title: String,
            body: String,
            appointmentId: String? = null,
            chatId: String? = null
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    Log.w(TAG, "Skipping notification: POST_NOTIFICATIONS not granted.")
                    return
                }
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                appointmentId?.let { putExtra(EXTRA_APPOINTMENT_ID, it) }
                chatId?.let { putExtra(EXTRA_CHAT_ID, it) }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_telehealth_cross)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(
                    if (channelId == Config.CHANNEL_EMERGENCY) NotificationCompat.PRIORITY_HIGH
                    else NotificationCompat.PRIORITY_DEFAULT
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify((System.currentTimeMillis() % 100000).toInt(), notification)
        }
    }
}
