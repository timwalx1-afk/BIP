package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ActionStatus
import com.example.data.model.BipPersonality
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MemorySource
import com.example.data.model.TaskReminder
import com.example.data.model.UserSettings
import com.example.data.model.WakeWordMode
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class BipRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun newFirestoreId(): String = UUID.randomUUID().toString().replace("-", "_")

    // ---- User Settings ----

    fun observeSettings(userId: String): Flow<UserSettings?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/profile/settings"
        emitAll(
            db.collection("users").document(userId)
                .collection("profile").document("settings")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun ensureDefaultSettings(displayName: String): Result<UserSettings> {
        var docPath = "users/unauthenticated/profile/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("profile").document("settings")
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserSettings(userId = uid, displayName = displayName.take(80))
                Result.success(existing)
            } else {
                val safeName = displayName.trim().take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredLanguage" to "en-US",
                    "selectedVoiceName" to "",
                    "speechRate" to 1.0,
                    "speechPitch" to 1.0,
                    "personality" to BipPersonality.CONFIDENT_WARM.name,
                    "wakeWordMode" to WakeWordMode.IN_APP.name,
                    "customInstructions" to "",
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(UserSettings(id = "settings", userId = uid, displayName = safeName))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(settings: UserSettings): Result<Unit> {
        var docPath = "users/unauthenticated/profile/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("profile").document("settings")
            docPath = ref.path
            val snap = ref.get().await()
            val safeName = settings.displayName.trim().take(80)
            val safeLang = settings.preferredLanguage.trim().ifBlank { "en-US" }.take(16)
            val safeVoice = settings.selectedVoiceName.trim().take(120)
            val safeRate = settings.speechRate.coerceIn(0.5, 2.0)
            val safePitch = settings.speechPitch.coerceIn(0.5, 2.0)
            val safePersonality = BipPersonality.fromRaw(settings.personality).name
            val safeWake = WakeWordMode.fromRaw(settings.wakeWordMode).name
            val safeInstructions = settings.customInstructions.trim().take(500)

            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "preferredLanguage" to safeLang,
                        "selectedVoiceName" to safeVoice,
                        "speechRate" to safeRate,
                        "speechPitch" to safePitch,
                        "personality" to safePersonality,
                        "wakeWordMode" to safeWake,
                        "customInstructions" to safeInstructions,
                        "notificationsEnabled" to settings.notificationsEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "displayName" to safeName,
                        "preferredLanguage" to safeLang,
                        "selectedVoiceName" to safeVoice,
                        "speechRate" to safeRate,
                        "speechPitch" to safePitch,
                        "personality" to safePersonality,
                        "wakeWordMode" to safeWake,
                        "customInstructions" to safeInstructions,
                        "notificationsEnabled" to settings.notificationsEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ---- Conversations & Messages ----

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users").document(userId).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        require(userId.isNotBlank() && conversationId.isNotBlank()) { "IDs must not be blank" }
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createConversation(title: String, languageCode: String): Result<String> {
        var docPath = "users/unauthenticated/conversations"
        return try {
            val uid = requireUserId()
            val convId = "conv_${newFirestoreId()}"
            val ref = db.collection("users").document(uid).collection("conversations").document(convId)
            docPath = ref.path
            val safeTitle = title.trim().ifBlank { "New Conversation" }.take(120)
            val safeLang = languageCode.trim().ifBlank { "en-US" }.take(16)
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "preview" to "",
                    "languageCode" to safeLang,
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        conversationId: String,
        role: String,
        content: String,
        languageCode: String,
        actionType: String? = null,
        actionSummary: String? = null,
        actionStatus: ActionStatus? = null,
        updateTitleIfFirst: Boolean = false
    ): Result<String> {
        var docPath = "users/unauthenticated/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val safeRole = if (role == "assistant") "assistant" else "user"
            val safeContent = content.trim().ifBlank { " " }.take(12000)
            val msgId = "msg_${newFirestoreId()}"
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document(msgId)
            docPath = msgRef.path

            val msgPayload = buildMap<String, Any> {
                put("userId", uid)
                put("role", safeRole)
                put("content", safeContent)
                actionType?.takeIf { it.isNotBlank() }?.let { put("actionType", it.take(64)) }
                actionSummary?.takeIf { it.isNotBlank() }?.let { put("actionSummary", it.take(500)) }
                actionStatus?.let { put("actionStatus", it.name) }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            msgRef.set(msgPayload).await()

            val convUpdate = buildMap<String, Any> {
                put("preview", safeContent.replace("\n", " ").take(240))
                put("languageCode", languageCode.trim().ifBlank { "en-US" }.take(16))
                put("messageCount", FieldValue.increment(1L))
                put("updatedAt", FieldValue.serverTimestamp())
                if (updateTitleIfFirst && safeRole == "user") {
                    put("title", safeContent.replace("\n", " ").take(56).ifBlank { "Voice Chat" })
                }
            }
            convRef.update(convUpdate).await()
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMessageActionStatus(
        conversationId: String,
        messageId: String,
        status: ActionStatus,
        summaryOverride: String? = null
    ): Result<Unit> {
        var docPath = "users/unauthenticated/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
            docPath = msgRef.path
            val updateMap = buildMap<String, Any> {
                put("actionStatus", status.name)
                summaryOverride?.takeIf { it.isNotBlank() }?.let { put("actionSummary", it.take(500)) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            msgRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var docPath = "users/unauthenticated/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            docPath = convRef.path
            val msgs = convRef.collection("messages").get().await()
            val batch = db.batch()
            for (doc in msgs.documents) {
                batch.delete(doc.reference)
            }
            batch.delete(convRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllConversations(): Result<Unit> {
        var docPath = "users/unauthenticated/conversations"
        return try {
            val uid = requireUserId()
            val convsRef = db.collection("users").document(uid).collection("conversations")
            docPath = convsRef.path
            val convDocs = convsRef.get().await()
            for (conv in convDocs.documents) {
                deleteConversation(conv.id).getOrThrow()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Personal Memory ----

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/memories"
        emitAll(
            db.collection("users").document(userId).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MemoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addMemory(
        category: MemoryCategory,
        content: String,
        pinned: Boolean = false,
        source: MemorySource = MemorySource.MANUAL
    ): Result<String> {
        var docPath = "users/unauthenticated/memories"
        return try {
            val uid = requireUserId()
            val cleanContent = content.trim().take(600)
            require(cleanContent.isNotEmpty()) { "Memory content cannot be empty" }
            val memId = "mem_${newFirestoreId()}"
            val ref = db.collection("users").document(uid).collection("memories").document(memId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "category" to category.name,
                    "content" to cleanContent,
                    "pinned" to pinned,
                    "source" to source.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(memId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        memoryId: String,
        category: MemoryCategory,
        content: String,
        pinned: Boolean
    ): Result<Unit> {
        var docPath = "users/unauthenticated/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val cleanContent = content.trim().take(600)
            require(memoryId.isNotBlank() && cleanContent.isNotEmpty()) { "Invalid memory update" }
            val ref = db.collection("users").document(uid).collection("memories").document(memoryId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "category" to category.name,
                    "content" to cleanContent,
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var docPath = "users/unauthenticated/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("memories").document(memoryId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- Tasks & Reminders ----

    fun observeTasks(userId: String): Flow<List<TaskReminder>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/tasks"
        emitAll(
            db.collection("users").document(userId).collection("tasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TaskReminder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addTask(
        title: String,
        notes: String = "",
        dueEpochMs: Long? = null,
        alarmId: Long = 0L
    ): Result<String> {
        var docPath = "users/unauthenticated/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty" }
            val taskId = "task_${newFirestoreId()}"
            val ref = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = ref.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("title", cleanTitle)
                put("notes", notes.trim().take(500))
                if (dueEpochMs != null && dueEpochMs >= 0L) {
                    put("dueEpochMs", dueEpochMs)
                }
                put("completed", false)
                put("alarmId", alarmId.coerceAtLeast(0L))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(taskId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(taskId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/unauthenticated/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        var docPath = "users/unauthenticated/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun unwrapAndLogFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        userId: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) {
            throw error
        }
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
