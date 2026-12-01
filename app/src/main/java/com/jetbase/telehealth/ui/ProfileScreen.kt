package com.jetbase.telehealth.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.jetbase.telehealth.data.EmergencyContact
import com.jetbase.telehealth.data.TeleHealthValidators
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.data.UserAppPreferences
import com.jetbase.telehealth.data.UserProfile
import com.jetbase.telehealth.data.UserRole

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profileState: UiState<UserProfile?>,
    contactsState: UiState<List<EmergencyContact>>,
    preferences: UserAppPreferences,
    statusMessage: String?,
    onClearStatus: () -> Unit,
    onSaveProfile: (
        displayName: String,
        phone: String?,
        dateOfBirth: String?,
        bloodType: String?,
        allergies: String?,
        specialty: String?,
        licenseNumber: String?,
        notificationsEnabled: Boolean,
        geofencingEnabled: Boolean
    ) -> Unit,
    onSetDarkMode: (Boolean?) -> Unit,
    onSetSosCountdown: (Int) -> Unit,
    onAddEmergencyContact: (name: String, relationship: String, phone: String, primary: Boolean) -> Unit,
    onDeleteEmergencyContact: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val profile = (profileState as? UiState.Success)?.data
    val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()

    var displayName by remember(profile?.userId, profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }
    var phone by remember(profile?.userId, profile?.phone) { mutableStateOf(profile?.phone ?: "") }
    var dateOfBirth by remember(profile?.userId, profile?.dateOfBirth) { mutableStateOf(profile?.dateOfBirth ?: "") }
    var bloodType by remember(profile?.userId, profile?.bloodType) { mutableStateOf(profile?.bloodType ?: "") }
    var allergies by remember(profile?.userId, profile?.allergies) { mutableStateOf(profile?.allergies ?: "") }
    var specialty by remember(profile?.userId, profile?.specialty) { mutableStateOf(profile?.specialty ?: "") }
    var licenseNumber by remember(profile?.userId, profile?.licenseNumber) { mutableStateOf(profile?.licenseNumber ?: "") }
    var notificationsEnabled by remember(preferences.notificationsEnabled) { mutableStateOf(preferences.notificationsEnabled) }
    var geofencingEnabled by remember(preferences.geofencingConsentGranted) { mutableStateOf(preferences.geofencingConsentGranted) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var showDeveloperSheet by remember { mutableStateOf(false) }

    val permissionSummary = remember {
        listOf(
            "Location" to (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED),
            "Camera" to (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED),
            "Mic" to (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED),
            "SMS" to (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED),
            "Alerts" to (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (statusMessage != null) {
            item {
                TeleHealthBanner(
                    message = statusMessage,
                    severity = BannerSeverity.INFO,
                    actionLabel = "Dismiss",
                    onAction = onClearStatus
                )
            }
        }

        item {
            TeleHealthCard(testTag = "profile_medical_id_card") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile?.displayName ?: "TeleHealth Member", style = MaterialTheme.typography.titleLarge)
                        Text(
                            profile?.email ?: "Google Account",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TeleHealthStatusChip(
                        label = when {
                            profile?.userRole == UserRole.DOCTOR && profile.doctorVerified -> "Verified MD"
                            profile?.userRole == UserRole.DOCTOR -> "Unverified MD"
                            else -> "Patient"
                        }
                    )
                }

                if (profile?.userRole == UserRole.DOCTOR && !profile.doctorVerified) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TeleHealthBanner(
                        message = "Clinician credential review pending.",
                        severity = BannerSeverity.WARNING
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Bloodtype,
                            contentDescription = null,
                            tint = TeleHealthColors.EmergencyRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Blood Group", style = MaterialTheme.typography.titleMedium)
                    }
                    if (bloodType.isNotBlank()) {
                        TeleHealthStatusChip(
                            label = bloodType,
                            containerColor = TeleHealthColors.EmergencyRedContainer,
                            contentColor = TeleHealthColors.EmergencyRed
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TeleHealthValidators.BLOOD_GROUPS.forEach { bg ->
                        FilterChip(
                            selected = bloodType.equals(bg, ignoreCase = true),
                            onClick = {
                                bloodType = if (bloodType.equals(bg, ignoreCase = true)) "" else bg
                            },
                            label = { Text(bg, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("blood_group_chip_$bg")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                TeleHealthTextField(
                    value = allergies,
                    onValueChange = { allergies = it },
                    label = "Known Allergies",
                    placeholder = "Penicillin, Peanuts, or None",
                    singleLine = false,
                    maxLines = 2,
                    testTag = "profile_allergies_input"
                )
            }
        }

        item {
            TeleHealthCard {
                Text("Personal Details", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                TeleHealthTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = "Full Name",
                    testTag = "profile_name_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeleHealthTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = "Phone",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    TeleHealthTextField(
                        value = dateOfBirth,
                        onValueChange = { dateOfBirth = it },
                        label = "Birth Date",
                        placeholder = "YYYY-MM-DD",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (profile?.userRole == UserRole.DOCTOR) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TeleHealthTextField(
                            value = specialty,
                            onValueChange = { specialty = it },
                            label = "Specialty",
                            modifier = Modifier.weight(1f)
                        )
                        TeleHealthTextField(
                            value = licenseNumber,
                            onValueChange = { licenseNumber = it },
                            label = "License ID",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                TeleHealthPrimaryButton(
                    text = "Save Profile",
                    icon = Icons.Default.Save,
                    enabled = displayName.trim().isNotEmpty(),
                    onClick = {
                        onSaveProfile(
                            displayName,
                            phone.takeIf { it.isNotBlank() },
                            dateOfBirth.takeIf { it.isNotBlank() },
                            bloodType.takeIf { it.isNotBlank() },
                            allergies.takeIf { it.isNotBlank() },
                            specialty.takeIf { it.isNotBlank() },
                            licenseNumber.takeIf { it.isNotBlank() },
                            notificationsEnabled,
                            geofencingEnabled
                        )
                    },
                    testTag = "profile_save_button"
                )
            }
        }

        item {
            TeleHealthSectionHeader(
                title = "Emergency Contacts",
                actionText = "Add",
                onActionClick = { showAddContactDialog = true }
            )
            if (contacts.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                TeleHealthCard(onClick = { showAddContactDialog = true }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("No emergency contacts saved", style = MaterialTheme.typography.bodyMedium)
                        TeleHealthStatusChip(label = "Add ICE")
                    }
                }
            }
        }

        items(contacts, key = { it.id }) { contact ->
            TeleHealthCard(testTag = "emergency_contact_${contact.id}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${contact.relationship} · ${contact.phoneNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (contact.primaryContact) {
                        TeleHealthStatusChip(label = "Primary")
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phoneNumber}"))
                                )
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = "Call ${contact.name}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onDeleteEmergencyContact(contact.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete emergency contact",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        item {
            TeleHealthCard {
                Text("Preferences", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifications & Reminders", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = notificationsEnabled, onCheckedChange = { notificationsEnabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Clinic Geofencing", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = geofencingEnabled, onCheckedChange = { geofencingEnabled = it })
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = preferences.darkModeOverride == null,
                            onClick = { onSetDarkMode(null) },
                            label = { Text("Auto") }
                        )
                        FilterChip(
                            selected = preferences.darkModeOverride == false,
                            onClick = { onSetDarkMode(false) },
                            label = { Text("Light") }
                        )
                        FilterChip(
                            selected = preferences.darkModeOverride == true,
                            onClick = { onSetDarkMode(true) },
                            label = { Text("Dark") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SOS Timer", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(3, 5, 10).forEach { sec ->
                            FilterChip(
                                selected = preferences.sosCountdownSeconds == sec,
                                onClick = { onSetSosCountdown(sec) },
                                label = { Text("${sec}s") }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    permissionSummary.forEach { (permName, granted) ->
                        TeleHealthStatusChip(
                            label = "$permName ${if (granted) "✓" else "✕"}",
                            containerColor = if (granted) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (granted) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            TeleHealthSectionHeader(title = "Developer")
            Spacer(modifier = Modifier.height(6.dp))
            DeveloperSummaryCard(onOpenSheet = { showDeveloperSheet = true })
        }

        item {
            TeleHealthDangerButton(
                text = "Sign Out",
                icon = Icons.AutoMirrored.Filled.Logout,
                onClick = onSignOut,
                testTag = "profile_sign_out_button"
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showAddContactDialog) {
        AddEmergencyContactDialog(
            onDismiss = { showAddContactDialog = false },
            onSave = { name, rel, phoneNum, primary ->
                onAddEmergencyContact(name, rel, phoneNum, primary)
                showAddContactDialog = false
            }
        )
    }

    if (showDeveloperSheet) {
        DeveloperSpotlightSheet(onDismiss = { showDeveloperSheet = false })
    }
}

@Composable
private fun AddEmergencyContactDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var primary by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Emergency Contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TeleHealthTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = "Name",
                    testTag = "contact_name_input"
                )
                TeleHealthTextField(
                    value = relationship,
                    onValueChange = { relationship = it; errorText = null },
                    label = "Relationship",
                    placeholder = "Spouse, Parent, Caregiver"
                )
                TeleHealthTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it; errorText = null },
                    label = "Phone Number",
                    placeholder = "+1-555-0199",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    testTag = "contact_phone_input"
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = primary, onCheckedChange = { primary = it })
                    Text("Primary emergency contact")
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = TeleHealthValidators.validateEmergencyContact(name, relationship, phoneNumber)
                    if (err != null) {
                        errorText = err
                    } else {
                        onSave(name, relationship, phoneNumber, primary)
                    }
                },
                modifier = Modifier.testTag("save_contact_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
