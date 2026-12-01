package com.jetbase.telehealth.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    auth: FirebaseAuth = Firebase.auth
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Centralized repository for all Firebase Authentication, Cloud Firestore, and FCM token operations.
 * UI screens must never communicate with Firebase directly.
 */
class Repo(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val securePrefs: SecurePrefs? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        securePrefs = SecurePrefs(context.applicationContext)
    )

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun currentUser(): FirebaseUser? = auth.currentUser

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing TeleHealth data.")

    suspend fun signInWithGoogleIdToken(idToken: String): Result<FirebaseUser> = try {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = auth.signInWithCredential(credential).await()
        val user = result.user ?: error("Authenticated user missing from Firebase result.")
        Result.success(user)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("TeleHealthAuth", "Google credential exchange failed", e)
        Result.failure(e)
    }

    suspend fun ensureUserProfile(
        displayName: String,
        role: UserRole,
        specialty: String? = null,
        licenseNumber: String? = null,
        bloodType: String? = null,
        allergies: String? = null
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "${Config.COLLECTION_USERS}/$uid"
        return try {
            val docRef = db.collection(Config.COLLECTION_USERS).document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val profile = existing.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: error("Unable to read existing profile")
                Result.success(profile)
            } else {
                val safeName = displayName.trim().ifBlank { "TeleHealth User" }.take(80)
                val profile = UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    email = auth.currentUser?.email,
                    role = role.wireValue,
                    doctorVerified = false,
                    specialty = specialty?.takeIf { it.isNotBlank() },
                    licenseNumber = licenseNumber?.takeIf { it.isNotBlank() },
                    bloodType = bloodType?.trim()?.take(10)?.takeIf { it.isNotEmpty() },
                    allergies = allergies?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                    notificationsEnabled = true,
                    geofencingEnabled = false
                )
                docRef.set(profile.toCreateMap()).await()
                if (role == UserRole.DOCTOR) {
                    val doctorId = "doc_$uid"
                    val doctorPayload = mapOf(
                        "doctorId" to doctorId,
                        "userId" to uid,
                        "fullName" to safeName,
                        "specialty" to (specialty?.trim()?.take(80)?.ifBlank { "General Practice" } ?: "General Practice"),
                        "bio" to "Clinician account awaiting verification.",
                        "clinicId" to "unassigned",
                        "clinicName" to "TeleHealth Virtual Practice",
                        "yearsExperience" to 1L,
                        "consultationFeeUsd" to 60.0,
                        "availableSlots" to listOf("2026-12-01T10:00", "2026-12-02T14:00"),
                        "verified" to false,
                        "demoData" to false,
                        "rating" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection(Config.COLLECTION_DOCTORS).document(doctorId).set(doctorPayload).await()
                }
                Result.success(profile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath, auth)
            Result.failure(e)
        }
    }

    suspend fun syncFcmToken() {
        val uid = auth.currentUser?.uid ?: return
        val docPath = "${Config.COLLECTION_USERS}/$uid"
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isNotBlank()) {
                securePrefs?.putEncryptedString("fcm_token_$uid", token)
                val docRef = db.collection(Config.COLLECTION_USERS).document(uid)
                val snapshot = docRef.get().await()
                if (snapshot.exists()) {
                    docRef.update(
                        mapOf(
                            "fcmToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TeleHealthRepo", "FCM token sync skipped: ${e.message}")
            if (e is FirebaseFirestoreException) {
                handleFirestoreError(e, OperationType.UPDATE, docPath, auth)
            }
        }
    }

    suspend fun updateFcmTokenDirect(token: String) {
        val uid = auth.currentUser?.uid ?: return
        val docPath = "${Config.COLLECTION_USERS}/$uid"
        try {
            securePrefs?.putEncryptedString("fcm_token_$uid", token)
            val docRef = db.collection(Config.COLLECTION_USERS).document(uid)
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "fcmToken" to token.take(512),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath, auth)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "${Config.COLLECTION_USERS}/$userId"
        emitAll(
            db.collection(Config.COLLECTION_USERS).document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        phone: String?,
        dateOfBirth: String?,
        bloodType: String?,
        allergies: String?,
        specialty: String?,
        licenseNumber: String?,
        notificationsEnabled: Boolean,
        geofencingEnabled: Boolean
    ): Result<Unit> {
        val path = "${Config.COLLECTION_USERS}/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile update." }
            require(displayName.trim().isNotEmpty() && displayName.trim().length <= 80) {
                "Display name must be 1–80 characters."
            }
            val payload = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().take(80),
                "notificationsEnabled" to notificationsEnabled,
                "geofencingEnabled" to geofencingEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            phone?.trim()?.take(30)?.takeIf { it.isNotEmpty() }?.let { payload["phone"] = it }
            dateOfBirth?.trim()?.take(20)?.takeIf { it.isNotEmpty() }?.let { payload["dateOfBirth"] = it }
            bloodType?.trim()?.take(10)?.takeIf { it.isNotEmpty() }?.let { payload["bloodType"] = it }
            allergies?.trim()?.take(300)?.takeIf { it.isNotEmpty() }?.let { payload["allergies"] = it }
            specialty?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { payload["specialty"] = it }
            licenseNumber?.trim()?.take(60)?.takeIf { it.isNotEmpty() }?.let { payload["licenseNumber"] = it }

            db.collection(Config.COLLECTION_USERS).document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    fun observeDoctors(): Flow<List<Doctor>> = flow {
        val uid = requireUserId()
        val path = Config.COLLECTION_DOCTORS
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    val docs = snapshot.toObjects(
                        Doctor::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    docs.ifEmpty { DemoFallbackCatalog.doctors }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeClinics(): Flow<List<Clinic>> = flow {
        val uid = requireUserId()
        val path = Config.COLLECTION_CLINICS
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    val docs = snapshot.toObjects(
                        Clinic::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    docs.ifEmpty { DemoFallbackCatalog.clinics }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAppointments(userId: String): Flow<List<Appointment>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = Config.COLLECTION_APPOINTMENTS
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Appointment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.slotIso }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun bookAppointment(
        patientName: String,
        doctor: Doctor,
        slotIso: String,
        reason: String
    ): Result<String> {
        val path = Config.COLLECTION_APPOINTMENTS
        return try {
            val uid = requireUserId()
            val validationError = TeleHealthValidators.validateAppointmentBooking(doctor.doctorId, slotIso, reason)
            require(validationError == null) { validationError ?: "Invalid booking input." }

            val apptDocRef = db.collection(Config.COLLECTION_APPOINTMENTS).document()
            val appointmentId = apptDocRef.id
            val slotKey = TeleHealthValidators.buildSlotKey(doctor.doctorId, slotIso)
            val slotRef = db.collection(Config.COLLECTION_DOCTOR_SLOTS).document(slotKey)
            val participants = listOfNotNull(
                uid,
                doctor.userId.takeIf { it.isNotBlank() && it != uid }
            )
            val meetingRoomId = TeleHealthValidators.buildMeetingRoomId(appointmentId)

            db.runTransaction { transaction ->
                val existingSlot = transaction.get(slotRef)
                if (existingSlot.exists() && existingSlot.getString("status") == "booked") {
                    throw IllegalStateException("This slot is already booked. Please choose another available time.")
                }

                val apptPayload = mapOf(
                    "patientId" to uid,
                    "patientName" to patientName.trim().ifBlank { "Patient" }.take(80),
                    "doctorId" to doctor.doctorId.ifBlank { doctor.id },
                    "doctorUserId" to doctor.userId,
                    "doctorName" to doctor.fullName.take(80),
                    "specialty" to doctor.specialty.take(80),
                    "slotIso" to slotIso.take(40),
                    "slotKey" to slotKey,
                    "reason" to reason.trim().take(300),
                    "status" to AppointmentStatus.SCHEDULED.wireValue,
                    "meetingRoomId" to meetingRoomId,
                    "participantUids" to participants,
                    "demoConsultation" to doctor.demoData,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transaction.set(apptDocRef, apptPayload)

                if (existingSlot.exists()) {
                    transaction.update(
                        slotRef,
                        mapOf(
                            "patientId" to uid,
                            "appointmentId" to appointmentId,
                            "status" to "booked",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    transaction.set(
                        slotRef,
                        mapOf(
                            "doctorId" to doctor.doctorId.ifBlank { doctor.id },
                            "slotIso" to slotIso.take(40),
                            "appointmentId" to appointmentId,
                            "patientId" to uid,
                            "status" to "booked",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(appointmentId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateAppointmentStatus(
        appointment: Appointment,
        newStatus: AppointmentStatus
    ): Result<Unit> {
        val path = "${Config.COLLECTION_APPOINTMENTS}/${appointment.id}"
        return try {
            val uid = requireUserId()
            require(appointment.id.isNotBlank()) { "Appointment ID required." }
            check(uid in appointment.participantUids) { "Not authorized for this consultation." }

            val apptRef = db.collection(Config.COLLECTION_APPOINTMENTS).document(appointment.id)
            val slotRef = db.collection(Config.COLLECTION_DOCTOR_SLOTS).document(appointment.slotKey)

            db.runTransaction { transaction ->
                val slotSnap = if (newStatus == AppointmentStatus.CANCELLED && appointment.slotKey.isNotBlank()) {
                    transaction.get(slotRef)
                } else null

                transaction.update(
                    apptRef,
                    mapOf(
                        "status" to newStatus.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (slotSnap != null && slotSnap.exists() && slotSnap.getString("patientId") == uid) {
                    transaction.update(
                        slotRef,
                        mapOf(
                            "status" to "released",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun getAppointmentById(appointmentId: String): Result<Appointment?> {
        val path = "${Config.COLLECTION_APPOINTMENTS}/$appointmentId"
        return try {
            val uid = requireUserId()
            require(TeleHealthValidators.isValidId(appointmentId)) { "Invalid appointment identifier." }
            val snap = db.collection(Config.COLLECTION_APPOINTMENTS).document(appointmentId).get().await()
            if (!snap.exists()) return Result.success(null)
            val appt = snap.toObject(
                Appointment::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (appt != null && uid !in appt.participantUids) {
                return Result.failure(SecurityException("You are not authorized to join this consultation."))
            }
            Result.success(appt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path, auth)
            Result.failure(e)
        }
    }

    fun observeChats(userId: String): Flow<List<ChatThread>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = Config.COLLECTION_CHATS
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatThread::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt?.seconds ?: it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun getOrCreateChatThread(
        doctor: Doctor,
        patientName: String,
        appointmentId: String? = null
    ): Result<ChatThread> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val doctorKey = doctor.doctorId.ifBlank { doctor.id }
        val chatId = TeleHealthValidators.buildChatId(uid, doctorKey)
        val path = "${Config.COLLECTION_CHATS}/$chatId"
        return try {
            val docRef = db.collection(Config.COLLECTION_CHATS).document(chatId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val thread = existing.toObject(
                    ChatThread::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: error("Unable to read chat thread")
                Result.success(thread)
            } else {
                val participants = listOfNotNull(
                    uid,
                    doctor.userId.takeIf { it.isNotBlank() && it != uid }
                )
                val payload = mapOf(
                    "appointmentId" to appointmentId?.takeIf { it.isNotBlank() },
                    "patientId" to uid,
                    "doctorId" to doctorKey,
                    "doctorName" to doctor.fullName.take(80),
                    "patientName" to patientName.trim().ifBlank { "Patient" }.take(80),
                    "participantUids" to participants,
                    "lastMessage" to "Consultation chat started",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }.mapValues { it.value!! }
                docRef.set(payload).await()
                Result.success(
                    ChatThread(
                        id = chatId,
                        appointmentId = appointmentId,
                        patientId = uid,
                        doctorId = doctorKey,
                        doctorName = doctor.fullName,
                        patientName = patientName,
                        participantUids = participants,
                        lastMessage = "Consultation chat started"
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        if (chatId.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "${Config.COLLECTION_CHATS}/$chatId/${Config.SUBCOLLECTION_MESSAGES}"
        emitAll(
            db.collection(Config.COLLECTION_CHATS)
                .document(chatId)
                .collection(Config.SUBCOLLECTION_MESSAGES)
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun sendChatMessage(
        thread: ChatThread,
        senderName: String,
        body: String
    ): Result<Unit> {
        val path = "${Config.COLLECTION_CHATS}/${thread.id}/${Config.SUBCOLLECTION_MESSAGES}"
        return try {
            val uid = requireUserId()
            check(uid in thread.participantUids) { "You are not a participant in this conversation." }
            val trimmed = body.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 1000) {
                "Message must be 1–1000 characters."
            }

            val chatRef = db.collection(Config.COLLECTION_CHATS).document(thread.id)
            val msgRef = chatRef.collection(Config.SUBCOLLECTION_MESSAGES).document()
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to thread.id,
                    "senderId" to uid,
                    "senderName" to senderName.trim().ifBlank { "TeleHealth User" }.take(80),
                    "participantUids" to thread.participantUids,
                    "body" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessage" to trimmed.take(500),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    fun observeHealthRecords(userId: String): Flow<List<HealthRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = Config.COLLECTION_HEALTH_RECORDS
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HealthRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.recordedDate }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addHealthRecord(
        title: String,
        recordType: HealthRecordType,
        providerName: String,
        source: String,
        summary: String,
        recordedDate: String,
        attachmentUri: String? = null
    ): Result<Unit> {
        val path = Config.COLLECTION_HEALTH_RECORDS
        return try {
            val uid = requireUserId()
            val error = TeleHealthValidators.validateHealthRecord(title, providerName, recordedDate, summary)
            require(error == null) { error ?: "Invalid medical record." }

            val docRef = db.collection(path).document()
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(120),
                "recordType" to recordType.wireValue,
                "providerName" to providerName.trim().take(100),
                "source" to source.trim().ifBlank { "Patient Entry" }.take(80),
                "summary" to summary.trim().take(1000),
                "recordedDate" to recordedDate.trim().take(30),
                "attachmentUri" to attachmentUri?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }.mapValues { it.value!! }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteHealthRecord(recordId: String): Result<Unit> {
        val path = "${Config.COLLECTION_HEALTH_RECORDS}/$recordId"
        return try {
            requireUserId()
            require(TeleHealthValidators.isValidId(recordId)) { "Invalid record ID." }
            db.collection(Config.COLLECTION_HEALTH_RECORDS).document(recordId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    fun observeVitals(userId: String): Flow<List<VitalReading>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = Config.COLLECTION_VITALS
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VitalReading::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.measuredAtMillis }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveVitalReading(
        vitalType: VitalType,
        heartRateBpm: Int? = null,
        systolicMmHg: Int? = null,
        diastolicMmHg: Int? = null,
        source: String,
        measuredAtMillis: Long = System.currentTimeMillis(),
        notes: String? = null,
        deterministicDocId: String? = null
    ): Result<Unit> {
        val path = Config.COLLECTION_VITALS
        return try {
            val uid = requireUserId()
            val error = TeleHealthValidators.validateVitalInput(vitalType, heartRateBpm, systolicMmHg, diastolicMmHg)
            require(error == null) { error ?: "Invalid vital measurement." }

            val col = db.collection(path)
            val docRef = if (!deterministicDocId.isNullOrBlank() && TeleHealthValidators.isValidId(deterministicDocId)) {
                col.document(deterministicDocId)
            } else {
                col.document()
            }

            if (deterministicDocId != null && docRef.get().await().exists()) {
                return Result.success(Unit)
            }

            val payload = mapOf(
                "userId" to uid,
                "vitalType" to vitalType.wireValue,
                "heartRateBpm" to heartRateBpm?.toLong(),
                "systolicMmHg" to systolicMmHg?.toLong(),
                "diastolicMmHg" to diastolicMmHg?.toLong(),
                "source" to source.trim().ifBlank { "Manual Entry" }.take(80),
                "measuredAtMillis" to measuredAtMillis,
                "notes" to notes?.trim()?.take(250)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }.mapValues { it.value!! }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteVitalReading(vitalId: String): Result<Unit> {
        val path = "${Config.COLLECTION_VITALS}/$vitalId"
        return try {
            requireUserId()
            require(TeleHealthValidators.isValidId(vitalId)) { "Invalid vital ID." }
            db.collection(Config.COLLECTION_VITALS).document(vitalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    fun observeMedications(userId: String): Flow<List<Medication>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = Config.COLLECTION_MEDICATIONS
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Medication::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<Medication> { it.active }.thenBy { it.reminderHour }.thenBy { it.reminderMinute })
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveMedication(
        existingId: String? = null,
        name: String,
        dosage: String,
        frequency: String,
        reminderHour: Int,
        reminderMinute: Int,
        startDate: String,
        endDate: String?,
        active: Boolean,
        instructions: String?
    ): Result<String> {
        val path = Config.COLLECTION_MEDICATIONS
        return try {
            val uid = requireUserId()
            val error = TeleHealthValidators.validateMedicationInput(
                name, dosage, frequency, reminderHour, reminderMinute, startDate
            )
            require(error == null) { error ?: "Invalid medication entry." }

            if (existingId.isNullOrBlank()) {
                val docRef = db.collection(path).document()
                val payload = mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(100),
                    "dosage" to dosage.trim().take(60),
                    "frequency" to frequency.trim().take(60),
                    "reminderHour" to reminderHour.toLong(),
                    "reminderMinute" to reminderMinute.toLong(),
                    "startDate" to startDate.trim().take(30),
                    "endDate" to endDate?.trim()?.take(30)?.takeIf { it.isNotEmpty() },
                    "active" to active,
                    "instructions" to instructions?.trim()?.take(250)?.takeIf { it.isNotEmpty() },
                    "adherenceCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }.mapValues { it.value!! }
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = db.collection(path).document(existingId)
                val updates = mutableMapOf<String, Any>(
                    "name" to name.trim().take(100),
                    "dosage" to dosage.trim().take(60),
                    "frequency" to frequency.trim().take(60),
                    "reminderHour" to reminderHour.toLong(),
                    "reminderMinute" to reminderMinute.toLong(),
                    "startDate" to startDate.trim().take(30),
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                endDate?.trim()?.take(30)?.takeIf { it.isNotEmpty() }?.let { updates["endDate"] = it }
                instructions?.trim()?.take(250)?.takeIf { it.isNotEmpty() }?.let { updates["instructions"] = it }
                docRef.update(updates).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun markMedicationTaken(medication: Medication): Result<Unit> {
        val path = "${Config.COLLECTION_MEDICATIONS}/${medication.id}"
        return try {
            requireUserId()
            require(medication.id.isNotBlank()) { "Medication ID required." }
            db.collection(Config.COLLECTION_MEDICATIONS)
                .document(medication.id)
                .update(
                    mapOf(
                        "lastTakenAtMillis" to System.currentTimeMillis(),
                        "adherenceCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteMedication(medicationId: String): Result<Unit> {
        val path = "${Config.COLLECTION_MEDICATIONS}/$medicationId"
        return try {
            requireUserId()
            require(TeleHealthValidators.isValidId(medicationId)) { "Invalid medication ID." }
            db.collection(Config.COLLECTION_MEDICATIONS).document(medicationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    fun observeEmergencyContacts(userId: String): Flow<List<EmergencyContact>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = Config.COLLECTION_EMERGENCY_CONTACTS
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EmergencyContact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.primaryContact }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveEmergencyContact(
        name: String,
        relationship: String,
        phoneNumber: String,
        primaryContact: Boolean
    ): Result<Unit> {
        val path = Config.COLLECTION_EMERGENCY_CONTACTS
        return try {
            val uid = requireUserId()
            val error = TeleHealthValidators.validateEmergencyContact(name, relationship, phoneNumber)
            require(error == null) { error ?: "Invalid contact." }

            val docRef = db.collection(path).document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(80),
                    "relationship" to relationship.trim().take(50),
                    "phoneNumber" to phoneNumber.trim().take(30),
                    "primaryContact" to primaryContact,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteEmergencyContact(contactId: String): Result<Unit> {
        val path = "${Config.COLLECTION_EMERGENCY_CONTACTS}/$contactId"
        return try {
            requireUserId()
            require(TeleHealthValidators.isValidId(contactId)) { "Invalid contact ID." }
            db.collection(Config.COLLECTION_EMERGENCY_CONTACTS).document(contactId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path, auth)
        }
    }
}
