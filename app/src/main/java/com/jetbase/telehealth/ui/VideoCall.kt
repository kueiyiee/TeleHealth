package com.jetbase.telehealth.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.jetbase.telehealth.data.Appointment
import com.jetbase.telehealth.data.AppointmentStatus
import com.jetbase.telehealth.data.Config

private enum class CallConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    FAILED
}

@Composable
fun VideoCallScreen(
    appointmentId: String,
    loadAppointment: suspend (String) -> Result<Appointment?>,
    onUpdateAppointmentStatus: (Appointment, AppointmentStatus) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var appointment by remember { mutableStateOf<Appointment?>(null) }
    var authError by remember { mutableStateOf<String?>(null) }
    var loadingAppt by remember { mutableStateOf(true) }
    var callState by remember { mutableStateOf(CallConnectionState.IDLE) }
    var callErrorDetail by remember { mutableStateOf<String?>(null) }

    var hasMediaPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMediaPermissions =
            (results[Manifest.permission.CAMERA] == true) &&
            (results[Manifest.permission.RECORD_AUDIO] == true)
    }

    LaunchedEffect(appointmentId) {
        loadingAppt = true
        val res = loadAppointment(appointmentId)
        loadingAppt = false
        res.onSuccess { appt ->
            if (appt == null) {
                authError = "Appointment not found."
            } else if (appt.appointmentStatus == AppointmentStatus.CANCELLED) {
                authError = "This appointment has been cancelled and cannot be joined."
            } else {
                appointment = appt
            }
        }.onFailure { err ->
            authError = err.localizedMessage ?: "Not authorized to access this consultation."
        }
    }

    Scaffold(
        topBar = {
            TeleHealthTopBar(
                title = "Video Consultation",
                subtitle = appointment?.doctorName ?: "Jitsi Meet Secure Room",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            when {
                loadingAppt -> TeleHealthLoadingView("Verifying consultation access...")
                authError != null -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        TeleHealthBanner(message = authError!!, severity = BannerSeverity.ERROR)
                        Spacer(modifier = Modifier.height(12.dp))
                        TeleHealthOutlinedButton(
                            text = "Return",
                            onClick = onBackClick,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                appointment != null -> {
                    val appt = appointment!!
                    val meetingUrl = "${Config.JITSI_SERVER_URL}/${appt.meetingRoomId}"

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TeleHealthCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(appt.doctorName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${appt.specialty} · ${appt.slotIso.replace("T", " ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TeleHealthStatusChip(label = callState.name)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Private appointment-locked room (${appt.meetingRoomId.take(24)}…)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!hasMediaPermissions) {
                            TeleHealthCard {
                                Text("Camera & Microphone Required", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "TeleHealth needs Camera and Microphone permissions to join your Jitsi Meet video consultation.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                TeleHealthPrimaryButton(
                                    text = "Grant Camera & Audio Access",
                                    icon = Icons.Default.Videocam,
                                    onClick = {
                                        mediaPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.CAMERA,
                                                Manifest.permission.RECORD_AUDIO
                                            )
                                        )
                                    },
                                    testTag = "grant_video_permissions_button"
                                )
                            }
                        } else if (callState == CallConnectionState.IDLE || callState == CallConnectionState.DISCONNECTED) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (callState == CallConnectionState.DISCONNECTED) {
                                    TeleHealthBanner(
                                        message = "Disconnected from consultation room.",
                                        severity = BannerSeverity.INFO
                                    )
                                }
                                TeleHealthCard {
                                    Text("Ready to Connect", style = MaterialTheme.typography.titleLarge)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        "Reason: ${appt.reason}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    TeleHealthPrimaryButton(
                                        text = if (callState == CallConnectionState.DISCONNECTED) "Rejoin Consultation" else "Start Video Consultation",
                                        icon = Icons.Default.VideoCall,
                                        onClick = {
                                            callErrorDetail = null
                                            callState = CallConnectionState.CONNECTING
                                            if (appt.appointmentStatus == AppointmentStatus.SCHEDULED) {
                                                onUpdateAppointmentStatus(appt, AppointmentStatus.IN_PROGRESS)
                                            }
                                        },
                                        testTag = "start_video_call_button"
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    TeleHealthOutlinedButton(
                                        text = "Open in External Jitsi / Browser",
                                        icon = Icons.Default.OpenInBrowser,
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(meetingUrl))
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        } else if (callState == CallConnectionState.FAILED) {
                            TeleHealthBanner(
                                message = callErrorDetail ?: "Video connection failed. Check your internet connection and retry.",
                                severity = BannerSeverity.ERROR
                            )
                            TeleHealthPrimaryButton(
                                text = "Retry Connection",
                                icon = Icons.Default.Refresh,
                                onClick = {
                                    callErrorDetail = null
                                    callState = CallConnectionState.CONNECTING
                                }
                            )
                        } else {
                            // Active Jitsi Meet session inside WebView
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                JitsiWebViewContainer(
                                    meetingUrl = meetingUrl,
                                    onPageLoaded = { callState = CallConnectionState.CONNECTED },
                                    onError = { msg ->
                                        callErrorDetail = msg
                                        callState = CallConnectionState.FAILED
                                    }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TeleHealthDangerButton(
                                    text = "Leave Call",
                                    icon = Icons.Default.CallEnd,
                                    onClick = { callState = CallConnectionState.DISCONNECTED },
                                    modifier = Modifier.weight(1f),
                                    testTag = "end_video_call_button"
                                )
                                TeleHealthOutlinedButton(
                                    text = "Complete Visit",
                                    icon = Icons.Default.CheckCircle,
                                    onClick = {
                                        onUpdateAppointmentStatus(appt, AppointmentStatus.COMPLETED)
                                        callState = CallConnectionState.DISCONNECTED
                                    },
                                    modifier = Modifier.weight(1f),
                                    testTag = "complete_visit_button"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun JitsiWebViewContainer(
    meetingUrl: String,
    onPageLoaded: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val webView = remember(context) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    onPageLoaded()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        onError("Unable to reach Jitsi Meet (${error?.description ?: "network error"}). Ensure internet connectivity is available.")
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.grant(request.resources)
                }
            }
            loadUrl(meetingUrl)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize()
    )
}
