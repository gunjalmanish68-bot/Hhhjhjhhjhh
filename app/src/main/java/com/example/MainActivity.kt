package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.VoxaAuth
import com.example.core.GeminiEngine
import com.example.core.UiState
import com.example.core.configureAppCheck
import com.example.data.Agent
import com.example.data.ConversationThread
import com.example.data.TaskStatus
import com.example.data.VoxaRepository
import com.example.scheduler.CallScheduler
import com.example.ui.CallPhase
import com.example.ui.VoxaViewModel
import com.example.ui.screens.AgentEditorSheet
import com.example.ui.screens.AgentsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.IncomingCallScreen
import com.example.ui.screens.LiveHubScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.VoxaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow

data class PendingIncomingCall(
    val scheduleId: String,
    val agentId: String,
    val agentName: String,
    val title: String,
    val topic: String,
    val callMode: String,
    val autoAnswerMode: String?,
)

enum class VoxaTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    LIVE("Live", Icons.Rounded.Mic, Icons.Outlined.Mic),
    AGENTS("Agents", Icons.Rounded.Groups, Icons.Outlined.Groups),
    SCHEDULE("Schedule", Icons.Rounded.Alarm, Icons.Outlined.Alarm),
    TASKS("Tasks", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    HISTORY("History", Icons.Rounded.History, Icons.Outlined.History),
}

class MainActivity : ComponentActivity() {
    private val pendingCallFlow = MutableStateFlow<PendingIncomingCall?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        captureIncomingCallIntent(intent)

        setContent {
            VoxaTheme {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    VoxaRootApp(
                        pendingCallFlow = pendingCallFlow,
                        onConsumePendingCall = { pendingCallFlow.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingCallIntent(intent)
    }

    private fun captureIncomingCallIntent(intent: Intent?) {
        if (intent == null) return
        val agentId = intent.getStringExtra(CallScheduler.EXTRA_AGENT_ID)
        val agentName = intent.getStringExtra(CallScheduler.EXTRA_AGENT_NAME)
        val scheduleId = intent.getStringExtra(CallScheduler.EXTRA_SCHEDULE_ID)
        if (agentId.isNullOrBlank() && agentName.isNullOrBlank() && scheduleId.isNullOrBlank()) return
        pendingCallFlow.value = PendingIncomingCall(
            scheduleId = scheduleId.orEmpty(),
            agentId = agentId.orEmpty(),
            agentName = agentName.orEmpty().ifBlank { "Nova" },
            title = intent.getStringExtra(CallScheduler.EXTRA_TITLE).orEmpty().ifBlank { "Scheduled Call" },
            topic = intent.getStringExtra(CallScheduler.EXTRA_TOPIC).orEmpty(),
            callMode = intent.getStringExtra(CallScheduler.EXTRA_CALL_MODE).orEmpty().ifBlank { "VOICE" },
            autoAnswerMode = intent.getStringExtra(CallScheduler.EXTRA_AUTO_ANSWER_MODE),
        )
    }
}

@Composable
private fun VoxaRootApp(
    pendingCallFlow: MutableStateFlow<PendingIncomingCall?>,
    onConsumePendingCall: () -> Unit,
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onSignedIn = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            val viewModel: VoxaViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) as Application
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        VoxaViewModel(
                            app = app,
                            repository = VoxaRepository(db),
                            geminiEngine = GeminiEngine(),
                            currentUserId = user.uid,
                            initialDisplayName = user.displayName.orEmpty(),
                        )
                    }
                }
            )
            VoxaMainShell(
                viewModel = viewModel,
                userEmail = user.email.orEmpty(),
                pendingCallFlow = pendingCallFlow,
                onConsumePendingCall = onConsumePendingCall,
            )
        }
    }
}

