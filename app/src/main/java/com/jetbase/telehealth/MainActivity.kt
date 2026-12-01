package com.jetbase.telehealth

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jetbase.telehealth.data.Repo
import com.jetbase.telehealth.data.SecurePrefs
import com.jetbase.telehealth.data.UserAppPreferences
import com.jetbase.telehealth.health.HealthConnectManager
import com.jetbase.telehealth.reminders.ReminderScheduler
import com.jetbase.telehealth.services.FcmService
import com.jetbase.telehealth.services.GeofencingManager
import com.jetbase.telehealth.services.SosService
import com.jetbase.telehealth.ui.AppContent
import com.jetbase.telehealth.ui.TeleHealthTheme

class MainActivity : ComponentActivity() {

    private var deepLinkAppointmentId by mutableStateOf<String?>(null)
    private var deepLinkChatId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readDeepLinks(intent)

        val appContext = applicationContext
        val securePrefs = SecurePrefs(appContext)
        val repo = Repo(appContext)
        val reminderScheduler = ReminderScheduler(appContext)
        val healthConnectManager = HealthConnectManager(appContext)
        val geofencingManager = GeofencingManager(appContext)
        val sosService = SosService(appContext)

        setContent {
            val prefs by securePrefs.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = UserAppPreferences()
            )
            val useDarkTheme = prefs.darkModeOverride ?: isSystemInDarkTheme()

            TeleHealthTheme(darkTheme = useDarkTheme) {
                AppContent(
                    repo = repo,
                    securePrefs = securePrefs,
                    reminderScheduler = reminderScheduler,
                    healthConnectManager = healthConnectManager,
                    geofencingManager = geofencingManager,
                    sosService = sosService,
                    initialAppointmentId = deepLinkAppointmentId,
                    initialChatId = deepLinkChatId
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readDeepLinks(intent)
    }

    private fun readDeepLinks(intent: Intent?) {
        deepLinkAppointmentId = intent?.getStringExtra(FcmService.EXTRA_APPOINTMENT_ID)
        deepLinkChatId = intent?.getStringExtra(FcmService.EXTRA_CHAT_ID)
    }
}
