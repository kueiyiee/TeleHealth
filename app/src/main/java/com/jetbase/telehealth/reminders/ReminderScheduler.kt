package com.jetbase.telehealth.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.jetbase.telehealth.data.Config
import com.jetbase.telehealth.data.Medication
import com.jetbase.telehealth.data.Repo
import com.jetbase.telehealth.services.FcmService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

data class ReminderScheduleStatus(
    val scheduled: Boolean,
    val exactAlarmUsed: Boolean,
    val notificationPermissionMissing: Boolean,
    val batteryOptimizationActive: Boolean,
    val nextTriggerMillis: Long
)

class ReminderScheduler(private val context: Context) {

    private val alarmManager =
        context.applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun isBatteryOptimizationIgnoring(): Boolean {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun computeNextTriggerMillis(hour: Int, minute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    fun scheduleMedicationReminder(medication: Medication): ReminderScheduleStatus {
        if (!medication.active || medication.id.isBlank()) {
            cancelMedicationReminder(medication.id)
            return ReminderScheduleStatus(
                scheduled = false,
                exactAlarmUsed = false,
                notificationPermissionMissing = !hasNotificationPermission(),
                batteryOptimizationActive = !isBatteryOptimizationIgnoring(),
                nextTriggerMillis = 0L
            )
        }

        val triggerMillis = computeNextTriggerMillis(
            medication.reminderHour.toInt(),
            medication.reminderMinute.toInt()
        )
        val pendingIntent = buildPendingIntent(
            medicationId = medication.id,
            name = medication.name,
            dosage = medication.dosage,
            hour = medication.reminderHour.toInt(),
            minute = medication.reminderMinute.toInt()
        )

        val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true

        val usedExact = try {
            if (exactAllowed) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                true
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                false
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to inexact allow-while-idle: ${se.message}")
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
            false
        }

        return ReminderScheduleStatus(
            scheduled = true,
            exactAlarmUsed = usedExact,
            notificationPermissionMissing = !hasNotificationPermission(),
            batteryOptimizationActive = !isBatteryOptimizationIgnoring(),
            nextTriggerMillis = triggerMillis
        )
    }

    fun cancelMedicationReminder(medicationId: String) {
        if (medicationId.isBlank()) return
        val pendingIntent = buildPendingIntent(medicationId, "", "", 8, 0)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun syncAllActiveReminders(medications: List<Medication>) {
        medications.forEach { med ->
            if (med.active) scheduleMedicationReminder(med) else cancelMedicationReminder(med.id)
        }
    }

    private fun buildPendingIntent(
        medicationId: String,
        name: String,
        dosage: String,
        hour: Int,
        minute: Int
    ): PendingIntent {
        val intent = Intent(context.applicationContext, ReminderBroadcastReceiver::class.java).apply {
            putExtra(EXTRA_MED_ID, medicationId)
            putExtra(EXTRA_MED_NAME, name)
            putExtra(EXTRA_MED_DOSAGE, dosage)
            putExtra(EXTRA_HOUR, hour)
            putExtra(EXTRA_MINUTE, minute)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            medicationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "ReminderScheduler"
        const val EXTRA_MED_ID = "extra_med_id"
        const val EXTRA_MED_NAME = "extra_med_name"
        const val EXTRA_MED_DOSAGE = "extra_med_dosage"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
    }
}

class ReminderBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val medId = intent.getStringExtra(ReminderScheduler.EXTRA_MED_ID) ?: return
        val name = intent.getStringExtra(ReminderScheduler.EXTRA_MED_NAME) ?: "Medication"
        val dosage = intent.getStringExtra(ReminderScheduler.EXTRA_MED_DOSAGE) ?: ""
        val hour = intent.getIntExtra(ReminderScheduler.EXTRA_HOUR, 8)
        val minute = intent.getIntExtra(ReminderScheduler.EXTRA_MINUTE, 0)

        FcmService.showNotification(
            context = context,
            channelId = Config.CHANNEL_MEDICATIONS,
            title = "Medication Reminder: $name",
            body = if (dosage.isNotBlank()) "Scheduled dose: $dosage. Open TeleHealth to log adherence."
            else "Time for your scheduled medication."
        )

        // Schedule next day's reminder automatically
        val scheduler = ReminderScheduler(context)
        scheduler.scheduleMedicationReminder(
            Medication(
                id = medId,
                name = name,
                dosage = dosage,
                reminderHour = hour.toLong(),
                reminderMinute = minute.toLong(),
                active = true
            )
        )
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val uid = Firebase.auth.currentUser?.uid ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = Repo(context.applicationContext)
                val meds = repo.observeMedications(uid).first()
                ReminderScheduler(context.applicationContext).syncAllActiveReminders(meds)
            } catch (e: Exception) {
                Log.w("BootCompletedReceiver", "Failed to restore reminders on boot: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
