package com.jetbase.telehealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContactEmergency
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jetbase.telehealth.data.Appointment
import com.jetbase.telehealth.data.AppointmentStatus
import com.jetbase.telehealth.data.Clinic
import com.jetbase.telehealth.data.EmergencyContact
import com.jetbase.telehealth.data.Medication
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.data.UserProfile
import com.jetbase.telehealth.data.UserRole
import com.jetbase.telehealth.data.VitalReading
import com.jetbase.telehealth.data.VitalType

@Composable
fun HomeScreen(
    profileState: UiState<UserProfile?>,
    appointmentsState: UiState<List<Appointment>>,
    medicationsState: UiState<List<Medication>>,
    vitalsState: UiState<List<VitalReading>>,
    clinicsState: UiState<List<Clinic>>,
    contactsState: UiState<List<EmergencyContact>>,
    onNavigateToCare: () -> Unit,
    onNavigateToSymptomChecker: () -> Unit,
    onNavigateToVitals: () -> Unit,
    onNavigateToReminders: () -> Unit,
    onNavigateToRecords: () -> Unit,
    onNavigateToLocator: () -> Unit,
    onNavigateToChats: () -> Unit,
    onNavigateToSos: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onJoinVideoCall: (String) -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val upcomingAppointments = ((appointmentsState as? UiState.Success)?.data ?: emptyList())
        .filter { it.appointmentStatus == AppointmentStatus.SCHEDULED || it.appointmentStatus == AppointmentStatus.IN_PROGRESS }
    val activeMedications = ((medicationsState as? UiState.Success)?.data ?: emptyList())
        .filter { it.active }
    val latestVital = (vitalsState as? UiState.Success)?.data?.firstOrNull()
    val clinics = (clinicsState as? UiState.Success)?.data ?: emptyList()
    val primaryContact = ((contactsState as? UiState.Success)?.data ?: emptyList()).firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            WelcomeMedicalIdCard(
                profile = profile,
                primaryContact = primaryContact,
                onMedicalIdClick = onNavigateToProfile
            )
        }

        item {
            EmergencySosBannerCard(onClick = onNavigateToSos)
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = "Symptoms",
                        icon = Icons.Default.Healing,
                        onClick = onNavigateToSymptomChecker,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_action_symptoms"
                    )
                    QuickActionTile(
                        title = "Book Care",
                        icon = Icons.Default.MedicalServices,
                        onClick = onNavigateToCare,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_action_care"
                    )
                    QuickActionTile(
                        title = "Messages",
                        icon = Icons.Default.Chat,
                        onClick = onNavigateToChats,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_action_chats"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = "Meds (${activeMedications.size})",
                        icon = Icons.Default.Medication,
                        onClick = onNavigateToReminders,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_action_medications"
                    )
                    QuickActionTile(
                        title = "Records",
                        icon = Icons.Default.FolderShared,
                        onClick = onNavigateToRecords,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_action_records"
                    )
                    QuickActionTile(
                        title = "Clinics (${clinics.size})",
                        icon = Icons.Default.LocationOn,
                        onClick = onNavigateToLocator,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_action_locator"
                    )
                }
            }
        }

        item {
            TeleHealthSectionHeader(
                title = "Consultations",
                actionText = "All",
                onActionClick = onNavigateToCare
            )
            Spacer(modifier = Modifier.height(6.dp))
            when (appointmentsState) {
                is UiState.Loading -> TeleHealthLoadingView("Loading...")
                is UiState.Error -> TeleHealthBanner(appointmentsState.message, BannerSeverity.ERROR)
                is UiState.Success -> {
                    val nextAppt = upcomingAppointments.firstOrNull()
                    if (nextAppt == null) {
                        CompactActionCard(
                            icon = Icons.Default.CalendarMonth,
                            title = "No upcoming visits",
                            actionLabel = "Book",
                            onClick = onNavigateToCare
                        )
                    } else {
                        TeleHealthCard(testTag = "home_next_appointment_card") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(nextAppt.doctorName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${nextAppt.specialty} · ${nextAppt.slotIso.replace("T", " ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TeleHealthStatusChip(
                                    label = if (nextAppt.demoConsultation) "Demo" else nextAppt.appointmentStatus.label
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            TeleHealthPrimaryButton(
                                text = "Join Video",
                                icon = Icons.Default.VideoCall,
                                onClick = { onJoinVideoCall(nextAppt.id) },
                                testTag = "home_join_video_button"
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val nextMed = activeMedications.firstOrNull()
                TeleHealthCard(
                    onClick = onNavigateToReminders,
                    modifier = Modifier.weight(1f),
                    testTag = "home_medication_card"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Medication,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Next Dose", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (nextMed != null) {
                        Text(
                            text = formatReminderTime(nextMed.reminderHour.toInt(), nextMed.reminderMinute.toInt()),
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${nextMed.name} ${nextMed.dosage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "None set",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Tap to schedule",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                TeleHealthCard(
                    onClick = onNavigateToVitals,
                    modifier = Modifier.weight(1f),
                    testTag = "home_latest_vital_card"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vitals", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (latestVital != null) {
                        val valueLabel = when (latestVital.type) {
                            VitalType.HEART_RATE -> "${latestVital.heartRateBpm ?: "--"} bpm"
                            VitalType.BLOOD_PRESSURE -> "${latestVital.systolicMmHg ?: "--"}/${latestVital.diastolicMmHg ?: "--"}"
                        }
                        Text(
                            text = valueLabel,
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = latestVital.type.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "--",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Log or sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        val firstClinic = clinics.firstOrNull()
        if (firstClinic != null) {
            item {
                TeleHealthCard(onClick = onNavigateToLocator) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(firstClinic.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${firstClinic.address} · ${firstClinic.hours}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open clinic locator",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeMedicalIdCard(
    profile: UserProfile?,
    primaryContact: EmergencyContact?,
    onMedicalIdClick: () -> Unit
) {
    val name = profile?.displayName?.ifBlank { "Patient" } ?: "Patient"
    val roleChip = when {
        profile?.userRole == UserRole.DOCTOR && profile.doctorVerified -> "Verified MD"
        profile?.userRole == UserRole.DOCTOR -> "Clinician"
        else -> "Patient"
    }
    val bloodGroup = profile?.bloodType?.takeIf { it.isNotBlank() }
    val allergies = profile?.allergies?.takeIf { it.isNotBlank() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(TeleHealthColors.MedicalGreen, TeleHealthColors.MedicalGreenDark)
                )
            )
            .clickable(onClick = onMedicalIdClick)
            .padding(18.dp)
            .testTag("home_medical_id_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    TeleHealthCrossLogo(size = 38.dp, inverted = true)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TeleHealthColors.PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Medical ID · Tap to edit",
                            style = MaterialTheme.typography.bodySmall,
                            color = TeleHealthColors.PureWhite.copy(alpha = 0.8f)
                        )
                    }
                }
                TeleHealthStatusChip(
                    label = roleChip,
                    containerColor = TeleHealthColors.PureWhite.copy(alpha = 0.22f),
                    contentColor = TeleHealthColors.PureWhite
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MedicalIdPill(
                    icon = Icons.Default.Bloodtype,
                    label = if (bloodGroup != null) "Blood $bloodGroup" else "Set Blood Group",
                    highlight = bloodGroup != null,
                    testTag = "home_blood_group_pill"
                )
                MedicalIdPill(
                    icon = Icons.Default.WarningAmber,
                    label = if (allergies != null) "Allergy: $allergies" else "Allergies: None",
                    highlight = false
                )
                MedicalIdPill(
                    icon = Icons.Default.ContactEmergency,
                    label = primaryContact?.let { "ICE: ${it.name}" } ?: "Add ICE Contact",
                    highlight = false
                )
            }
        }
    }
}

@Composable
private fun MedicalIdPill(
    icon: ImageVector,
    label: String,
    highlight: Boolean,
    testTag: String? = null
) {
    val modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Surface(
        color = if (highlight) TeleHealthColors.PureWhite else TeleHealthColors.PureWhite.copy(alpha = 0.16f),
        contentColor = if (highlight) TeleHealthColors.EmergencyRed else TeleHealthColors.PureWhite,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactActionCard(
    icon: ImageVector,
    title: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    TeleHealthCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            TeleHealthStatusChip(label = actionLabel)
        }
    }
}

@Composable
private fun EmergencySosBannerCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = TeleHealthColors.EmergencyRed,
        contentColor = TeleHealthColors.PureWhite,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("home_sos_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(TeleHealthColors.PureWhite.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Emergency,
                    contentDescription = "Emergency SOS",
                    tint = TeleHealthColors.PureWhite,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Emergency SOS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "GPS alert & Medical ID dispatch",
                    style = MaterialTheme.typography.bodySmall,
                    color = TeleHealthColors.PureWhite.copy(alpha = 0.9f)
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = TeleHealthColors.PureWhite
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
