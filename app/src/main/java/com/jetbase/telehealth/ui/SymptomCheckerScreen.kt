package com.jetbase.telehealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.jetbase.telehealth.data.SymptomAssessmentResult
import com.jetbase.telehealth.data.SymptomUrgency
import com.jetbase.telehealth.data.TeleHealthValidators
import kotlin.math.roundToInt

private val SYMPTOM_CATALOG = listOf(
    "Fever or chills",
    "Cough or sore throat",
    "Headache",
    "Fatigue",
    "Nausea or stomach pain",
    "Dizziness",
    "Muscle or joint ache",
    "Skin rash"
)

private val RED_FLAG_CATALOG = listOf(
    "Chest pain or tightness",
    "Severe shortness of breath",
    "Sudden weakness or slurred speech",
    "Fainting or confusion",
    "Uncontrolled bleeding"
)

private val DURATION_OPTIONS = listOf(
    "Less than 24 hours",
    "1–3 days",
    "4–7 days",
    "More than 7 days"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SymptomCheckerScreen(
    onBackClick: () -> Unit,
    onBookConsultation: () -> Unit,
    onOpenSos: () -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    var selectedSymptoms by remember { mutableStateOf(setOf<String>()) }
    var selectedRedFlags by remember { mutableStateOf(setOf<String>()) }
    var selectedDuration by remember { mutableStateOf(DURATION_OPTIONS[1]) }
    var severity by remember { mutableIntStateOf(4) }
    var result by remember { mutableStateOf<SymptomAssessmentResult?>(null) }

    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = "Symptom Assessment",
                subtitle = "Guided non-diagnostic triage",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TeleHealthBanner(
                message = stringResource(R.string.medical_disclaimer_symptom),
                severity = BannerSeverity.INFO
            )

            LinearProgressIndicator(
                progress = { step / 4f },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )

            when (step) {
                1 -> {
                    TeleHealthCard {
                        Text("Step 1 of 4 · Select Symptoms", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Choose all symptoms you are currently experiencing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SYMPTOM_CATALOG.forEach { symptom ->
                                val selected = symptom in selectedSymptoms
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedSymptoms = if (selected) selectedSymptoms - symptom else selectedSymptoms + symptom
                                    },
                                    label = { Text(symptom) },
                                    modifier = Modifier.testTag("symptom_chip_${symptom.take(8)}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        TeleHealthPrimaryButton(
                            text = "Continue to Safety Check",
                            enabled = selectedSymptoms.isNotEmpty(),
                            onClick = { step = 2 },
                            testTag = "symptom_step1_next"
                        )
                    }
                }

                2 -> {
                    TeleHealthCard {
                        Text("Step 2 of 4 · Urgent Warning Check", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Are you experiencing any potentially life-threatening warning signs?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RED_FLAG_CATALOG.forEach { flag ->
                                val selected = flag in selectedRedFlags
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedRedFlags = if (selected) selectedRedFlags - flag else selectedRedFlags + flag
                                    },
                                    label = { Text(flag) },
                                    modifier = Modifier.testTag("red_flag_chip_${flag.take(8)}")
                                )
                            }
                        }
                        if (selectedRedFlags.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            TeleHealthBanner(
                                message = "Warning sign selected. Seek immediate emergency medical attention or call local emergency services right away.",
                                severity = BannerSeverity.ERROR
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TeleHealthOutlinedButton(
                                text = "Back",
                                onClick = { step = 1 },
                                modifier = Modifier.weight(1f)
                            )
                            TeleHealthPrimaryButton(
                                text = if (selectedRedFlags.isNotEmpty()) "View Urgent Guidance" else "Next: Duration",
                                onClick = {
                                    if (selectedRedFlags.isNotEmpty()) {
                                        result = TeleHealthValidators.evaluateSymptoms(
                                            selectedSymptoms, selectedRedFlags, selectedDuration, severity
                                        )
                                        step = 4
                                    } else {
                                        step = 3
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "symptom_step2_next"
                            )
                        }
                    }
                }

                3 -> {
                    TeleHealthCard {
                        Text("Step 3 of 4 · Duration & Severity", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("How long have symptoms lasted?", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DURATION_OPTIONS.forEach { dur ->
                                FilterChip(
                                    selected = selectedDuration == dur,
                                    onClick = { selectedDuration = dur },
                                    label = { Text(dur) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Symptom Severity: $severity / 10",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Slider(
                            value = severity.toFloat(),
                            onValueChange = { severity = it.roundToInt().coerceIn(1, 10) },
                            valueRange = 1f..10f,
                            steps = 8
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TeleHealthOutlinedButton(
                                text = "Back",
                                onClick = { step = 2 },
                                modifier = Modifier.weight(1f)
                            )
                            TeleHealthPrimaryButton(
                                text = "Get Guidance",
                                onClick = {
                                    result = TeleHealthValidators.evaluateSymptoms(
                                        selectedSymptoms, selectedRedFlags, selectedDuration, severity
                                    )
                                    step = 4
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "symptom_step3_submit"
                            )
                        }
                    }
                }

                4 -> {
                    val assessment = result ?: TeleHealthValidators.evaluateSymptoms(
                        selectedSymptoms, selectedRedFlags, selectedDuration, severity
                    )
                    val bannerSeverity = when (assessment.urgency) {
                        SymptomUrgency.EMERGENCY_CALL -> BannerSeverity.ERROR
                        SymptomUrgency.URGENT_CARE -> BannerSeverity.WARNING
                        SymptomUrgency.SCHEDULE_CLINICIAN -> BannerSeverity.INFO
                        SymptomUrgency.SELF_CARE -> BannerSeverity.SUCCESS
                    }

                    TeleHealthBanner(
                        message = "${assessment.urgency.label}: ${assessment.summary}",
                        severity = bannerSeverity
                    )

                    TeleHealthCard(testTag = "symptom_result_card") {
                        Text("Recommended Next Steps", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(10.dp))
                        assessment.recommendations.forEach { rec ->
                            Row(
                                modifier = Modifier.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(rec, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = assessment.disclaimer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        if (assessment.urgency == SymptomUrgency.EMERGENCY_CALL) {
                            TeleHealthDangerButton(
                                text = "Open Emergency SOS",
                                icon = Icons.Default.Emergency,
                                onClick = onOpenSos,
                                testTag = "symptom_open_sos_button"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        TeleHealthPrimaryButton(
                            text = "Book Clinician Consultation",
                            icon = Icons.Default.MedicalServices,
                            onClick = onBookConsultation,
                            testTag = "symptom_book_care_button"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TeleHealthOutlinedButton(
                            text = "Start New Assessment",
                            icon = Icons.Default.Refresh,
                            onClick = {
                                selectedSymptoms = emptySet()
                                selectedRedFlags = emptySet()
                                severity = 4
                                result = null
                                step = 1
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
