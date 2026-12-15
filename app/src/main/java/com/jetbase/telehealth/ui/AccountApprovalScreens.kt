package com.jetbase.telehealth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jetbase.telehealth.data.AccountApplication
import com.jetbase.telehealth.data.ApprovalRepository
import kotlinx.coroutines.launch

@Composable
fun AccountPendingScreen(
    accountStatus: String,
    onSignOut: () -> Unit
) {
    val rejected = accountStatus == "rejected"
    val suspended = accountStatus == "suspended"
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = when {
                    rejected -> "Application not approved"
                    suspended -> "Account suspended"
                    else -> "Application under review"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    rejected -> "The administrator has not approved this application. Contact the TeleHealth support team for further information."
                    suspended -> "Access to this account has been suspended by an administrator. Contact the support team for assistance."
                    else -> "Your account has been submitted successfully. You will be able to access TeleHealth after an administrator approves your application."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = onSignOut) { Text("Sign out") }
        }
    }
}

@Composable
fun AdminReviewScreen(
    repository: ApprovalRepository = remember { ApprovalRepository() },
    onSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf<List<AccountApplication>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busyUserId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        loading = true
        val result = repository.listPendingAccounts()
        accounts = result.getOrElse {
            message = it.localizedMessage ?: "Unable to load pending applications."
            emptyList()
        }
        loading = false
    }

    LaunchedEffect(Unit) { refresh() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Administrator", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Account approval centre", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onSignOut) { Text("Sign out") }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pending applications", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { scope.launch { refresh() } }, enabled = !loading) { Text("Refresh") }
            }
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message!!, color = MaterialTheme.colorScheme.error)
            }
            if (loading) {
                Spacer(Modifier.height(28.dp))
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            } else if (accounts.isEmpty()) {
                Spacer(Modifier.height(28.dp))
                Text("There are no pending applications.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(accounts, key = { it.userId }) { account ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(account.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(account.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(6.dp))
                                Text("Role: ${account.role.replaceFirstChar { it.uppercase() }}")
                                if (account.role == "doctor") {
                                    Text("Specialty: ${account.specialty}")
                                    Text("Licence: ${account.licenseNumber}")
                                    if (account.qualifications.isNotBlank()) Text("Qualifications: ${account.qualifications}")
                                    if (account.clinicName.isNotBlank()) Text("Clinic: ${account.clinicName}")
                                    Text("Experience: ${account.yearsExperience} years")
                                }
                                if (account.phone.isNotBlank()) Text("Phone: ${account.phone}")
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                busyUserId = account.userId
                                                val result = repository.review(account.userId, "approved", "Approved by administrator")
                                                message = if (result.isSuccess) "Account approved." else result.exceptionOrNull()?.localizedMessage ?: "Approval failed."
                                                busyUserId = null
                                                refresh()
                                            }
                                        },
                                        enabled = busyUserId == null
                                    ) { Text(if (busyUserId == account.userId) "Working..." else "Approve") }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                busyUserId = account.userId
                                                val result = repository.review(account.userId, "rejected", "Not approved by administrator")
                                                message = if (result.isSuccess) "Application rejected." else result.exceptionOrNull()?.localizedMessage ?: "Rejection failed."
                                                busyUserId = null
                                                refresh()
                                            }
                                        },
                                        enabled = busyUserId == null
                                    ) { Text("Reject") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
