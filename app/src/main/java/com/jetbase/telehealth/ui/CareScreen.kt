package com.jetbase.telehealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jetbase.telehealth.data.Appointment
import com.jetbase.telehealth.data.AppointmentStatus
import com.jetbase.telehealth.data.Doctor
import com.jetbase.telehealth.data.TeleHealthValidators
import com.jetbase.telehealth.data.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CareScreen(
    doctorsState: UiState<List<Doctor>>,
    appointmentsState: UiState<List<Appointment>>,
    statusMessage: String?,
    onClearStatus: () -> Unit,
    onBookAppointment: (Doctor, String, String) -> Unit,
    onCancelAppointment: (Appointment) -> Unit,
    onOpenChatWithDoctor: (Doctor, String?) -> Unit,
    onJoinVideoCall: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedSpecialty by remember { mutableStateOf("All") }
    var bookingDoctor by remember { mutableStateOf<Doctor?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Clinicians") },
                modifier = Modifier.testTag("care_tab_clinicians")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Appointments") },
                modifier = Modifier.testTag("care_tab_appointments")
            )
        }

        if (statusMessage != null) {
            TeleHealthBanner(
                message = statusMessage,
                severity = if (statusMessage.contains("booked", ignoreCase = true) || statusMessage.contains("updated", ignoreCase = true)) {
                    BannerSeverity.SUCCESS
                } else {
                    BannerSeverity.WARNING
                },
                actionLabel = "Dismiss",
                onAction = onClearStatus,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (selectedTab == 0) {
            when (doctorsState) {
                is UiState.Loading -> TeleHealthLoadingView("Loading clinicians...")
                is UiState.Error -> BoxError(doctorsState.message)
                is UiState.Success -> {
                    val doctors = doctorsState.data
                    val specialties = remember(doctors) {
                        listOf("All") + doctors.map { it.specialty }.distinct()
                    }
                    val filtered = remember(doctors, selectedSpecialty) {
                        if (selectedSpecialty == "All") doctors
                        else doctors.filter { it.specialty == selectedSpecialty }
                    }
                    val hasDemoDoctors = doctors.any { it.demoData }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (hasDemoDoctors) {
                            item {
                                TeleHealthBanner(
                                    message = "Profiles marked 'Demo' are demonstration entries for testing and do not represent verified licensed clinicians.",
                                    severity = BannerSeverity.INFO
                                )
                            }
                        }

                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                specialties.forEach { spec ->
                                    FilterChip(
                                        selected = selectedSpecialty == spec,
                                        onClick = { selectedSpecialty = spec },
                                        label = { Text(spec) }
                                    )
                                }
                            }
                        }

                        items(filtered, key = { it.doctorId.ifBlank { it.id } }) { doctor ->
                            DoctorCard(
                                doctor = doctor,
                                onBookClick = { bookingDoctor = doctor },
                                onChatClick = { onOpenChatWithDoctor(doctor, null) }
                            )
                        }
                    }
                }
            }
        } else {
            when (appointmentsState) {
                is UiState.Loading -> TeleHealthLoadingView("Loading appointments...")
                is UiState.Error -> BoxError(appointmentsState.message)
                is UiState.Success -> {
                    val appointments = appointmentsState.data
                    if (appointments.isEmpty()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            TeleHealthEmptyView(
                                icon = Icons.Default.CalendarMonth,
                                title = "No consultations yet",
                                description = "Book an appointment from the Clinicians tab to start a video or chat visit.",
                                actionLabel = "Browse Clinicians",
                                onAction = { selectedTab = 0 }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(appointments, key = { it.id }) { appt ->
                                AppointmentCard(
                                    appointment = appt,
                                    onJoinVideo = { onJoinVideoCall(appt.id) },
                                    onCancel = { onCancelAppointment(appt) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    bookingDoctor?.let { doc ->
        BookAppointmentDialog(
            doctor = doc,
            onDismiss = { bookingDoctor = null },
            onConfirm = { slotIso, reason ->
                onBookAppointment(doc, slotIso, reason)
                bookingDoctor = null
                selectedTab = 1
            }
        )
    }
}

@Composable
private fun BoxError(message: String) {
    Column(modifier = Modifier.padding(16.dp)) {
        TeleHealthBanner(message = message, severity = BannerSeverity.ERROR)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoctorCard(
    doctor: Doctor,
    onBookClick: () -> Unit,
    onChatClick: () -> Unit
) {
    TeleHealthCard(testTag = "doctor_card_${doctor.doctorId}") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(doctor.fullName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${doctor.specialty} · ${doctor.clinicName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when {
                doctor.verified -> TeleHealthStatusChip(
                    label = "Verified",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                doctor.demoData -> TeleHealthStatusChip(
                    label = "Demo Profile",
                    containerColor = TeleHealthColors.WarningContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
                else -> TeleHealthStatusChip(
                    label = "Pending Verification",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(doctor.bio, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (doctor.verified) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = "Verified clinician",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = TeleHealthColors.WarningAmber,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${doctor.rating} · ${doctor.yearsExperience} yrs exp · $${doctor.consultationFeeUsd.toInt()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (doctor.availableSlots.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Available Slots:", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                doctor.availableSlots.take(3).forEach { slot ->
                    TeleHealthStatusChip(label = slot.replace("T", " "))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TeleHealthOutlinedButton(
                text = "Message",
                icon = Icons.Default.Chat,
                onClick = onChatClick,
                modifier = Modifier.weight(1f),
                testTag = "doctor_chat_${doctor.doctorId}"
            )
            TeleHealthPrimaryButton(
                text = "Book Slot",
                icon = Icons.Default.MedicalServices,
                onClick = onBookClick,
                modifier = Modifier.weight(1f),
                testTag = "doctor_book_${doctor.doctorId}"
            )
        }
    }
}

@Composable
private fun AppointmentCard(
    appointment: Appointment,
    onJoinVideo: () -> Unit,
    onCancel: () -> Unit
) {
    val active = appointment.appointmentStatus == AppointmentStatus.SCHEDULED ||
        appointment.appointmentStatus == AppointmentStatus.IN_PROGRESS

    TeleHealthCard(testTag = "appointment_card_${appointment.id}") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(appointment.doctorName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${appointment.specialty} · ${appointment.slotIso.replace("T", " ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TeleHealthStatusChip(
                label = appointment.appointmentStatus.label,
                containerColor = when (appointment.appointmentStatus) {
                    AppointmentStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer
                    AppointmentStatus.COMPLETED -> MaterialTheme.colorScheme.surfaceVariant
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = when (appointment.appointmentStatus) {
                    AppointmentStatus.CANCELLED -> MaterialTheme.colorScheme.onErrorContainer
                    AppointmentStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Reason: ${appointment.reason}", style = MaterialTheme.typography.bodyMedium)
        if (appointment.demoConsultation) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Demonstration consultation profile",
                style = MaterialTheme.typography.bodySmall,
                color = TeleHealthColors.WarningAmber
            )
        }
        if (active) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TeleHealthOutlinedButton(
                    text = "Cancel",
                    icon = Icons.Default.Cancel,
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    testTag = "cancel_appointment_${appointment.id}"
                )
                TeleHealthPrimaryButton(
                    text = "Join Video",
                    icon = Icons.Default.VideoCall,
                    onClick = onJoinVideo,
                    modifier = Modifier.weight(1f),
                    testTag = "join_video_${appointment.id}"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookAppointmentDialog(
    doctor: Doctor,
    onDismiss: () -> Unit,
    onConfirm: (slotIso: String, reason: String) -> Unit
) {
    val slots = doctor.availableSlots.ifEmpty { listOf("2026-12-02T10:00", "2026-12-03T14:00") }
    var selectedSlot by remember { mutableStateOf(slots.first()) }
    var reason by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Book with ${doctor.fullName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select an available slot:", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    slots.forEach { slot ->
                        FilterChip(
                            selected = selectedSlot == slot,
                            onClick = { selectedSlot = slot },
                            label = { Text(slot.replace("T", " ")) }
                        )
                    }
                }
                TeleHealthTextField(
                    value = reason,
                    onValueChange = { reason = it; errorText = null },
                    label = "Consultation Reason",
                    placeholder = "Briefly describe symptoms or follow-up goal",
                    singleLine = false,
                    maxLines = 3,
                    testTag = "booking_reason_input"
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = TeleHealthValidators.validateAppointmentBooking(
                        doctor.doctorId.ifBlank { doctor.id },
                        selectedSlot,
                        reason
                    )
                    if (err != null) {
                        errorText = err
                    } else {
                        onConfirm(selectedSlot, reason.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_booking_button")
            ) {
                Text("Confirm Booking")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
