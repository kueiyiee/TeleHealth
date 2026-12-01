package com.jetbase.telehealth.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jetbase.telehealth.data.HealthRecord
import com.jetbase.telehealth.data.HealthRecordType
import com.jetbase.telehealth.data.TeleHealthValidators
import com.jetbase.telehealth.data.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordsScreen(
    recordsState: UiState<List<HealthRecord>>,
    onAddRecord: (
        title: String,
        type: HealthRecordType,
        provider: String,
        source: String,
        summary: String,
        recordedDate: String,
        attachmentUri: String?
    ) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onBackClick: () -> Unit
) {
    var selectedTypeFilter by remember { mutableStateOf<HealthRecordType?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var viewingRecord by remember { mutableStateOf<HealthRecord?>(null) }

    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = "Medical Records",
                subtitle = "Private patient health archive",
                onBackClick = onBackClick
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_record_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add medical record")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            when (recordsState) {
                is UiState.Loading -> TeleHealthLoadingView("Loading medical records...")
                is UiState.Error -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        TeleHealthBanner(message = recordsState.message, severity = BannerSeverity.ERROR)
                    }
                }
                is UiState.Success -> {
                    val allRecords = recordsState.data
                    val filtered = remember(allRecords, selectedTypeFilter) {
                        if (selectedTypeFilter == null) allRecords
                        else allRecords.filter { it.type == selectedTypeFilter }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedTypeFilter == null,
                                    onClick = { selectedTypeFilter = null },
                                    label = { Text("All") }
                                )
                                HealthRecordType.entries.forEach { type ->
                                    FilterChip(
                                        selected = selectedTypeFilter == type,
                                        onClick = { selectedTypeFilter = type },
                                        label = { Text(type.label) }
                                    )
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            item {
                                TeleHealthEmptyView(
                                    icon = Icons.Default.FolderShared,
                                    title = "No medical records stored",
                                    description = "Add lab results, prescriptions, visit summaries, or upload documents using Android's zero-permission Photo Picker or Document Picker.",
                                    actionLabel = "Add Record",
                                    onAction = { showAddDialog = true }
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { record ->
                                TeleHealthCard(
                                    onClick = { viewingRecord = record },
                                    testTag = "record_card_${record.id}"
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(record.title, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${record.providerName} · ${record.recordedDate}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TeleHealthStatusChip(label = record.type.label)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = record.summary.ifBlank { "No summary notes." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Source: ${record.source}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(
                                            onClick = { onDeleteRecord(record.id) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete record",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddRecordDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, type, provider, source, summary, date, uri ->
                onAddRecord(title, type, provider, source, summary, date, uri)
                showAddDialog = false
            }
        )
    }

    viewingRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { viewingRecord = null },
            title = { Text(rec.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type: ${rec.type.label}", style = MaterialTheme.typography.labelLarge)
                    Text("Date: ${rec.recordedDate}", style = MaterialTheme.typography.bodyMedium)
                    Text("Provider: ${rec.providerName}", style = MaterialTheme.typography.bodyMedium)
                    Text("Source: ${rec.source}", style = MaterialTheme.typography.bodyMedium)
                    if (rec.summary.isNotBlank()) {
                        Text(rec.summary, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!rec.attachmentUri.isNullOrBlank()) {
                        AsyncImage(
                            model = Uri.parse(rec.attachmentUri),
                            contentDescription = "Uploaded record attachment",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingRecord = null }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRecordDialog(
    onDismiss: () -> Unit,
    onSave: (String, HealthRecordType, String, String, String, String, String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(HealthRecordType.LAB_RESULT) }
    var provider by remember { mutableStateOf("") }
    var recordedDate by remember { mutableStateOf("2026-11-29") }
    var summary by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachmentUri = uri.toString()
            selectedType = HealthRecordType.UPLOADED_DOCUMENT
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            attachmentUri = uri.toString()
            selectedType = HealthRecordType.UPLOADED_DOCUMENT
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Medical Record") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TeleHealthTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = "Title",
                    placeholder = "e.g., Annual Blood Panel",
                    testTag = "record_title_input"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HealthRecordType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                TeleHealthTextField(
                    value = provider,
                    onValueChange = { provider = it; errorText = null },
                    label = "Clinic or Provider",
                    placeholder = "e.g., Bayview Lab"
                )
                TeleHealthTextField(
                    value = recordedDate,
                    onValueChange = { recordedDate = it; errorText = null },
                    label = "Date (YYYY-MM-DD)"
                )
                TeleHealthTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = "Notes / Findings",
                    singleLine = false,
                    maxLines = 3
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeleHealthOutlinedButton(
                        text = "Pick Photo",
                        icon = Icons.Default.PhotoLibrary,
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TeleHealthOutlinedButton(
                        text = "Pick File",
                        icon = Icons.Default.AttachFile,
                        onClick = { documentPicker.launch(arrayOf("application/pdf", "image/*")) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (attachmentUri != null) {
                    Text(
                        "Attachment selected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = TeleHealthValidators.validateHealthRecord(title, provider, recordedDate, summary)
                    if (err != null) {
                        errorText = err
                    } else {
                        val src = if (attachmentUri != null) "Uploaded Document" else "Patient Entry"
                        onSave(title, selectedType, provider, src, summary, recordedDate, attachmentUri)
                    }
                },
                modifier = Modifier.testTag("save_record_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