@Composable
private fun VoxaMainShell(
    viewModel: VoxaViewModel,
    userEmail: String,
    pendingCallFlow: MutableStateFlow<PendingIncomingCall?>,
    onConsumePendingCall: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val agentsState by viewModel.agentsState.collectAsStateWithLifecycle()
    val schedulesState by viewModel.schedulesState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val threadsState by viewModel.threadsState.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val selectedThreadMsgs by viewModel.selectedThreadMessages.collectAsStateWithLifecycle()
    val threadStreamingReply by viewModel.threadStreamingReply.collectAsStateWithLifecycle()
    val threadSending by viewModel.threadSending.collectAsStateWithLifecycle()
    val threadAiError by viewModel.threadAiError.collectAsStateWithLifecycle()
    val pendingCall by pendingCallFlow.collectAsStateWithLifecycle()

    val agents = (agentsState as? UiState.Success)?.data.orEmpty()
    val schedules = (schedulesState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val threads = (threadsState as? UiState.Success)?.data.orEmpty()

    var currentTab by remember { mutableStateOf(VoxaTab.LIVE) }
    var selectedThread by remember { mutableStateOf<ConversationThread?>(null) }
    var showAgentEditor by remember { mutableStateOf(false) }
    var editingAgent by remember { mutableStateOf<Agent?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(pendingCall, agentsState) {
        val incoming = pendingCall ?: return@LaunchedEffect
        if (agentsState !is UiState.Loading) {
            viewModel.triggerIncomingCall(
                agentId = incoming.agentId,
                agentName = incoming.agentName,
                scheduleId = incoming.scheduleId,
                title = incoming.title,
                topic = incoming.topic,
                callMode = incoming.callMode,
                autoAnswerMode = incoming.autoAnswerMode,
            )
            onConsumePendingCall()
        }
    }

    val liveCall = activeCall
    if (liveCall != null) {
        if (liveCall.phase == CallPhase.RINGING) {
            IncomingCallScreen(
                session = liveCall,
                onAnswerVoice = { viewModel.answerIncomingCall(videoOn = false) },
                onAnswerVideo = { viewModel.answerIncomingCall(videoOn = true) },
                onSnooze = { viewModel.snoozeIncomingCall() },
                onDecline = { viewModel.declineIncomingCall() },
            )
        } else {
            CallScreen(
                session = liveCall,
                isListening = isListening,
                isSpeaking = isSpeaking,
                partialTranscript = partialTranscript,
                audioLevel = audioLevel,
                onToggleMic = { viewModel.toggleMicListening() },
                onToggleVideo = { viewModel.toggleCallVideo() },
                onFlipCamera = { viewModel.flipCallCamera() },
                onToggleHandsFree = { viewModel.toggleHandsFree() },
                onInterruptSpeaking = { viewModel.interruptCallSpeaking() },
                onSendTurn = { text, frame -> viewModel.sendCallTurn(text, frame) },
                onSaveLastAsTask = { prompt ->
                    viewModel.delegateTask(
                        agent = liveCall.agent,
                        title = prompt.take(48),
                        prompt = prompt,
                    )
                },
                onHangUp = { viewModel.endCall() },
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && selectedThread == null) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        VoxaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    selectedThread = null
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        VoxaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    selectedThread = null
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    AnimatedContent(targetState = currentTab, label = "tab_content") { tab ->
                        when (tab) {
                            VoxaTab.LIVE -> LiveHubScreen(
                                displayName = profile?.displayName.orEmpty(),
                                agents = agents,
                                schedules = schedules,
                                completedTasksCount = tasks.count { TaskStatus.fromRaw(it.status) == TaskStatus.COMPLETED },
                                onStartVoiceCall = { agent ->
                                    viewModel.startCall(agent, videoOn = false)
                                },
                                onStartVideoCall = { agent ->
                                    viewModel.startCall(agent, videoOn = true)
                                },
                                onStartChat = { agent ->
                                    viewModel.startChatThread(agent) { thread ->
                                        selectedThread = thread
                                        viewModel.observeThreadMessages(thread.id)
                                        currentTab = VoxaTab.HISTORY
                                    }
                                },
                                onRingTestCall = { sched ->
                                    viewModel.triggerIncomingCall(
                                        agentId = sched.agentId,
                                        agentName = sched.agentName,
                                        scheduleId = sched.id,
                                        title = sched.title,
                                        topic = sched.topic,
                                        callMode = sched.callMode,
                                    )
                                },
                                onQuickAddStarterPack = { viewModel.addAgentPack(4) },
                                onOpenAgentsTab = { currentTab = VoxaTab.AGENTS },
                                onOpenScheduleTab = { currentTab = VoxaTab.SCHEDULE },
                                onOpenTasksTab = { currentTab = VoxaTab.TASKS },
                                onOpenSettings = { showSettings = true },
                                onDelegateQuickPrompt = { agent, prompt ->
                                    viewModel.delegateTask(agent, prompt, prompt) {
                                        currentTab = VoxaTab.TASKS
                                    }
                                },
                            )

                            VoxaTab.AGENTS -> AgentsScreen(
                                agents = agents,
                                isBusy = isBusy,
                                onCreateAgent = {
                                    editingAgent = null
                                    showAgentEditor = true
                                },
                                onAddPack = { count -> viewModel.addAgentPack(count) },
                                onEditAgent = { agent ->
                                    editingAgent = agent
                                    showAgentEditor = true
                                },
                                onDeleteAgent = { viewModel.deleteAgent(it) },
                                onVoiceCall = { viewModel.startCall(it, videoOn = false) },
                                onVideoCall = { viewModel.startCall(it, videoOn = true) },
                                onChat = { agent ->
                                    viewModel.startChatThread(agent) { thread ->
                                        selectedThread = thread
                                        viewModel.observeThreadMessages(thread.id)
                                        currentTab = VoxaTab.HISTORY
                                    }
                                },
                            )

                            VoxaTab.SCHEDULE -> ScheduleScreen(
                                agents = agents,
                                schedules = schedules,
                                onSaveSchedule = { id, agent, title, topic, hour, minute, days, mode, enabled ->
                                    viewModel.saveSchedule(id, agent, title, topic, hour, minute, days, mode, enabled)
                                },
                                onToggleSchedule = { s, en -> viewModel.toggleSchedule(s, en) },
                                onDeleteSchedule = { viewModel.deleteSchedule(it) },
                                onRingNow = { sched ->
                                    viewModel.triggerIncomingCall(
                                        agentId = sched.agentId,
                                        agentName = sched.agentName,
                                        scheduleId = sched.id,
                                        title = sched.title,
                                        topic = sched.topic,
                                        callMode = sched.callMode,
                                    )
                                },
                                onNeedAgents = { currentTab = VoxaTab.AGENTS },
                            )

                            VoxaTab.TASKS -> TasksScreen(
                                agents = agents,
                                tasks = tasks,
                                onDelegateTask = { agent, title, prompt ->
                                    viewModel.delegateTask(agent, title, prompt)
                                },
                                onToggleStep = { task, idx -> viewModel.toggleTaskStep(task, idx) },
                                onDeleteTask = { viewModel.deleteTask(it) },
                                onNeedAgents = { currentTab = VoxaTab.AGENTS },
                            )

                            VoxaTab.HISTORY -> HistoryScreen(
                                threads = threads,
                                agents = agents,
                                selectedThread = selectedThread,
                                messagesState = selectedThreadMsgs,
                                streamingReply = threadStreamingReply,
                                isSending = threadSending,
                                aiError = threadAiError,
                                onSelectThread = { thread ->
                                    selectedThread = thread
                                    viewModel.observeThreadMessages(thread.id)
                                },
                                onCloseThread = { selectedThread = null },
                                onSendMessage = { thread, text -> viewModel.sendThreadMessage(thread, text) },
                                onStartVoiceCall = { viewModel.startCall(it, videoOn = false) },
                                onStartVideoCall = { viewModel.startCall(it, videoOn = true) },
                                onDeleteThread = { viewModel.deleteThread(it) },
                                onStartNewChat = { agent ->
                                    viewModel.startChatThread(agent) { thread ->
                                        selectedThread = thread
                                        viewModel.observeThreadMessages(thread.id)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAgentEditor) {
        AgentEditorSheet(
            editing = editingAgent,
            onDismiss = { showAgentEditor = false },
            onPreviewVoice = { style, sample -> viewModel.previewVoice(style, sample) },
            onSave = { name, category, tagline, prompt, company, voice, color, videoDef, greeting ->
                val target = editingAgent
                if (target == null) {
                    viewModel.createAgent(
                        name, category, tagline, prompt, company, voice, color, videoDef, greeting
                    ) { ok -> if (ok) showAgentEditor = false }
                } else {
                    viewModel.updateAgent(
                        target.id, name, category, tagline, prompt, company, voice, color, videoDef, greeting
                    ) { ok -> if (ok) showAgentEditor = false }
                }
            },
        )
    }

    if (showSettings) {
        SettingsSheet(
            userEmail = userEmail,
            profile = profile,
            agentCount = agents.size,
            onDismiss = { showSettings = false },
            onSavePreferences = { name, videoOn, rate ->
                viewModel.updatePreferences(name, videoOn, rate)
            },
            onSignOut = {
                showSettings = false
                VoxaAuth.performSignOut(context, scope, onDone = {})
            },
        )
    }
}
