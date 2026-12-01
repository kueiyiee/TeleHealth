package com.jetbase.telehealth.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.jetbase.telehealth.data.Medication
import com.jetbase.telehealth.data.TeleHealthValidators
import com.jetbase.telehealth.data.UiState

@Composable
fun RemindersScreen(
    medicationsState: UiState<List<Medication>>,
    statusMessage: String?,
    onClearStatus: () -> Unit,
    onSaveMedication: (
        existingId: String?,
        name: String,
        dosage: String,
        frequency: String,
        hour: Int,
        minute: Int,
        startDate: String,
        endDate: String?,
        active: Boolean,
        instructions: String?
    ) -> Unit,
    onMarkTaken: (Medication) -> Unit,
    onDeleteMedication: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var editingMed by remember { mutableStateOf<Medication?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = "Medication Reminders",
                subtitle = "Schedules & adherence tracking",
                onBackClick = onBackClick
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingMed = null
                    showDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_medication_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add medication reminder")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    TeleHealthBanner(
                        message = "Allow notifications so TeleHealth can deliver daily medication alerts on time.",
                        severity = BannerSeverity.WARNING,
                        actionLabel = "Allow",
                        onAction = {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    )
                }
            }

            if (statusMessage != null) {
                item {
                    TeleHealthBanner(
                        message = statusMessage,
                        severity = BannerSeverity.SUCCESS,
                        actionLabel = "Dismiss",
                        onAction = onClearStatus
                    )
                }
            }

            item {
                TeleHealthCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reliability Tip", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "If battery saver delays alarms on your phone, review battery optimization settings for TeleHealth.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TeleHealthOutlinedButton(
                            text = "Battery",
                            icon = Icons.Default.NotificationsActive,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    )
                                }
                            }
                        )
                    }
                }
            }

            when (medicationsState) {
                is UiState.Loading -> item { TeleHealthLoadingView("Loading medications...") }
                is UiState.Error -> item {
                    TeleHealthBanner(medicationsState.message, BannerSeverity.ERROR)
                }
                is UiState.Success -> {
                    val meds = medicationsState.data
                    if (meds.isEmpty()) {
                        item {
                            TeleHealthEmptyView(
                                icon = Icons.Default.Medication,
                                title = "No medications added",
                                description = "Add a medication with dosage and daily reminder time to track adherence.",
                                actionLabel = "Add Medication",
                                onAction = {
                                    editingMed = null
                                    showDialog = true
                                }
                            )
                        }
                    } else {
                        items(meds, key = { it.id }) { med ->
                            MedicationCard(
                                medication = med,
                                onMarkTaken = { onMarkTaken(med) },
                                onEdit = {
                                    editingMed = med
                                    showDialog = true
                                },
                                onDelete = { onDeleteMedication(med.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(64.dp)) }
        }
    }

    if (showDialog) {
        MedicationEditorDialog(
            initial = editingMed,
            onDismiss = { showDialog = false },
            onSave = { name, dosage, frequency, hour, minute, startDate, endDate, active, instructions ->
                onSaveMedication(
                    editingMed?.id,
                    name,
                    dosage,
                    frequency,
                    hour,
                    minute,
                    startDate,
                    endDate,
                    active,
                    instructions
                )
                showDialog = false
            }
        )
    }
}

@Composable
private fun MedicationCard(
    medication: Medication,
    onMarkTaken: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    TeleHealthCard(testTag = "medication_card_${medication.id}") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(medication.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${medication.dosage} · ${medication.frequency}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TeleHealthStatusChip(
                label = if (medication.active) {
                    formatReminderTime(medication.reminderHour.toInt(), medication.reminderMinute.toInt())
                } else {
                    "Paused"
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Doses logged: ${medication.adherenceCount}" +
                (medication.lastTakenAtMillis?.let { " · Last taken ${formatMillisDateTime(it)}" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!medication.instructions.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Instructions: ${medication.instructions}",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TeleHealthPrimaryButton(
                text = "Mark Taken",
                icon = Icons.Default.CheckCircle,
                onClick = onMarkTaken,
                modifier = Modifier.weight(1f),
                testTag = "mark_taken_${medication.id}"
            )
            IconButton(
                onClick = onEdit,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit medication")
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Delete medication",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationEditorDialog(
    initial: Medication?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        dosage: String,
        frequency: String,
        hour: Int,
        minute: Int,
        startDate: String,
        endDate: String?,
        active: Boolean,
        instructions: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var dosage by remember { mutableStateOf(initial?.dosage ?: "") }
    var frequency by remember { mutableStateOf(initial?.frequency ?: "Once daily") }
    var hourText by remember { mutableStateOf((initial?.reminderHour ?: 8L).toString()) }
    var minuteText by remember { mutableStateOf((initial?.reminderMinute ?: 0L).toString()) }
    var startDate by remember { mutableStateOf(initial?.startDate ?: "2026-11-29") }
    var endDate by remember { mutableStateOf(initial?.endDate ?: "") }
    var instructions by remember { mutableStateOf(initial?.instructions ?: "") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val quickFrequencies = listOf("Once daily", "Twice daily", "Every 8 hours", "With dinner")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Medication" else "Edit Medication") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TeleHealthTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = "Medication Name",
                    placeholder = "e.g., Lisinopril",
                    testTag = "med_name_input"
                )
                TeleHealthTextField(
                    value = dosage,
                    onValueChange = { dosage = it; errorText = null },
                    label = "Dosage",
                    placeholder = "e.g., 10 mg",
                    testTag = "med_dosage_input"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickFrequencies.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq) }
                        )
                    }
                }
                TeleHealthTextField(
                    value = frequency,
                    onValueChange = { frequency = it; errorText = null },
                    label = "Frequency"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeleHealthTextField(
                        value = hourText,
                        onValueChange = { hourText = it; errorText = null },
                        label = "Hour (0–23)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        testTag = "med_hour_input"
                    )
                    TeleHealthTextField(
                        value = minuteText,
                        onValueChange = { minuteText = it; errorText = null },
                        label = "Minute (0–59)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        testTag = "med_minute_input"
                    )
                }
                TeleHealthTextField(
                    value = startDate,
                    onValueChange = { startDate = it; errorText = null },
                    label = "Start Date (YYYY-MM-DD)"
                )
                TeleHealthTextField(
                    value = endDate,
                    onValueChange = { endDate = it },
                    label = "End Date (optional)"
                )
                TeleHealthTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = "Instructions (optional)",
                    placeholder = "Take with food"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daily Reminder Active", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val h = hourText.trim().toIntOrNull() ?: -1
                    val m = minuteText.trim().toIntOrNull() ?: -1
                    val err = TeleHealthValidators.validateMedicationInput(
                        name, dosage, frequency, h, m, startDate
                    )
                    if (err != null) {
                        errorText = err
                    } else {
                        onSave(
                            name,
                            dosage,
                            frequency,
                            h,
                            m,
                            startDate,
                            endDate.trim().takeIf { it.isNotEmpty() },
                            active,
                            instructions.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                },
                modifier = Modifier.testTag("save_medication_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
