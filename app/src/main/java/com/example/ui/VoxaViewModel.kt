package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.GeminiEngine
import com.example.core.UiState
import com.example.data.Agent
import com.example.data.AgentBlueprint
import com.example.data.AgentPresets
import com.example.data.AgentRoleCategory
import com.example.data.AgentTask
import com.example.data.CallMode
import com.example.data.CallSchedule
import com.example.data.ChatMessage
import com.example.data.ColorToken
import com.example.data.ConversationThread
import com.example.data.MAX_AGENTS_LIMIT
import com.example.data.TaskStatus
import com.example.data.ThreadMode
import com.example.data.UserProfile
import com.example.data.VoiceStyle
import com.example.data.VoxaRepository
import com.example.scheduler.CallScheduler
import com.example.voice.LiveVoiceManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CallPhase {
    IDLE,
    RINGING,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
}

data class ActiveCallSession(
    val agent: Agent,
    val threadId: String = "",
    val scheduleId: String = "",
    val scheduleTitle: String = "",
    val topic: String = "",
    val videoOn: Boolean = true,
    val useFrontCamera: Boolean = true,
    val autoHandsFree: Boolean = true,
    val phase: CallPhase = CallPhase.IDLE,
    val durationSeconds: Long = 0L,
    val messages: List<ChatMessage> = emptyList(),
    val streamingReply: String = "",
    val errorText: String? = null,
)

