package com.jetbase.telehealth.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.jetbase.telehealth.data.Repo
import com.jetbase.telehealth.data.ApprovalRepository
import com.jetbase.telehealth.data.SecurePrefs
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.health.HealthConnectManager
import com.jetbase.telehealth.reminders.ReminderScheduler
import com.jetbase.telehealth.services.GeofencingManager
import com.jetbase.telehealth.services.SosService

object TeleHealthRoutes {
    const val HOME = "home"
    const val CARE = "care"
    const val VITALS = "vitals"
    const val LOCATOR = "locator"
    const val PROFILE = "profile"

    const val SYMPTOM_CHECKER = "symptom_checker"
    const val RECORDS = "records"
    const val REMINDERS = "reminders"
    const val CHATS = "chats"
    const val CHAT_DETAIL = "chat_detail/{chatId}"
    const val VIDEO_CALL = "video_call/{appointmentId}"
    const val SOS = "sos"

    fun chatDetail(chatId: String) = "chat_detail/$chatId"
    fun videoCall(appointmentId: String) = "video_call/$appointmentId"
}

private data class PrimaryNavDestination(
    val route: String,
    val labelResId: Int,
    val icon: ImageVector,
    val testTag: String
)

private val primaryDestinations = listOf(
    PrimaryNavDestination(TeleHealthRoutes.HOME, R.string.nav_home, Icons.Default.Home, "nav_home"),
    PrimaryNavDestination(TeleHealthRoutes.CARE, R.string.nav_care, Icons.Default.MedicalServices, "nav_care"),
    PrimaryNavDestination(TeleHealthRoutes.VITALS, R.string.nav_vitals, Icons.Default.Favorite, "nav_vitals"),
    PrimaryNavDestination(TeleHealthRoutes.LOCATOR, R.string.nav_locator, Icons.Default.LocationOn, "nav_locator"),
    PrimaryNavDestination(TeleHealthRoutes.PROFILE, R.string.nav_profile, Icons.Default.Person, "nav_profile")
)

@Composable
fun AppContent(
    repo: Repo,
    securePrefs: SecurePrefs,
    reminderScheduler: ReminderScheduler,
    healthConnectManager: HealthConnectManager,
    geofencingManager: GeofencingManager,
    sosService: SosService,
    initialAppointmentId: String? = null,
    initialChatId: String? = null
) {
    val authUser by repo.authStateFlow().collectAsStateWithLifecycle(initialValue = repo.currentUser())

    val currentUser = authUser
    if (currentUser == null) {
        AuthScreen(onAuthSuccess = {})
        return
    }

    key(currentUser.uid) {
        val factory = remember(currentUser.uid) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TeleHealthViewModel(
                        repo = repo,
                        currentUserId = currentUser.uid,
                        securePrefs = securePrefs,
                        reminderScheduler = reminderScheduler,
                        healthConnectManager = healthConnectManager,
                        geofencingManager = geofencingManager,
                        sosService = sosService
                    ) as T
                }
            }
        }
        val viewModel: TeleHealthViewModel = viewModel(
            key = "telehealth_vm_${currentUser.uid}",
            factory = factory
        )
        AuthenticatedGate(
            repo = repo,
            viewModel = viewModel,
            currentUserId = currentUser.uid,
            initialDisplayName = currentUser.displayName ?: "",
            healthConnectManager = healthConnectManager,
            securePrefs = securePrefs,
            initialAppointmentId = initialAppointmentId,
            initialChatId = initialChatId
        )
    }
}

