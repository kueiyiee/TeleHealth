package com.jetbase.telehealth.data

import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

data class AccountApplication(
    val userId: String,
    val displayName: String,
    val email: String,
    val role: String,
    val specialty: String,
    val licenseNumber: String,
    val qualifications: String,
    val clinicName: String,
    val yearsExperience: Long,
    val phone: String
)

class ApprovalRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("us-central1")
) {
    suspend fun listPendingAccounts(): Result<List<AccountApplication>> = runCatching {
        val response = functions.getHttpsCallable("listPendingAccounts").call().await()
        val data = response.data as? Map<*, *> ?: emptyMap<Any, Any>()
        val rows = data["accounts"] as? List<*> ?: emptyList<Any>()
        rows.mapNotNull { row ->
            val item = row as? Map<*, *> ?: return@mapNotNull null
            AccountApplication(
                userId = item["userId"] as? String ?: "",
                displayName = item["displayName"] as? String ?: "",
                email = item["email"] as? String ?: "",
                role = item["role"] as? String ?: "patient",
                specialty = item["specialty"] as? String ?: "",
                licenseNumber = item["licenseNumber"] as? String ?: "",
                qualifications = item["qualifications"] as? String ?: "",
                clinicName = item["clinicName"] as? String ?: "",
                yearsExperience = (item["yearsExperience"] as? Number)?.toLong() ?: 0L,
                phone = item["phone"] as? String ?: ""
            )
        }
    }

    suspend fun review(userId: String, decision: String, reason: String = ""): Result<Unit> = runCatching {
        functions.getHttpsCallable("reviewAccountApplication").call(
            mapOf("userId" to userId, "decision" to decision, "reason" to reason)
        ).await()
        Unit
    }
}
