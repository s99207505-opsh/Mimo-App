package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ThemeStyle
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

interface ChatStore {
    fun observeUserProfile(userId: String): Flow<UserProfile?>
    suspend fun ensureUserProfile(userId: String, defaultDisplayName: String): Result<Unit>
    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        customInstructions: String,
        defaultMode: AssistantMode,
        themeStyle: ThemeStyle
    ): Result<Unit>
    fun observeConversations(userId: String): Flow<List<Conversation>>
    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>>
    suspend fun createConversationWithFirstMessage(
        userId: String,
        title: String,
        assistantMode: AssistantMode,
        firstUserText: String,
        hasAttachment: Boolean,
        attachmentNote: String?
    ): Result<String>
    suspend fun addMessageAndUpdateConversation(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        hasAttachment: Boolean,
        attachmentNote: String?,
        sequence: Long,
        updatedTitle: String? = null
    ): Result<String>
    suspend fun updateMessageText(
        userId: String,
        conversationId: String,
        messageId: String,
        newText: String
    ): Result<Unit>
    suspend fun renameConversation(
        userId: String,
        conversationId: String,
        newTitle: String
    ): Result<Unit>
    suspend fun togglePinConversation(
        userId: String,
        conversationId: String,
        pinned: Boolean
    ): Result<Unit>
    suspend fun updateConversationMode(
        userId: String,
        conversationId: String,
        mode: AssistantMode
    ): Result<Unit>
    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit>
}

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : ChatStore {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAuthorizedUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Usuário precisa estar autenticado com o Google.")
        check(uid == expectedUserId) { "Usuário autenticado diverge do escopo solicitado." }
        return uid
    }

    private fun clampString(value: String, maxLen: Int, fallback: String = ""): String {
        val trimmed = value.trim()
        val safe = if (trimmed.isEmpty()) fallback else trimmed
        return if (safe.length > maxLen) safe.take(maxLen) else safe
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireAuthorizedUser(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun ensureUserProfile(userId: String, defaultDisplayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = clampString(defaultDisplayName, 60, fallback = "Usuário")
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "customInstructions" to "",
                    "defaultMode" to AssistantMode.GENERAL.firestoreValue,
                    "themeStyle" to ThemeStyle.OBSIDIAN.firestoreValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        customInstructions: String,
        defaultMode: AssistantMode,
        themeStyle: ThemeStyle
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val safeName = clampString(displayName, 60, fallback = "Usuário")
            val safeInstructions = customInstructions.trim().take(1000)
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "displayName" to safeName,
                    "customInstructions" to safeInstructions,
                    "defaultMode" to defaultMode.firestoreValue,
                    "themeStyle" to themeStyle.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val uid = requireAuthorizedUser(userId)
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<Conversation> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireAuthorizedUser(userId)
        require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sequence }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun createConversationWithFirstMessage(
        userId: String,
        title: String,
        assistantMode: AssistantMode,
        firstUserText: String,
        hasAttachment: Boolean,
        attachmentNote: String?
    ): Result<String> {
        var path = "users/$userId/conversations"
        return try {
            val uid = requireAuthorizedUser(userId)
            val safeTitle = clampString(title, 120, fallback = "Nova conversa")
            val safeText = clampString(firstUserText, 32000, fallback = "Imagem enviada")
            val safePreview = safeText.replace('\n', ' ').take(200)
            val safeNote = attachmentNote?.trim()?.take(120)?.takeIf { it.isNotEmpty() }

            val convRef = db.collection("users").document(uid).collection("conversations").document()
            val msgRef = convRef.collection("messages").document()
            path = convRef.path

            val convPayload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "preview" to safePreview,
                "assistantMode" to assistantMode.firestoreValue,
                "pinned" to false,
                "messageCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            @Suppress("UNCHECKED_CAST")
            val msgPayload = mapOf(
                "userId" to uid,
                "conversationId" to convRef.id,
                "role" to "user",
                "text" to safeText,
                "hasAttachment" to hasAttachment,
                "attachmentNote" to safeNote,
                "sequence" to 1L,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.runBatch { batch ->
                batch.set(convRef, convPayload)
                batch.set(msgRef, msgPayload)
            }.await()

            Result.success(convRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun addMessageAndUpdateConversation(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        hasAttachment: Boolean,
        attachmentNote: String?,
        sequence: Long,
        updatedTitle: String?
    ): Result<String> {
        val path = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            val safeRole = if (role == "model") "model" else "user"
            val safeText = clampString(text, 32000, fallback = "...")
            val safePreview = safeText.replace('\n', ' ').take(200)
            val safeNote = attachmentNote?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val safeSequence = sequence.coerceIn(0L, 100000L)

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()

            @Suppress("UNCHECKED_CAST")
            val msgPayload = mapOf(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to safeRole,
                "text" to safeText,
                "hasAttachment" to hasAttachment,
                "attachmentNote" to safeNote,
                "sequence" to safeSequence,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val convUpdates = mutableMapOf<String, Any>(
                "preview" to safePreview,
                "messageCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updatedTitle.isNullOrBlank()) {
                convUpdates["title"] = clampString(updatedTitle, 120, fallback = "Nova conversa")
            }

            db.runBatch { batch ->
                batch.set(msgRef, msgPayload)
                batch.update(convRef, convUpdates)
            }.await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateMessageText(
        userId: String,
        conversationId: String,
        messageId: String,
        newText: String
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(conversationId.isNotBlank() && messageId.isNotBlank())
            val safeText = clampString(newText, 32000, fallback = "...")
            val msgRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
            msgRef.update(mapOf("text" to safeText)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun renameConversation(
        userId: String,
        conversationId: String,
        newTitle: String
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(conversationId.isNotBlank())
            val safeTitle = clampString(newTitle, 120, fallback = "Nova conversa")
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun togglePinConversation(
        userId: String,
        conversationId: String,
        pinned: Boolean
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(conversationId.isNotBlank())
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateConversationMode(
        userId: String,
        conversationId: String,
        mode: AssistantMode
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(conversationId.isNotBlank())
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "assistantMode" to mode.firestoreValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(conversationId.isNotBlank())
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val messagesSnap = convRef.collection("messages").get().await()
            val docs = messagesSnap.documents
            for (chunk in docs.chunked(400)) {
                db.runBatch { batch ->
                    chunk.forEach { batch.delete(it.reference) }
                }.await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

/**
 * Temporary local in-memory ChatStore for the Guest Preview test mode.
 * Keeps all preview data local in memory so unauthenticated users can inspect the UI and chat with
 * Firebase AI Logic without ever touching Cloud Firestore.
 */
class InMemoryPreviewChatStore : ChatStore {
    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val conversationsFlow = MutableStateFlow<List<Conversation>>(emptyList())
    private val messagesByConvFlow = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = profileFlow.asStateFlow()

    override suspend fun ensureUserProfile(userId: String, defaultDisplayName: String): Result<Unit> {
        if (profileFlow.value == null) {
            profileFlow.value = UserProfile(
                userId = userId,
                displayName = defaultDisplayName.ifBlank { "Visitante" },
                customInstructions = "",
                defaultMode = AssistantMode.GENERAL.firestoreValue,
                themeStyle = ThemeStyle.OBSIDIAN.firestoreValue,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
        }
        return Result.success(Unit)
    }

    override suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        customInstructions: String,
        defaultMode: AssistantMode,
        themeStyle: ThemeStyle
    ): Result<Unit> {
        val prev = profileFlow.value
        profileFlow.value = UserProfile(
            userId = userId,
            displayName = displayName.trim().ifBlank { "Visitante" }.take(60),
            customInstructions = customInstructions.trim().take(1000),
            defaultMode = defaultMode.firestoreValue,
            themeStyle = themeStyle.firestoreValue,
            createdAt = prev?.createdAt ?: Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        return Result.success(Unit)
    }

    override fun observeConversations(userId: String): Flow<List<Conversation>> =
        conversationsFlow.map { list ->
            list.sortedWith(
                compareByDescending<Conversation> { it.pinned }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            )
        }

    override fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> =
        messagesByConvFlow.map { map ->
            map[conversationId].orEmpty().sortedBy { it.sequence }
        }

    override suspend fun createConversationWithFirstMessage(
        userId: String,
        title: String,
        assistantMode: AssistantMode,
        firstUserText: String,
        hasAttachment: Boolean,
        attachmentNote: String?
    ): Result<String> {
        val convId = "preview_${UUID.randomUUID()}"
        val now = Timestamp.now()
        val safeTitle = title.trim().ifBlank { "Nova conversa" }.take(120)
        val safeText = firstUserText.trim().ifBlank { "Imagem enviada" }.take(32000)

        val conv = Conversation(
            id = convId,
            userId = userId,
            title = safeTitle,
            preview = safeText.replace('\n', ' ').take(200),
            assistantMode = assistantMode.firestoreValue,
            pinned = false,
            messageCount = 1L,
            createdAt = now,
            updatedAt = now
        )
        val msg = ChatMessage(
            id = "msg_${UUID.randomUUID()}",
            userId = userId,
            conversationId = convId,
            role = "user",
            text = safeText,
            hasAttachment = hasAttachment,
            attachmentNote = attachmentNote?.take(120),
            sequence = 1L,
            createdAt = now
        )
        conversationsFlow.value = listOf(conv) + conversationsFlow.value
        messagesByConvFlow.value = messagesByConvFlow.value + (convId to listOf(msg))
        return Result.success(convId)
    }

    override suspend fun addMessageAndUpdateConversation(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        hasAttachment: Boolean,
        attachmentNote: String?,
        sequence: Long,
        updatedTitle: String?
    ): Result<String> {
        val msgId = "msg_${UUID.randomUUID()}"
        val now = Timestamp.now()
        val safeText = text.trim().ifBlank { "..." }.take(32000)
        val msg = ChatMessage(
            id = msgId,
            userId = userId,
            conversationId = conversationId,
            role = if (role == "model") "model" else "user",
            text = safeText,
            hasAttachment = hasAttachment,
            attachmentNote = attachmentNote?.take(120),
            sequence = sequence,
            createdAt = now
        )
        val currentMsgs = messagesByConvFlow.value[conversationId].orEmpty()
        messagesByConvFlow.value = messagesByConvFlow.value + (conversationId to (currentMsgs + msg))
        conversationsFlow.value = conversationsFlow.value.map { conv ->
            if (conv.id == conversationId) {
                conv.copy(
                    title = updatedTitle?.takeIf { it.isNotBlank() }?.take(120) ?: conv.title,
                    preview = safeText.replace('\n', ' ').take(200),
                    messageCount = conv.messageCount + 1L,
                    updatedAt = now
                )
            } else {
                conv
            }
        }
        return Result.success(msgId)
    }

    override suspend fun updateMessageText(
        userId: String,
        conversationId: String,
        messageId: String,
        newText: String
    ): Result<Unit> {
        val updated = messagesByConvFlow.value[conversationId].orEmpty().map { msg ->
            if (msg.id == messageId) msg.copy(text = newText.trim().take(32000)) else msg
        }
        messagesByConvFlow.value = messagesByConvFlow.value + (conversationId to updated)
        return Result.success(Unit)
    }

    override suspend fun renameConversation(
        userId: String,
        conversationId: String,
        newTitle: String
    ): Result<Unit> {
        conversationsFlow.value = conversationsFlow.value.map { conv ->
            if (conv.id == conversationId) {
                conv.copy(title = newTitle.trim().ifBlank { "Nova conversa" }.take(120), updatedAt = Timestamp.now())
            } else {
                conv
            }
        }
        return Result.success(Unit)
    }

    override suspend fun togglePinConversation(
        userId: String,
        conversationId: String,
        pinned: Boolean
    ): Result<Unit> {
        conversationsFlow.value = conversationsFlow.value.map { conv ->
            if (conv.id == conversationId) conv.copy(pinned = pinned, updatedAt = Timestamp.now()) else conv
        }
        return Result.success(Unit)
    }

    override suspend fun updateConversationMode(
        userId: String,
        conversationId: String,
        mode: AssistantMode
    ): Result<Unit> {
        conversationsFlow.value = conversationsFlow.value.map { conv ->
            if (conv.id == conversationId) conv.copy(assistantMode = mode.firestoreValue, updatedAt = Timestamp.now()) else conv
        }
        return Result.success(Unit)
    }

    override suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        conversationsFlow.value = conversationsFlow.value.filterNot { it.id == conversationId }
        messagesByConvFlow.value = messagesByConvFlow.value - conversationId
        return Result.success(Unit)
    }
}
