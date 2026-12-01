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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.jetbase.telehealth.data.Clinic
import com.jetbase.telehealth.data.Config
import com.jetbase.telehealth.data.FacilityType
import com.jetbase.telehealth.data.UiState
import com.jetbase.telehealth.services.GeofenceSyncResult

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocatorScreen(
    clinicsState: UiState<List<Clinic>>,
    geofencingConsentGranted: Boolean,
    geofenceStatus: GeofenceSyncResult,
    onUpdateGeofencingConsent: (Boolean, List<Clinic>) -> Unit
) {
    val context = LocalContext.current
    var selectedType by remember { mutableStateOf<FacilityType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasLocationPermission = (results[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
    }

    val clinics = (clinicsState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(geofencingConsentGranted, clinics.size, hasLocationPermission) {
        if (geofencingConsentGranted && clinics.isNotEmpty() && hasLocationPermission) {
            onUpdateGeofencingConsent(true, clinics)
        }
    }

    val filteredClinics = remember(clinics, selectedType, searchQuery) {
        clinics.filter { clinic ->
            val matchesType = selectedType == null || clinic.type == selectedType
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                clinic.name.contains(q, ignoreCase = true) ||
                clinic.address.contains(q, ignoreCase = true)
            matchesType && matchesSearch
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TeleHealthTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = "Search Clinics, Hospitals & Pharmacies",
                placeholder = "Filter by name or street...",
                leadingIcon = Icons.Default.Search,
                testTag = "locator_search_input"
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedType == null,
                    onClick = { selectedType = null },
                    label = { Text("All") }
                )
                FacilityType.entries.forEach { facilityType ->
                    FilterChip(
                        selected = selectedType == facilityType,
                        onClick = { selectedType = facilityType },
                        label = { Text(facilityType.label) }
                    )
                }
            }
        }

        if (!hasLocationPermission) {
            item {
                TeleHealthBanner(
                    message = "Grant location access to view your proximity to clinics and enable optional clinic arrival reminders.",
                    severity = BannerSeverity.INFO,
                    actionLabel = "Grant",
                    onAction = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
            }
        }

        item {
            if (Config.hasMapsApiKey()) {
                val first = filteredClinics.firstOrNull() ?: clinics.firstOrNull()
                val initialLatLng = if (first != null) {
                    LatLng(first.latitude, first.longitude)
                } else {
                    LatLng(37.7749, -122.4194)
                }
                val cameraPositionState = rememberCameraPositionState {
                    position = CameraPosition.fromLatLngZoom(initialLatLng, 12.5f)
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(MaterialTheme.shapes.medium)
                ) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        properties = MapProperties(isMyLocationEnabled = hasLocationPermission)
                    ) {
                        filteredClinics.forEach { clinic ->
                            val pos = LatLng(clinic.latitude, clinic.longitude)
                            val markerState = remember(clinic.id, clinic.latitude, clinic.longitude) {
                                MarkerState(position = pos)
                            }
                            Marker(
                                state = markerState,
                                title = clinic.name,
                                snippet = "${clinic.type.label} · ${clinic.hours}"
                            )
                            if (geofencingConsentGranted) {
                                Circle(
                                    center = pos,
                                    radius = clinic.geofenceRadiusMeters.toDouble(),
                                    fillColor = TeleHealthColors.MedicalGreen.copy(alpha = 0.14f),
                                    strokeColor = TeleHealthColors.MedicalGreen,
                                    strokeWidth = 2f
                                )
                            }
                        }
                    }
                }
            } else {
                TeleHealthBanner(
                    message = "Interactive Google Map tiles require MAPS_API_KEY in AI Studio Secrets. Facility search, coordinates, geofencing consent, and external Maps navigation remain active below.",
                    severity = BannerSeverity.INFO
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
                        Text("Clinic Check-In Geofencing", style = MaterialTheme.typography.titleMedium)
                        Text(
                            when (geofenceStatus) {
                                is GeofenceSyncResult.Active ->
                                    "Monitoring ${geofenceStatus.count} healthcare facility zones."
                                GeofenceSyncResult.ConsentRequired ->
                                    "Disabled. Opt in to receive check-in reminders when near a clinic."
                                GeofenceSyncResult.PermissionMissing ->
                                    "Fine location permission required before registering geofences."
                                is GeofenceSyncResult.Unavailable -> geofenceStatus.reason
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = geofencingConsentGranted,
                        onCheckedChange = { enable ->
                            if (enable && !hasLocationPermission) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                            onUpdateGeofencingConsent(enable, clinics)
                        },
                        modifier = Modifier.testTag("geofencing_consent_switch")
                    )
                }
            }
        }

        when (clinicsState) {
            is UiState.Loading -> item { TeleHealthLoadingView("Loading facilities...") }
            is UiState.Error -> item { TeleHealthBanner(clinicsState.message, BannerSeverity.ERROR) }
            is UiState.Success -> {
                if (filteredClinics.isEmpty()) {
                    item {
                        TeleHealthEmptyView(
                            icon = Icons.Default.LocationOn,
                            title = "No matching facilities",
                            description = "Adjust your facility type filter or search query."
                        )
                    }
                } else {
                    items(filteredClinics, key = { it.id }) { clinic ->
                        TeleHealthCard(testTag = "clinic_card_${clinic.id}") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(clinic.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        clinic.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TeleHealthStatusChip(
                                    label = if (clinic.demoData) "${clinic.type.label} · Demo" else clinic.type.label
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Hours: ${clinic.hours} · Phone: ${clinic.phone}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            TeleHealthOutlinedButton(
                                text = "Open Directions",
                                icon = Icons.Default.Directions,
                                onClick = {
                                    val geoUri = Uri.parse(
                                        "geo:${clinic.latitude},${clinic.longitude}?q=${Uri.encode(clinic.name)}"
                                    )
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