@Composable
private fun AuthenticatedGate(
    repo: Repo,
    viewModel: TeleHealthViewModel,
    currentUserId: String,
    initialDisplayName: String,
    healthConnectManager: HealthConnectManager,
    securePrefs: SecurePrefs,
    initialAppointmentId: String?,
    initialChatId: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TeleHealthLoadingView("Loading TeleHealth account...")
            }
        }
        is UiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(48.dp))
                TeleHealthBanner(message = state.message, severity = BannerSeverity.ERROR)
                Spacer(modifier = Modifier.height(16.dp))
                TeleHealthOutlinedButton(
                    text = "Sign Out",
                    onClick = { signOutUser(credentialManager, scope, securePrefs) }
                )
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                ProfileSetupScreen(
                    initialName = initialDisplayName,
                    onSubmit = { name, role, specialty, license, bloodType, allergies ->
                        viewModel.createProfileIfNeeded(name, role, specialty, license, bloodType, allergies)
                    },
                    onSignOut = {
                        signOutUser(credentialManager, scope, securePrefs)
                    }
                )
            } else if (profile.role == "admin" && profile.accountStatus == "approved") {
                AdminReviewScreen(
                    repository = remember { ApprovalRepository() },
                    onSignOut = { signOutUser(credentialManager, scope, securePrefs) }
                )
            } else if (profile.accountStatus != "approved") {
                AccountPendingScreen(
                    accountStatus = profile.accountStatus,
                    onSignOut = { signOutUser(credentialManager, scope, securePrefs) }
                )
            } else {
                MainNavigationShell(
                    viewModel = viewModel,
                    currentUserId = currentUserId,
                    healthConnectManager = healthConnectManager,
                    onSignOut = { signOutUser(credentialManager, scope, securePrefs) },
                    initialAppointmentId = initialAppointmentId,
                    initialChatId = initialChatId
                )
            }
        }
    }
}