class VoxaViewModel(
    private val app: Application,
    private val repository: VoxaRepository,
    private val geminiEngine: GeminiEngine,
    private val currentUserId: String,
    initialDisplayName: String,
) : ViewModel() {

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    val profileState: StateFlow<UserProfile?> = repository.observeProfile(currentUserId)
        .catch { error ->
            val fsErr = unwrapFirestoreError(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Profile observe failed", fsErr ?: error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val agentsState: StateFlow<UiState<List<Agent>>> =
        repository.observeAgents(currentUserId).toUiStateFlow("Failed to load agents")

    val schedulesState: StateFlow<UiState<List<CallSchedule>>> =
        repository.observeSchedules(currentUserId).toUiStateFlow("Failed to load schedules")

    val tasksState: StateFlow<UiState<List<AgentTask>>> =
        repository.observeTasks(currentUserId).toUiStateFlow("Failed to load tasks")

    val threadsState: StateFlow<UiState<List<ConversationThread>>> =
        repository.observeThreads(currentUserId).toUiStateFlow("Failed to load history")

    private val _activeCall = MutableStateFlow<ActiveCallSession?>(null)
    val activeCall: StateFlow<ActiveCallSession?> = _activeCall.asStateFlow()

    private val _selectedThreadMessages = MutableStateFlow<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
    val selectedThreadMessages: StateFlow<UiState<List<ChatMessage>>> = _selectedThreadMessages.asStateFlow()

    private val _threadStreamingReply = MutableStateFlow("")
    val threadStreamingReply: StateFlow<String> = _threadStreamingReply.asStateFlow()

    private val _threadSending = MutableStateFlow(false)
    val threadSending: StateFlow<Boolean> = _threadSending.asStateFlow()

    private val _threadAiError = MutableStateFlow<String?>(null)
    val threadAiError: StateFlow<String?> = _threadAiError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var messageObserveJob: Job? = null
    private var callTimerJob: Job? = null
    private var callAiJob: Job? = null
    private var callDurationTicker = 0L

    private val voiceManager = LiveVoiceManager(
        context = app,
        onFinalTranscript = { transcript ->
            if (_activeCall.value != null) {
                sendCallTurn(text = transcript, cameraFrame = null)
            }
        },
        onSpeechFinished = {
            val current = _activeCall.value
            if (current != null && current.phase == CallPhase.SPEAKING) {
                _activeCall.value = current.copy(phase = CallPhase.LISTENING)
                if (current.autoHandsFree) {
                    voiceManagerStartListeningSafe()
                }
            }
        },
        onVoiceError = { message ->
            _toastEvents.tryEmit(message)
            val current = _activeCall.value
            if (current != null && current.phase == CallPhase.LISTENING) {
                _activeCall.value = current.copy(errorText = message)
            }
        },
    )

    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val partialTranscript: StateFlow<String> = voiceManager.partialText
    val audioLevel: StateFlow<Float> = voiceManager.audioLevel

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName)
        }
        viewModelScope.launch {
            schedulesState.collect { state ->
                if (state is UiState.Success) {
                    state.data.forEach { schedule ->
                        if (schedule.enabled) {
                            CallScheduler.schedule(app, schedule)
                        } else {
                            CallScheduler.cancel(app, schedule.id)
                        }
                    }
                }
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, fallbackMessage, root)
                emit(UiState.Error(root.message ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun currentAgents(): List<Agent> =
        (agentsState.value as? UiState.Success)?.data.orEmpty()

    // --- Profile & Preferences ---

    fun updatePreferences(displayName: String, defaultVideoOn: Boolean, defaultSpeechRate: Double) {
        viewModelScope.launch {
            val res = repository.updateProfilePreferences(
                uid = currentUserId,
                displayName = displayName,
                defaultVideoOn = defaultVideoOn,
                defaultSpeechRate = defaultSpeechRate,
            )
            if (res.isSuccess) {
                _toastEvents.tryEmit("Preferences saved")
            } else {
                _toastEvents.tryEmit(res.exceptionOrNull()?.message ?: "Could not save preferences")
            }
        }
    }

    // --- Agent Studio (Max 20) ---

    fun createAgent(
        name: String,
        roleCategory: AgentRoleCategory,
        tagline: String,
        personaPrompt: String,
        companyName: String,
        voiceStyle: VoiceStyle,
        colorToken: ColorToken,
        videoDefault: Boolean,
        greeting: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        val count = currentAgents().size
        if (count >= MAX_AGENTS_LIMIT) {
            _toastEvents.tryEmit("Maximum limit reached ($MAX_AGENTS_LIMIT / $MAX_AGENTS_LIMIT agents).")
            onDone(false)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createAgent(
                uid = currentUserId,
                name = name,
                roleCategory = roleCategory,
                tagline = tagline,
                personaPrompt = personaPrompt,
                companyName = companyName,
                voiceStyle = voiceStyle,
                colorToken = colorToken,
                videoDefault = videoDefault,
                greeting = greeting,
                currentCount = count,
            )
            _isBusy.value = false
            res.onSuccess {
                _toastEvents.tryEmit("${it.name} added to your crew")
                onDone(true)
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to add agent")
                onDone(false)
            }
        }
    }

    fun addAgentPack(count: Int) {
        val existing = currentAgents()
        val remaining = MAX_AGENTS_LIMIT - existing.size
        if (remaining <= 0) {
            _toastEvents.tryEmit("You already reached the $MAX_AGENTS_LIMIT agent limit.")
            return
        }
        val toCreate = minOf(count, remaining)
        val blueprints: List<AgentBlueprint> = AgentPresets.nextAvailableBlueprints(
            existingNames = existing.map { it.name }.toSet(),
            count = toCreate,
        )
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createAgentBatch(currentUserId, blueprints, existing.size)
            _isBusy.value = false
            res.onSuccess { added ->
                _toastEvents.tryEmit("Added $added AI ${if (added == 1) "agent" else "agents"}")
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to add agents")
            }
        }
    }

    fun updateAgent(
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
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateAgent(
                uid = currentUserId,
                agentId = agentId,
                name = name,
                roleCategory = roleCategory,
                tagline = tagline,
                personaPrompt = personaPrompt,
                companyName = companyName,
                voiceStyle = voiceStyle,
                colorToken = colorToken,
                videoDefault = videoDefault,
                greeting = greeting,
            )
            _isBusy.value = false
            res.onSuccess {
                _toastEvents.tryEmit("$name updated")
                onDone(true)
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to update agent")
                onDone(false)
            }
        }
    }

    fun deleteAgent(agent: Agent) {
        viewModelScope.launch {
            val res = repository.deleteAgent(currentUserId, agent.id)
            res.onSuccess {
                _toastEvents.tryEmit("${agent.name} removed")
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to remove agent")
            }
        }
    }

    fun previewVoice(voiceStyle: VoiceStyle, sampleText: String) {
        val rate = profileState.value?.defaultSpeechRate ?: 1.0
        voiceManager.speak(sampleText, voiceStyle, rate)
    }

    // --- Scheduled Calls ---

    fun saveSchedule(
        existingId: String?,
        agent: Agent,
        title: String,
        topic: String,
        hour: Int,
        minute: Int,
        daysOfWeek: List<Int>,
        callMode: CallMode,
        enabled: Boolean,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveSchedule(
                uid = currentUserId,
                existingId = existingId,
                agentId = agent.id,
                agentName = agent.name,
                title = title,
                topic = topic,
                hour = hour,
                minute = minute,
                daysOfWeek = daysOfWeek,
                callMode = callMode,
                enabled = enabled,
            )
            _isBusy.value = false
            res.onSuccess { saved ->
                if (saved.enabled) CallScheduler.schedule(app, saved)
                else CallScheduler.cancel(app, saved.id)
                _toastEvents.tryEmit("Call scheduled for ${saved.formattedTime()}")
                onDone(true)
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to save schedule")
                onDone(false)
            }
        }
    }

    fun toggleSchedule(schedule: CallSchedule, enabled: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleScheduleEnabled(currentUserId, schedule.id, enabled)
            res.onSuccess {
                if (enabled) CallScheduler.schedule(app, schedule.copy(enabled = true))
                else CallScheduler.cancel(app, schedule.id)
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to update schedule")
            }
        }
    }

    fun deleteSchedule(schedule: CallSchedule) {
        viewModelScope.launch {
            CallScheduler.cancel(app, schedule.id)
            val res = repository.deleteSchedule(currentUserId, schedule.id)
            res.onSuccess {
                _toastEvents.tryEmit("Schedule deleted")
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to delete schedule")
            }
        }
    }

    // --- Incoming / Active Live Voice & Video Calls ---

    fun triggerIncomingCall(
        agentId: String,
        agentName: String,
        scheduleId: String,
        title: String,
        topic: String,
        callMode: String,
        autoAnswerMode: String? = null,
    ) {
        val agent = currentAgents().firstOrNull { it.id == agentId }
            ?: Agent(
                id = agentId.ifBlank { "default_agent" },
                name = agentName.ifBlank { "Nova" },
                roleCategory = AgentRoleCategory.FRIEND.name,
                tagline = "Voxa Live AI Companion",
                personaPrompt = "You are a warm, smart, natural Gemini-powered AI companion calling the user on schedule.",
                voiceStyle = VoiceStyle.NOVA.name,
                colorToken = ColorToken.CYAN.name,
                videoDefault = callMode == CallMode.VIDEO.name,
                greeting = if (topic.isNotBlank()) "Hey! Calling you about $topic." else "Hey! Calling you as scheduled. Ready to talk?",
            )

        if (!autoAnswerMode.isNullOrBlank()) {
            startCall(
                agent = agent,
                videoOn = autoAnswerMode == CallMode.VIDEO.name,
                scheduleId = scheduleId,
                scheduleTitle = title,
                topic = topic,
            )
            return
        }

        _activeCall.value = ActiveCallSession(
            agent = agent,
            scheduleId = scheduleId,
            scheduleTitle = title,
            topic = topic,
            videoOn = callMode == CallMode.VIDEO.name,
            phase = CallPhase.RINGING,
        )
    }

    fun answerIncomingCall(videoOn: Boolean) {
        val ringing = _activeCall.value ?: return
        startCall(
            agent = ringing.agent,
            videoOn = videoOn,
            scheduleId = ringing.scheduleId,
            scheduleTitle = ringing.scheduleTitle,
            topic = ringing.topic,
        )
    }

    fun snoozeIncomingCall() {
        val ringing = _activeCall.value ?: return
        CallScheduler.scheduleSnooze(
            context = app,
            scheduleId = ringing.scheduleId,
            agentId = ringing.agent.id,
            agentName = ringing.agent.name,
            title = ringing.scheduleTitle.ifBlank { "${ringing.agent.name} Call" },
            topic = ringing.topic,
            callMode = if (ringing.videoOn) CallMode.VIDEO.name else CallMode.VOICE.name,
            delayMinutes = 5,
        )
        _activeCall.value = null
        _toastEvents.tryEmit("Call snoozed for 5 minutes")
    }

    fun declineIncomingCall() {
        voiceManager.interruptSpeaking()
        voiceManager.stopListening()
        _activeCall.value = null
    }

    fun startCall(
        agent: Agent,
        videoOn: Boolean,
        scheduleId: String = "",
        scheduleTitle: String = "",
        topic: String = "",
    ) {
        callTimerJob?.cancel()
        callAiJob?.cancel()
        voiceManager.interruptSpeaking()
        voiceManager.stopListening()
        callDurationTicker = 0L

        val greetingText = if (topic.isNotBlank()) {
            "Hey! I'm calling about $topic. How would you like to jump in?"
        } else {
            agent.greeting.ifBlank { "Hey! I'm here and listening." }
        }
        val initialMessage = ChatMessage(sender = "AGENT", content = greetingText, hasImage = false)
        val threadTitle = scheduleTitle.ifBlank {
            if (videoOn) "${agent.name} Video Call" else "${agent.name} Voice Call"
        }

        _activeCall.value = ActiveCallSession(
            agent = agent,
            scheduleId = scheduleId,
            scheduleTitle = scheduleTitle,
            topic = topic,
            videoOn = videoOn,
            phase = CallPhase.SPEAKING,
            messages = listOf(initialMessage),
        )

        callTimerJob = viewModelScope.launch {
            while (_activeCall.value != null) {
                delay(1000L)
                callDurationTicker += 1L
                _activeCall.value = _activeCall.value?.copy(durationSeconds = callDurationTicker)
            }
        }

        viewModelScope.launch {
            val mode = if (videoOn) ThreadMode.VIDEO else ThreadMode.VOICE
            val created = repository.createThread(
                uid = currentUserId,
                agent = agent,
                mode = mode,
                title = threadTitle,
                openingMessage = greetingText,
            )
            val threadId = created.getOrNull().orEmpty()
            if (threadId.isNotEmpty()) {
                _activeCall.value = _activeCall.value?.copy(threadId = threadId)
                repository.appendMessage(
                    uid = currentUserId,
                    threadId = threadId,
                    sender = "AGENT",
                    content = greetingText,
                    hasImage = false,
                    newMessageCount = 1L,
                    durationSeconds = 0L,
                    mode = mode,
                )
            }
        }

        val voiceStyle = VoiceStyle.fromRaw(agent.voiceStyle)
        val baseRate = profileState.value?.defaultSpeechRate ?: 1.0
        voiceManager.speak(greetingText, voiceStyle, baseRate)
    }

    fun toggleCallVideo() {
        val current = _activeCall.value ?: return
        _activeCall.value = current.copy(videoOn = !current.videoOn)
    }

    fun flipCallCamera() {
        val current = _activeCall.value ?: return
        _activeCall.value = current.copy(useFrontCamera = !current.useFrontCamera)
    }

    fun toggleHandsFree() {
        val current = _activeCall.value ?: return
        val next = !current.autoHandsFree
        _activeCall.value = current.copy(autoHandsFree = next)
        if (!next) voiceManager.stopListening()
    }

    fun toggleMicListening() {
        if (isListening.value) {
            voiceManager.stopListening()
        } else {
            voiceManager.interruptSpeaking()
            _activeCall.value = _activeCall.value?.copy(phase = CallPhase.LISTENING, errorText = null)
            voiceManagerStartListeningSafe()
        }
    }

    fun interruptCallSpeaking() {
        callAiJob?.cancel()
        voiceManager.interruptSpeaking()
        _activeCall.value = _activeCall.value?.copy(
            phase = CallPhase.LISTENING,
            streamingReply = "",
        )
    }

    fun sendCallTurn(text: String, cameraFrame: Bitmap?) {
        val session = _activeCall.value ?: return
        val prompt = text.trim().ifEmpty {
            if (cameraFrame != null) "What do you see right now?" else return
        }
        voiceManager.stopListening()
        voiceManager.interruptSpeaking()

        val userMsg = ChatMessage(sender = "USER", content = prompt, hasImage = cameraFrame != null)
        val updatedMessages = session.messages + userMsg
        _activeCall.value = session.copy(
            messages = updatedMessages,
            phase = CallPhase.THINKING,
            streamingReply = "",
            errorText = null,
        )

        val mode = if (session.videoOn) ThreadMode.VIDEO else ThreadMode.VOICE
        if (session.threadId.isNotBlank()) {
            viewModelScope.launch {
                repository.appendMessage(
                    uid = currentUserId,
                    threadId = session.threadId,
                    sender = "USER",
                    content = prompt,
                    hasImage = cameraFrame != null,
                    newMessageCount = updatedMessages.size.toLong(),
                    durationSeconds = session.durationSeconds,
                    mode = mode,
                )
            }
        }

        callAiJob?.cancel()
        callAiJob = viewModelScope.launch {
            try {
                val reply = geminiEngine.streamReply(
                    agent = session.agent,
                    history = session.messages,
                    userPrompt = prompt,
                    voiceMode = true,
                    cameraFrame = cameraFrame,
                    onPartial = { partial ->
                        _activeCall.value = _activeCall.value?.copy(
                            streamingReply = partial,
                            phase = CallPhase.THINKING,
                        )
                    },
                )
                val agentMsg = ChatMessage(sender = "AGENT", content = reply, hasImage = false)
                val latest = _activeCall.value ?: return@launch
                val allMsgs = latest.messages + agentMsg
                _activeCall.value = latest.copy(
                    messages = allMsgs,
                    streamingReply = "",
                    phase = CallPhase.SPEAKING,
                )
                if (latest.threadId.isNotBlank()) {
                    repository.appendMessage(
                        uid = currentUserId,
                        threadId = latest.threadId,
                        sender = "AGENT",
                        content = reply,
                        hasImage = false,
                        newMessageCount = allMsgs.size.toLong(),
                        durationSeconds = latest.durationSeconds,
                        mode = if (latest.videoOn) ThreadMode.VIDEO else ThreadMode.VOICE,
                    )
                }
                val style = VoiceStyle.fromRaw(latest.agent.voiceStyle)
                val baseRate = profileState.value?.defaultSpeechRate ?: 1.0
                voiceManager.speak(reply, style, baseRate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live call AI turn failed", e)
                val msg = e.localizedMessage ?: "Couldn't reach Gemini right now."
                _activeCall.value = _activeCall.value?.copy(
                    phase = CallPhase.LISTENING,
                    streamingReply = "",
                    errorText = msg,
                )
                _toastEvents.tryEmit(msg)
            }
        }
    }

    fun endCall() {
        val session = _activeCall.value
        callTimerJob?.cancel()
        callAiJob?.cancel()
        voiceManager.interruptSpeaking()
        voiceManager.stopListening()
        if (session != null && session.threadId.isNotBlank()) {
            viewModelScope.launch {
                repository.updateThreadDuration(currentUserId, session.threadId, session.durationSeconds)
            }
        }
        _activeCall.value = null
    }

    private fun voiceManagerStartListeningSafe() {
        voiceManager.startListening()
    }

    // --- AI Tasks ---

    fun delegateTask(
        agent: Agent,
        title: String,
        prompt: String,
        onCreated: () -> Unit = {},
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            _toastEvents.tryEmit("Describe the task first")
            return
        }
        val cleanTitle = title.trim().ifEmpty {
            cleanPrompt.take(48).trimEnd()
        }
        viewModelScope.launch {
            _isBusy.value = true
            val created = repository.createTask(currentUserId, agent, cleanTitle, cleanPrompt)
            _isBusy.value = false
            val taskId = created.getOrElse {
                _toastEvents.tryEmit(it.message ?: "Could not create task")
                return@launch
            }
            onCreated()
            _toastEvents.tryEmit("${agent.name} started working on your task")

            try {
                val result = geminiEngine.executeTask(agent, cleanTitle, cleanPrompt)
                repository.completeTask(
                    uid = currentUserId,
                    taskId = taskId,
                    title = result.title,
                    summary = result.summary,
                    deliverable = result.deliverable,
                    steps = result.steps,
                )
                _toastEvents.tryEmit("Task ready from ${agent.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Task execution failed", e)
                repository.failTask(currentUserId, taskId, e.localizedMessage ?: "Gemini execution failed.")
                _toastEvents.tryEmit(e.localizedMessage ?: "Task failed")
            }
        }
    }

    fun toggleTaskStep(task: AgentTask, stepIndex: Int) {
        val next = task.completedSteps.toMutableList()
        val target = stepIndex.toLong()
        if (target in next) next.remove(target) else next.add(target)
        viewModelScope.launch {
            repository.updateTaskSteps(currentUserId, task.id, next)
        }
    }

    fun deleteTask(task: AgentTask) {
        viewModelScope.launch {
            val res = repository.deleteTask(currentUserId, task.id)
            res.onFailure { _toastEvents.tryEmit(it.message ?: "Failed to delete task") }
        }
    }

    // --- Chat History & Thread Continuation ---

    fun startChatThread(agent: Agent, onThreadReady: (ConversationThread) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createThread(
                uid = currentUserId,
                agent = agent,
                mode = ThreadMode.CHAT,
                title = "Chat with ${agent.name}",
                openingMessage = agent.greeting,
            )
            _isBusy.value = false
            val threadId = res.getOrElse {
                _toastEvents.tryEmit(it.message ?: "Could not start chat")
                return@launch
            }
            repository.appendMessage(
                uid = currentUserId,
                threadId = threadId,
                sender = "AGENT",
                content = agent.greeting,
                hasImage = false,
                newMessageCount = 1L,
                durationSeconds = 0L,
                mode = ThreadMode.CHAT,
            )
            onThreadReady(
                ConversationThread(
                    id = threadId,
                    agentId = agent.id,
                    agentName = agent.name,
                    roleCategory = agent.roleCategory,
                    mode = ThreadMode.CHAT.name,
                    title = "Chat with ${agent.name}",
                    lastMessage = agent.greeting,
                    messageCount = 1L,
                )
            )
        }
    }

    fun observeThreadMessages(threadId: String) {
        messageObserveJob?.cancel()
        _selectedThreadMessages.value = UiState.Loading
        _threadAiError.value = null
        _threadStreamingReply.value = ""
        messageObserveJob = viewModelScope.launch {
            repository.observeMessages(currentUserId, threadId)
                .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    emit(UiState.Error((fsErr ?: error).message ?: "Failed to load messages"))
                }
                .collect { state ->
                    _selectedThreadMessages.value = state
                }
        }
    }

    fun sendThreadMessage(thread: ConversationThread, text: String) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() || _threadSending.value) return
        val agent = currentAgents().firstOrNull { it.id == thread.agentId }
            ?: Agent(
                id = thread.agentId,
                name = thread.agentName,
                roleCategory = thread.roleCategory,
                tagline = "Voxa AI Companion",
                personaPrompt = "You are ${thread.agentName}, helpful and conversational.",
            )
        val existingHistory = (_selectedThreadMessages.value as? UiState.Success)?.data.orEmpty()
        val mode = ThreadMode.fromRaw(thread.mode)

        viewModelScope.launch {
            _threadSending.value = true
            _threadAiError.value = null
            _threadStreamingReply.value = ""

            repository.appendMessage(
                uid = currentUserId,
                threadId = thread.id,
                sender = "USER",
                content = cleanText,
                hasImage = false,
                newMessageCount = (existingHistory.size + 1).toLong(),
                durationSeconds = thread.durationSeconds,
                mode = mode,
            )

            try {
                val reply = geminiEngine.streamReply(
                    agent = agent,
                    history = existingHistory,
                    userPrompt = cleanText,
                    voiceMode = false,
                    onPartial = { partial -> _threadStreamingReply.value = partial },
                )
                repository.appendMessage(
                    uid = currentUserId,
                    threadId = thread.id,
                    sender = "AGENT",
                    content = reply,
                    hasImage = false,
                    newMessageCount = (existingHistory.size + 2).toLong(),
                    durationSeconds = thread.durationSeconds,
                    mode = mode,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thread chat failed", e)
                _threadAiError.value = e.localizedMessage ?: "Failed to generate reply."
            } finally {
                _threadStreamingReply.value = ""
                _threadSending.value = false
            }
        }
    }

    fun deleteThread(thread: ConversationThread) {
        viewModelScope.launch {
            val res = repository.deleteThread(currentUserId, thread.id)
            res.onSuccess { _toastEvents.tryEmit("Conversation deleted") }
                .onFailure { _toastEvents.tryEmit(it.message ?: "Failed to delete conversation") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        callTimerJob?.cancel()
        callAiJob?.cancel()
        messageObserveJob?.cancel()
        voiceManager.release()
    }

    companion object {
        private const val TAG = "VoxaViewModel"
    }
}
