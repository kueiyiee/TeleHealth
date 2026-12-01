package com.jetbase.telehealth.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.jetbase.telehealth.data.TeleHealthValidators
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.data.VitalReading
import com.jetbase.telehealth.data.VitalType

@Composable
fun VitalsScreen(
    vitalsState: UiState<List<VitalReading>>,
    requiredHealthPermissions: Set<String>,
    healthConnectMessage: String?,
    onClearHealthConnectMessage: () -> Unit,
    onSyncHealthConnect: (() -> Unit) -> Unit,
    onAddManualVital: (VitalType, Int?, Int?, Int?, String?) -> Unit,
    onDeleteVital: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(requiredHealthPermissions)) {
            onSyncHealthConnect {}
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_vital_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Log manual vital reading")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                TeleHealthCard {
                    Text("Health Connect Synchronization", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Import authorized Heart Rate (bpm) and Blood Pressure (mmHg) records from Android Health Connect with full source attribution.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TeleHealthPrimaryButton(
                        text = "Sync Health Connect",
                        icon = Icons.Default.Sync,
                        onClick = {
                            onSyncHealthConnect {
                                hcPermissionLauncher.launch(requiredHealthPermissions)
                            }
                        },
                        testTag = "sync_health_connect_button"
                    )
                    if (healthConnectMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TeleHealthBanner(
                            message = healthConnectMessage,
                            severity = BannerSeverity.INFO,
                            actionLabel = "OK",
                            onAction = onClearHealthConnectMessage
                        )
                    }
                }
            }

            when (vitalsState) {
                is UiState.Loading -> item { TeleHealthLoadingView("Loading vitals history...") }
                is UiState.Error -> item { TeleHealthBanner(vitalsState.message, BannerSeverity.ERROR) }
                is UiState.Success -> {
                    val vitals = vitalsState.data
                    val hrList = vitals.filter { it.type == VitalType.HEART_RATE && it.heartRateBpm != null }
                    val bpList = vitals.filter { it.type == VitalType.BLOOD_PRESSURE && it.systolicMmHg != null }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TeleHealthCard(modifier = Modifier.weight(1f)) {
                                Text("Latest Heart Rate", style = MaterialTheme.typography.labelMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = hrList.firstOrNull()?.let { "${it.heartRateBpm} bpm" } ?: "-- bpm",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = hrList.firstOrNull()?.source ?: "No readings yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TeleHealthCard(modifier = Modifier.weight(1f)) {
                                Text("Latest Blood Pressure", style = MaterialTheme.typography.labelMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = bpList.firstOrNull()?.let { "${it.systolicMmHg}/${it.diastolicMmHg} mmHg" } ?: "--/-- mmHg",
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = bpList.firstOrNull()?.source ?: "No readings yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (hrList.size >= 2) {
                        item {
                            TeleHealthCard {
                                Text("Heart Rate Trend (bpm)", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                SimpleLineChart(
                                    values = hrList.take(12).reversed().mapNotNull { it.heartRateBpm?.toFloat() },
                                    lineColor = TeleHealthColors.MedicalGreen
                                )
                            }
                        }
                    }

                    if (bpList.size >= 2) {
                        item {
                            TeleHealthCard {
                                Text("Blood Pressure Trend (Systolic mmHg)", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                SimpleLineChart(
                                    values = bpList.take(12).reversed().mapNotNull { it.systolicMmHg?.toFloat() },
                                    lineColor = Color(0xFF0284C7)
                                )
                            }
                        }
                    }

                    item {
                        TeleHealthSectionHeader(title = "Recorded Measurements")
                    }

                    if (vitals.isEmpty()) {
                        item {
                            TeleHealthEmptyView(
                                icon = Icons.Default.Favorite,
                                title = "No vitals recorded yet",
                                description = "Tap + to enter a real measurement manually, or sync authorized readings from Health Connect.",
                                actionLabel = "Log Vital Reading",
                                onAction = { showAddDialog = true }
                            )
                        }
                    } else {
                        items(vitals, key = { it.id }) { vital ->
                            TeleHealthCard(testTag = "vital_card_${vital.id}") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val readingLabel = when (vital.type) {
                                            VitalType.HEART_RATE -> "${vital.heartRateBpm ?: "--"} bpm"
                                            VitalType.BLOOD_PRESSURE -> "${vital.systolicMmHg ?: "--"}/${vital.diastolicMmHg ?: "--"} mmHg"
                                        }
                                        Text(
                                            text = "${vital.type.label}: $readingLabel",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Source: ${vital.source} · ${formatMillisDateTime(vital.measuredAtMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!vital.notes.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(vital.notes, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteVital(vital.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete vital reading",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(64.dp)) }
        }
    }

    if (showAddDialog) {
        AddVitalDialog(
            onDismiss = { showAddDialog = false },
            onSave = { type, hr, sys, dia, notes ->
                onAddManualVital(type, hr, sys, dia, notes)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun SimpleLineChart(
    values: List<Float>,
    lineColor: Color
) {
    if (values.size < 2) return
    val minVal = (values.minOrNull() ?: 0f) - 10f
    val maxVal = (values.maxOrNull() ?: 100f) + 10f
    val range = (maxVal - minVal).coerceAtLeast(1f)

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val stepX = size.width / (values.size - 1).coerceAtLeast(1)
            val path = Path()
            values.forEachIndexed { idx, value ->
                val x = idx * stepX
                val normalized = (value - minVal) / range
                val y = size.height - (normalized * (size.height - 16f) + 8f)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(color = lineColor, radius = 6f, center = Offset(x, y))
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Min: ${values.minOrNull()?.toInt()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Max: ${values.maxOrNull()?.toInt()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AddVitalDialog(
    onDismiss: () -> Unit,
    onSave: (VitalType, Int?, Int?, Int?, String?) -> Unit
) {
    var selectedType by remember { mutableStateOf(VitalType.HEART_RATE) }
    var hrText by remember { mutableStateOf("") }
    var sysText by remember { mutableStateOf("") }
    var diaText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Vital Reading") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedType == VitalType.HEART_RATE,
                        onClick = { selectedType = VitalType.HEART_RATE; errorText = null },
                        label = { Text("Heart Rate") },
                        modifier = Modifier.testTag("vital_type_hr_chip")
                    )
                    FilterChip(
                        selected = selectedType == VitalType.BLOOD_PRESSURE,
                        onClick = { selectedType = VitalType.BLOOD_PRESSURE; errorText = null },
                        label = { Text("Blood Pressure") },
                        modifier = Modifier.testTag("vital_type_bp_chip")
                    )
                }

                if (selectedType == VitalType.HEART_RATE) {
                    TeleHealthTextField(
                        value = hrText,
                        onValueChange = { hrText = it; errorText = null },
                        label = "Heart Rate (bpm)",
                        placeholder = "e.g., 72",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "vital_hr_input"
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TeleHealthTextField(
                            value = sysText,
                            onValueChange = { sysText = it; errorText = null },
                            label = "Systolic",
                            placeholder = "120",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            testTag = "vital_sys_input"
                        )
                        TeleHealthTextField(
                            value = diaText,
                            onValueChange = { diaText = it; errorText = null },
                            label = "Diastolic",
                            placeholder = "80",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            testTag = "vital_dia_input"
                        )
                    }
                }

                TeleHealthTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notes (optional)",
                    placeholder = "Resting, post-walk, etc."
                )

                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val hr = hrText.trim().toIntOrNull()
                    val sys = sysText.trim().toIntOrNull()
                    val dia = diaText.trim().toIntOrNull()
                    val err = TeleHealthValidators.validateVitalInput(selectedType, hr, sys, dia)
                    if (err != null) {
                        errorText = err
                    } else {
                        onSave(
                            selectedType,
                            if (selectedType == VitalType.HEART_RATE) hr else null,
                            if (selectedType == VitalType.BLOOD_PRESSURE) sys else null,
                            if (selectedType == VitalType.BLOOD_PRESSURE) dia else null,
                            notes.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                },
                modifier = Modifier.testTag("save_vital_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
