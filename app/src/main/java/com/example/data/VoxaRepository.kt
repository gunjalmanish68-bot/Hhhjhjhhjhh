package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class VoxaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing Voxa.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun agentsCol(uid: String) = userDoc(uid).collection("agents")
    private fun schedulesCol(uid: String) = userDoc(uid).collection("schedules")
    private fun tasksCol(uid: String) = userDoc(uid).collection("tasks")
    private fun threadsCol(uid: String) = userDoc(uid).collection("threads")
    private fun messagesCol(uid: String, threadId: String) =
        threadsCol(uid).document(threadId).collection("messages")

    private fun <T> logFlowError(path: String, op: OperationType, flow: Flow<T>, uid: String): Flow<T> =
        flow.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            logFlowError(
                path,
                OperationType.GET,
                userDoc(uid).snapshots().map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                },
                uid
            )
        )
    }

    fun observeAgents(uid: String): Flow<List<Agent>> = flow {
        val path = "users/$uid/agents"
        emitAll(
            logFlowError(
                path,
                OperationType.LIST,
                agentsCol(uid).snapshots().map { snap ->
                    snap.toObjects(Agent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                },
                uid
            )
        )
    }

    fun observeSchedules(uid: String): Flow<List<CallSchedule>> = flow {
        val path = "users/$uid/schedules"
        emitAll(
            logFlowError(
                path,
                OperationType.LIST,
                schedulesCol(uid).snapshots().map { snap ->
                    snap.toObjects(CallSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<CallSchedule> { !it.enabled }.thenBy { it.hour * 60 + it.minute })
                },
                uid
            )
        )
    }

    fun observeTasks(uid: String): Flow<List<AgentTask>> = flow {
        val path = "users/$uid/tasks"
        emitAll(
            logFlowError(
                path,
                OperationType.LIST,
                tasksCol(uid).snapshots().map { snap ->
                    snap.toObjects(AgentTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                },
                uid
            )
        )
    }

    fun observeThreads(uid: String): Flow<List<ConversationThread>> = flow {
        val path = "users/$uid/threads"
        emitAll(
            logFlowError(
                path,
                OperationType.LIST,
                threadsCol(uid).snapshots().map { snap ->
                    snap.toObjects(ConversationThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                },
                uid
            )
        )
    }

    fun observeMessages(uid: String, threadId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$uid/threads/$threadId/messages"
        emitAll(
            logFlowError(
                path,
                OperationType.LIST,
                messagesCol(uid, threadId)
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    },
                uid
            )
        )
    }

    suspend fun ensureUserProfile(uid: String, displayName: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                userDoc(uid).set(
                    mapOf(
                        "displayName" to displayName.trim().take(80),
                        "defaultVideoOn" to true,
                        "defaultSpeechRate" to 1.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        uid: String,
        displayName: String,
        defaultVideoOn: Boolean,
        defaultSpeechRate: Double,
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            userDoc(uid).update(
                mapOf(
                    "displayName" to displayName.trim().take(80),
                    "defaultVideoOn" to defaultVideoOn,
                    "defaultSpeechRate" to defaultSpeechRate.coerceIn(0.7, 1.5),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun createAgent(
        uid: String,
        name: String,
        roleCategory: AgentRoleCategory,
        tagline: String,
        personaPrompt: String,
        companyName: String,
        voiceStyle: VoiceStyle,
        colorToken: ColorToken,
        videoDefault: Boolean,
        greeting: String,
        currentCount: Int,
    ): Result<Agent> {
        var path = "users/$uid/agents"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            require(currentCount < MAX_AGENTS_LIMIT) { "Maximum $MAX_AGENTS_LIMIT agents reached." }
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Agent name is required." }
            val cleanPrompt = personaPrompt.trim().take(2000).ifEmpty {
                "Be a helpful, engaging ${roleCategory.label.lowercase()} AI companion."
            }
            val cleanGreeting = greeting.trim().take(300).ifEmpty {
                "Hey! I'm $cleanName, ready to talk whenever you are."
            }
            val docRef = agentsCol(uid).document()
            path = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "roleCategory" to roleCategory.name,
                "tagline" to tagline.trim().take(120),
                "personaPrompt" to cleanPrompt,
                "companyName" to companyName.trim().take(80),
                "voiceStyle" to voiceStyle.name,
                "colorToken" to colorToken.name,
                "videoDefault" to videoDefault,
                "greeting" to cleanGreeting,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(
                Agent(
                    id = docRef.id,
                    name = cleanName,
                    roleCategory = roleCategory.name,
                    tagline = tagline.trim().take(120),
                    personaPrompt = cleanPrompt,
                    companyName = companyName.trim().take(80),
                    voiceStyle = voiceStyle.name,
                    colorToken = colorToken.name,
                    videoDefault = videoDefault,
                    greeting = cleanGreeting,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createAgentBatch(
        uid: String,
        blueprints: List<AgentBlueprint>,
        currentCount: Int,
    ): Result<Int> {
        val path = "users/$uid/agents"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            val remaining = (MAX_AGENTS_LIMIT - currentCount).coerceAtLeast(0)
            require(remaining > 0) { "You already have $MAX_AGENTS_LIMIT agents (max limit)." }
            val toAdd = blueprints.take(remaining)
            val batch = db.batch()
            toAdd.forEach { bp ->
                val docRef = agentsCol(uid).document()
                batch.set(
                    docRef,
                    mapOf(
                        "name" to bp.name.trim().take(40),
                        "roleCategory" to bp.roleCategory.name,
                        "tagline" to bp.tagline.trim().take(120),
                        "personaPrompt" to bp.personaPrompt.trim().take(2000),
                        "companyName" to bp.companyName.trim().take(80),
                        "voiceStyle" to bp.voiceStyle.name,
                        "colorToken" to bp.colorToken.name,
                        "videoDefault" to bp.videoDefault,
                        "greeting" to bp.greeting.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(toAdd.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAgent(
        uid: String,
        agentId: String,
        name: String,
        roleCategory: AgentRoleCategory,
        tagline: String,
        personaPrompt: String,
        companyName: String,
        voiceStyle: VoiceStyle,
        colorToken: ColorToken,
        videoDefault: Boolean,
        greeting: String,
    ): Result<Unit> {
        val path = "users/$uid/agents/$agentId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            require(agentId.isNotBlank()) { "Invalid agent ID." }
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Agent name is required." }
            agentsCol(uid).document(agentId).update(
                mapOf(
                    "name" to cleanName,
                    "roleCategory" to roleCategory.name,
                    "tagline" to tagline.trim().take(120),
                    "personaPrompt" to personaPrompt.trim().take(2000).ifEmpty { "Be helpful and engaging." },
                    "companyName" to companyName.trim().take(80),
                    "voiceStyle" to voiceStyle.name,
                    "colorToken" to colorToken.name,
                    "videoDefault" to videoDefault,
                    "greeting" to greeting.trim().take(300).ifEmpty { "Hey! Ready to chat?" },
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun deleteAgent(uid: String, agentId: String): Result<Unit> {
        val path = "users/$uid/agents/$agentId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            agentsCol(uid).document(agentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSchedule(
        uid: String,
        existingId: String?,
        agentId: String,
        agentName: String,
        title: String,
        topic: String,
        hour: Int,
        minute: Int,
        daysOfWeek: List<Int>,
        callMode: CallMode,
        enabled: Boolean,
    ): Result<CallSchedule> {
        val isCreate = existingId.isNullOrBlank()
        val docRef = if (isCreate) schedulesCol(uid).document() else schedulesCol(uid).document(existingId)
        val path = docRef.path
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            val cleanTitle = title.trim().take(80).ifEmpty { "$agentName Call" }
            val cleanTopic = topic.trim().take(400)
            val cleanDays = daysOfWeek.filter { it in 1..7 }.distinct().sorted().map { it.toLong() }
            val h = hour.coerceIn(0, 23).toLong()
            val m = minute.coerceIn(0, 59).toLong()
            if (isCreate) {
                docRef.set(
                    mapOf(
                        "agentId" to agentId,
                        "agentName" to agentName.trim().take(40),
                        "title" to cleanTitle,
                        "topic" to cleanTopic,
                        "hour" to h,
                        "minute" to m,
                        "daysOfWeek" to cleanDays,
                        "callMode" to callMode.name,
                        "enabled" to enabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "agentId" to agentId,
                        "agentName" to agentName.trim().take(40),
                        "title" to cleanTitle,
                        "topic" to cleanTopic,
                        "hour" to h,
                        "minute" to m,
                        "daysOfWeek" to cleanDays,
                        "callMode" to callMode.name,
                        "enabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(
                CallSchedule(
                    id = docRef.id,
                    agentId = agentId,
                    agentName = agentName.trim().take(40),
                    title = cleanTitle,
                    topic = cleanTopic,
                    hour = h,
                    minute = m,
                    daysOfWeek = cleanDays,
                    callMode = callMode.name,
                    enabled = enabled,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleScheduleEnabled(uid: String, scheduleId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$uid/schedules/$scheduleId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            schedulesCol(uid).document(scheduleId).update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun deleteSchedule(uid: String, scheduleId: String): Result<Unit> {
        val path = "users/$uid/schedules/$scheduleId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            schedulesCol(uid).document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createTask(
        uid: String,
        agent: Agent,
        title: String,
        prompt: String,
    ): Result<String> {
        val docRef = tasksCol(uid).document()
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            docRef.set(
                mapOf(
                    "agentId" to agent.id,
                    "agentName" to agent.name.trim().take(40),
                    "title" to title.trim().take(120).ifEmpty { "AI Task" },
                    "prompt" to prompt.trim().take(2000),
                    "status" to TaskStatus.RUNNING.name,
                    "summary" to "",
                    "deliverable" to "",
                    "steps" to emptyList<String>(),
                    "completedSteps" to emptyList<Long>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun completeTask(
        uid: String,
        taskId: String,
        title: String,
        summary: String,
        deliverable: String,
        steps: List<String>,
    ): Result<Unit> {
        val path = "users/$uid/tasks/$taskId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            tasksCol(uid).document(taskId).update(
                mapOf(
                    "title" to title.trim().take(120).ifEmpty { "Completed Task" },
                    "status" to TaskStatus.COMPLETED.name,
                    "summary" to summary.trim().take(600),
                    "deliverable" to deliverable.trim().take(12000),
                    "steps" to steps.take(20).map { it.take(200) },
                    "completedSteps" to emptyList<Long>(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun failTask(uid: String, taskId: String, errorSummary: String): Result<Unit> {
        val path = "users/$uid/tasks/$taskId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            tasksCol(uid).document(taskId).update(
                mapOf(
                    "status" to TaskStatus.FAILED.name,
                    "summary" to errorSummary.trim().take(600),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun updateTaskSteps(uid: String, taskId: String, completedSteps: List<Long>): Result<Unit> {
        val path = "users/$uid/tasks/$taskId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            tasksCol(uid).document(taskId).update(
                mapOf(
                    "completedSteps" to completedSteps.distinct().sorted().take(20),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun deleteTask(uid: String, taskId: String): Result<Unit> {
        val path = "users/$uid/tasks/$taskId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            tasksCol(uid).document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createThread(
        uid: String,
        agent: Agent,
        mode: ThreadMode,
        title: String,
        openingMessage: String,
    ): Result<String> {
        val docRef = threadsCol(uid).document()
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            docRef.set(
                mapOf(
                    "agentId" to agent.id,
                    "agentName" to agent.name.trim().take(40),
                    "roleCategory" to agent.roleCategory,
                    "mode" to mode.name,
                    "title" to title.trim().take(120).ifEmpty { "${agent.name} ${mode.label}" },
                    "lastMessage" to openingMessage.trim().take(500),
                    "durationSeconds" to 0L,
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        uid: String,
        threadId: String,
        sender: String,
        content: String,
        hasImage: Boolean,
        newMessageCount: Long,
        durationSeconds: Long,
        mode: ThreadMode,
    ): Result<Unit> {
        val msgRef = messagesCol(uid, threadId).document()
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            val cleanContent = content.trim().take(8000)
            if (cleanContent.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "sender" to if (sender == "USER") "USER" else "AGENT",
                    "content" to cleanContent,
                    "hasImage" to hasImage,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                threadsCol(uid).document(threadId),
                mapOf(
                    "lastMessage" to cleanContent.take(500),
                    "messageCount" to newMessageCount.coerceIn(0L, 5000L),
                    "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                    "mode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateThreadDuration(
        uid: String,
        threadId: String,
        durationSeconds: Long,
    ): Result<Unit> {
        val path = "users/$uid/threads/$threadId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            threadsCol(uid).document(threadId).update(
                mapOf(
                    "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun deleteThread(uid: String, threadId: String): Result<Unit> {
        val path = "users/$uid/threads/$threadId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Account changed." }
            val messages = messagesCol(uid, threadId).get().await()
            val batch = db.batch()
            messages.documents.forEach { batch.delete(it.reference) }
            batch.delete(threadsCol(uid).document(threadId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