@Composable
private fun MainNavigationShell(
    viewModel: TeleHealthViewModel,
    currentUserId: String,
    healthConnectManager: HealthConnectManager,
    onSignOut: () -> Unit,
    initialAppointmentId: String?,
    initialChatId: String?
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val doctorsState by viewModel.doctors.collectAsStateWithLifecycle()
    val clinicsState by viewModel.clinics.collectAsStateWithLifecycle()
    val appointmentsState by viewModel.appointments.collectAsStateWithLifecycle()
    val chatsState by viewModel.chats.collectAsStateWithLifecycle()
    val recordsState by viewModel.healthRecords.collectAsStateWithLifecycle()
    val vitalsState by viewModel.vitals.collectAsStateWithLifecycle()
    val medicationsState by viewModel.medications.collectAsStateWithLifecycle()
    val contactsState by viewModel.emergencyContacts.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val geofenceStatus by viewModel.geofenceStatus.collectAsStateWithLifecycle()
    val healthConnectMessage by viewModel.healthConnectMessage.collectAsStateWithLifecycle()
    val sosState by viewModel.sosState.collectAsStateWithLifecycle()
    var showDeveloperSheet by remember { mutableStateOf(false) }

    LaunchedEffect(initialAppointmentId, initialChatId) {
        if (!initialAppointmentId.isNullOrBlank()) {
            navController.navigate(TeleHealthRoutes.videoCall(initialAppointmentId))
        } else if (!initialChatId.isNullOrBlank()) {
            navController.navigate(TeleHealthRoutes.chatDetail(initialChatId))
        }
    }

    val isPrimaryTab = primaryDestinations.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    val navigateToPrimary: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val topBarTitle = when (currentRoute) {
        TeleHealthRoutes.HOME -> "TeleHealth"
        TeleHealthRoutes.CARE -> "Care & Visits"
        TeleHealthRoutes.VITALS -> "Vitals & Health Connect"
        TeleHealthRoutes.LOCATOR -> "Clinic Locator"
        TeleHealthRoutes.PROFILE -> "Profile & Safety"
        else -> "TeleHealth"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail && isPrimaryTab) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    primaryDestinations.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        val label = stringResource(dest.labelResId)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToPrimary(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = label) },
                            label = { Text(label) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (isPrimaryTab) {
                        TeleHealthTopBar(
                            title = topBarTitle,
                            actions = {
                                IconButton(
                                    onClick = { showDeveloperSheet = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("top_bar_developer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Code,
                                        contentDescription = "Developer info"
                                    )
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail && isPrimaryTab) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            primaryDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                val label = stringResource(dest.labelResId)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToPrimary(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = TeleHealthRoutes.HOME,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(TeleHealthRoutes.HOME) {
                        HomeScreen(
                            profileState = profileState,
                            appointmentsState = appointmentsState,
                            medicationsState = medicationsState,
                            vitalsState = vitalsState,
                            clinicsState = clinicsState,
                            contactsState = contactsState,
                            onNavigateToCare = { navigateToPrimary(TeleHealthRoutes.CARE) },
                            onNavigateToSymptomChecker = { navController.navigate(TeleHealthRoutes.SYMPTOM_CHECKER) },
                            onNavigateToVitals = { navigateToPrimary(TeleHealthRoutes.VITALS) },
                            onNavigateToReminders = { navController.navigate(TeleHealthRoutes.REMINDERS) },
                            onNavigateToRecords = { navController.navigate(TeleHealthRoutes.RECORDS) },
                            onNavigateToLocator = { navigateToPrimary(TeleHealthRoutes.LOCATOR) },
                            onNavigateToChats = { navController.navigate(TeleHealthRoutes.CHATS) },
                            onNavigateToSos = { navController.navigate(TeleHealthRoutes.SOS) },
                            onNavigateToProfile = { navigateToPrimary(TeleHealthRoutes.PROFILE) },
                            onJoinVideoCall = { apptId ->
                                navController.navigate(TeleHealthRoutes.videoCall(apptId))
                            }
                        )
                    }

                    composable(TeleHealthRoutes.CARE) {
                        CareScreen(
                            doctorsState = doctorsState,
                            appointmentsState = appointmentsState,
                            statusMessage = statusMessage,
                            onClearStatus = viewModel::clearStatusMessage,
                            onBookAppointment = { doctor, slotIso, reason ->
                                viewModel.bookAppointment(doctor, slotIso, reason)
                            },
                            onCancelAppointment = { appt ->
                                viewModel.updateAppointmentStatus(
                                    appt,
                                    com.jetbase.telehealth.data.AppointmentStatus.CANCELLED
                                )
                            },
                            onOpenChatWithDoctor = { doctor, apptId ->
                                viewModel.openOrStartChat(doctor, apptId) { thread ->
                                    navController.navigate(TeleHealthRoutes.chatDetail(thread.id))
                                }
                            },
                            onJoinVideoCall = { apptId ->
                                navController.navigate(TeleHealthRoutes.videoCall(apptId))
                            }
                        )
                    }

                    composable(TeleHealthRoutes.VITALS) {
                        VitalsScreen(
                            vitalsState = vitalsState,
                            requiredHealthPermissions = healthConnectManager.requiredPermissions,
                            healthConnectMessage = healthConnectMessage,
                            onClearHealthConnectMessage = viewModel::clearHealthConnectMessage,
                            onSyncHealthConnect = { onPermsNeeded ->
                                viewModel.syncHealthConnectVitals(onPermsNeeded)
                            },
                            onAddManualVital = viewModel::addManualVital,
                            onDeleteVital = viewModel::deleteVital
                        )
                    }

                    composable(TeleHealthRoutes.LOCATOR) {
                        LocatorScreen(
                            clinicsState = clinicsState,
                            geofencingConsentGranted = preferences.geofencingConsentGranted,
                            geofenceStatus = geofenceStatus,
                            onUpdateGeofencingConsent = viewModel::updateGeofencingConsent
                        )
                    }

                    composable(TeleHealthRoutes.PROFILE) {
                        ProfileScreen(
                            profileState = profileState,
                            contactsState = contactsState,
                            preferences = preferences,
                            statusMessage = statusMessage,
                            onClearStatus = viewModel::clearStatusMessage,
                            onSaveProfile = viewModel::updateProfile,
                            onSetDarkMode = viewModel::setDarkModeOverride,
                            onSetSosCountdown = viewModel::setSosCountdownSeconds,
                            onAddEmergencyContact = viewModel::addEmergencyContact,
                            onDeleteEmergencyContact = viewModel::deleteEmergencyContact,
                            onSignOut = onSignOut
                        )
                    }

                    composable(TeleHealthRoutes.SYMPTOM_CHECKER) {
                        SymptomCheckerScreen(
                            onBackClick = { navController.popBackStack() },
                            onBookConsultation = { navigateToPrimary(TeleHealthRoutes.CARE) },
                            onOpenSos = { navController.navigate(TeleHealthRoutes.SOS) }
                        )
                    }

                    composable(TeleHealthRoutes.RECORDS) {
                        RecordsScreen(
                            recordsState = recordsState,
                            onAddRecord = viewModel::addHealthRecord,
                            onDeleteRecord = viewModel::deleteHealthRecord,
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable(TeleHealthRoutes.REMINDERS) {
                        RemindersScreen(
                            medicationsState = medicationsState,
                            statusMessage = statusMessage,
                            onClearStatus = viewModel::clearStatusMessage,
                            onSaveMedication = viewModel::saveMedication,
                            onMarkTaken = viewModel::markMedicationTaken,
                            onDeleteMedication = viewModel::deleteMedication,
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable(TeleHealthRoutes.CHATS) {
                        ChatListScreen(
                            chatsState = chatsState,
                            onBackClick = { navController.popBackStack() },
                            onOpenThread = { thread ->
                                navController.navigate(TeleHealthRoutes.chatDetail(thread.id))
                            },
                            onBrowseClinicians = { navigateToPrimary(TeleHealthRoutes.CARE) }
                        )
                    }

                    composable(
                        route = TeleHealthRoutes.CHAT_DETAIL,
                        arguments = listOf(navArgument("chatId") { type = NavType.StringType })
                    ) { entry ->
                        val chatId = entry.arguments?.getString("chatId").orEmpty()
                        val threads = (chatsState as? UiState.Success)?.data ?: emptyList()
                        val thread = threads.firstOrNull { it.id == chatId }
                        if (thread == null) {
                            Scaffold(
                                topBar = {
                                    TeleHealthTopBar(
                                        title = "Care Chat",
                                        onBackClick = { navController.popBackStack() }
                                    )
                                }
                            ) { padding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(padding),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TeleHealthLoadingView("Opening conversation...")
                                }
                            }
                        } else {
                            val messagesFlow = remember(thread.id) { viewModel.observeMessages(thread.id) }
                            ChatDetailScreen(
                                thread = thread,
                                currentUserId = currentUserId,
                                messagesFlow = messagesFlow,
                                onSendMessage = { body, onSent ->
                                    viewModel.sendChatMessage(thread, body, onSent)
                                },
                                onBackClick = { navController.popBackStack() }
                            )
                        }
                    }

                    composable(
                        route = TeleHealthRoutes.VIDEO_CALL,
                        arguments = listOf(navArgument("appointmentId") { type = NavType.StringType })
                    ) { entry ->
                        val appointmentId = entry.arguments?.getString("appointmentId").orEmpty()
                        VideoCallScreen(
                            appointmentId = appointmentId,
                            loadAppointment = viewModel::loadAuthorizedAppointment,
                            onUpdateAppointmentStatus = viewModel::updateAppointmentStatus,
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable(TeleHealthRoutes.SOS) {
                        SosScreen(
                            sosState = sosState,
                            profileState = profileState,
                            contactsState = contactsState,
                            countdownSeconds = preferences.sosCountdownSeconds,
                            onStartSos = viewModel::startSosCountdown,
                            onCancelSos = viewModel::cancelSosCountdown,
                            onResetSos = viewModel::resetSosState,
                            onOpenProfileContacts = { navigateToPrimary(TeleHealthRoutes.PROFILE) },
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showDeveloperSheet) {
        DeveloperSpotlightSheet(onDismiss = { showDeveloperSheet = false })
    }
}
