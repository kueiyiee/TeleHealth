package com.jetbase.telehealth.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.jetbase.telehealth.data.EmergencyContact
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.data.UserProfile
import com.jetbase.telehealth.services.SosDeliveryState
import com.jetbase.telehealth.services.SosDeliveryTracker

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SosScreen(
    sosState: SosDeliveryState,
    profileState: UiState<UserProfile?>,
    contactsState: UiState<List<EmergencyContact>>,
    countdownSeconds: Int,
    onStartSos: () -> Unit,
    onCancelSos: () -> Unit,
    onResetSos: () -> Unit,
    onOpenProfileContacts: () -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val carrierStatus by SosDeliveryTracker.lastSmsStatus.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data
    val bloodGroup = profile?.bloodType?.takeIf { it.isNotBlank() }
    val allergies = profile?.allergies?.takeIf { it.isNotBlank() }

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasSmsPermission = results[Manifest.permission.SEND_SMS] == true
        hasLocationPermission = (results[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
    }

    val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()

    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = "Emergency SOS",
                subtitle = "Contacts & Medical ID",
                onBackClick = onBackClick
            )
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
                TeleHealthCard(testTag = "sos_medical_id_card") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Emergency Medical ID", style = MaterialTheme.typography.titleMedium)
                            Text(
                                profile?.displayName ?: "TeleHealth Member",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TeleHealthStatusChip(
                            label = bloodGroup?.let { "Blood $it" } ?: "Blood: Unset",
                            containerColor = TeleHealthColors.EmergencyRedContainer,
                            contentColor = TeleHealthColors.EmergencyRed
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Bloodtype,
                                contentDescription = null,
                                tint = TeleHealthColors.EmergencyRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Allergies: ${allergies ?: "None recorded"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (!hasSmsPermission || !hasLocationPermission) {
                item {
                    TeleHealthBanner(
                        message = "Allow Location & SMS so SOS includes live GPS and alerts contacts.",
                        severity = BannerSeverity.INFO,
                        actionLabel = "Grant",
                        onAction = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.SEND_SMS,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    )
                }
            }

            item {
                TeleHealthCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (sosState) {
                            is SosDeliveryState.Idle,
                            is SosDeliveryState.Cancelled -> {
                                if (sosState is SosDeliveryState.Cancelled) {
                                    TeleHealthBanner(
                                        message = sosState.message,
                                        severity = BannerSeverity.INFO
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                }

                                Button(
                                    onClick = onStartSos,
                                    enabled = contacts.isNotEmpty(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TeleHealthColors.EmergencyRed,
                                        contentColor = TeleHealthColors.PureWhite
                                    ),
                                    modifier = Modifier
                                        .size(172.dp)
                                        .testTag("sos_trigger_button")
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Default.Emergency,
                                            contentDescription = "Trigger Emergency SOS",
                                            modifier = Modifier.size(42.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "TRIGGER SOS",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${countdownSeconds}s timer",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (contacts.isEmpty()) {
                                        "Add an emergency contact first."
                                    } else {
                                        "Sends GPS + Blood Group SMS to ${contacts.size} contact(s)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                TeleHealthOutlinedButton(
                                    text = "Dial Emergency (911 / 112)",
                                    icon = Icons.Default.Call,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:911"))
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "sos_dial_emergency_button"
                                )
                            }

                            is SosDeliveryState.Countdown -> {
                                Box(
                                    modifier = Modifier
                                        .size(136.dp)
                                        .background(TeleHealthColors.EmergencyRedContainer, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${sosState.secondsRemaining}",
                                        style = MaterialTheme.typography.displaySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = TeleHealthColors.EmergencyRed,
                                        modifier = Modifier.testTag("sos_countdown_text")
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Dispatching in ${sosState.secondsRemaining}s...",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                TeleHealthPrimaryButton(
                                    text = "Cancel SOS",
                                    icon = Icons.Default.Cancel,
                                    onClick = onCancelSos,
                                    testTag = "sos_cancel_button"
                                )
                            }

                            SosDeliveryState.AcquiringLocation -> {
                                CircularProgressIndicator(color = TeleHealthColors.EmergencyRed)
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.GpsFixed, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Acquiring GPS & dispatching SMS...")
                                }
                            }

                            is SosDeliveryState.Dispatched -> {
                                TeleHealthBanner(
                                    message = "${sosState.deliveryMethod}: ${sosState.statusDetail}",
                                    severity = BannerSeverity.SUCCESS
                                )
                                if (carrierStatus != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = carrierStatus!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                TeleHealthOutlinedButton(
                                    text = "Reset",
                                    onClick = onResetSos,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is SosDeliveryState.Failed -> {
                                TeleHealthBanner(
                                    message = sosState.reason,
                                    severity = BannerSeverity.ERROR
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                TeleHealthOutlinedButton(
                                    text = "Dismiss",
                                    onClick = onResetSos,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            item {
                TeleHealthSectionHeader(
                    title = "Contacts (${contacts.size})",
                    actionText = "Manage",
                    onActionClick = onOpenProfileContacts
                )
            }

            if (contacts.isEmpty()) {
                item {
                    TeleHealthCard(onClick = onOpenProfileContacts) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Add an emergency contact", style = MaterialTheme.typography.bodyMedium)
                            TeleHealthStatusChip(label = "Profile")
                        }
                    }
                }
            } else {
                items(contacts, key = { it.id }) { contact ->
                    TeleHealthCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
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
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.sos_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
