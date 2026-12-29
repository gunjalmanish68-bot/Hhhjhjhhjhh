package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.data.Agent
import com.example.data.ChatMessage
import com.example.data.ConversationThread
import com.example.data.ThreadMode
import com.example.ui.components.AgentOrbAvatar
import com.example.ui.components.RoleBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.VoxaEmptyState
import com.example.ui.components.formatDuration
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HistoryScreen(
    threads: List<ConversationThread>,
    agents: List<Agent>,
    selectedThread: ConversationThread?,
    messagesState: UiState<List<ChatMessage>>,
    streamingReply: String,
    isSending: Boolean,
    aiError: String?,
    onSelectThread: (ConversationThread) -> Unit,
    onCloseThread: () -> Unit,
    onSendMessage: (ConversationThread, String) -> Unit,
    onStartVoiceCall: (Agent) -> Unit,
    onStartVideoCall: (Agent) -> Unit,
    onDeleteThread: (ConversationThread) -> Unit,
    onStartNewChat: (Agent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selectedThread != null) {
        BackHandler { onCloseThread() }
        val linkedAgent = agents.firstOrNull { it.id == selectedThread.agentId }
            ?: Agent(
                id = selectedThread.agentId,
                name = selectedThread.agentName,
                roleCategory = selectedThread.roleCategory,
            )
        ThreadDetailScreen(
            thread = selectedThread,
            agent = linkedAgent,
            messagesState = messagesState,
            streamingReply = streamingReply,
            isSending = isSending,
            aiError = aiError,
            onBack = onCloseThread,
            onSend = { onSendMessage(selectedThread, it) },
            onVoiceCall = { onStartVoiceCall(linkedAgent) },
            onVideoCall = { onStartVideoCall(linkedAgent) },
            modifier = modifier,
        )
        return
    }

    var query by remember { mutableStateOf("") }
    var modeFilter by remember { mutableStateOf<ThreadMode?>(null) }

    val filtered = remember(threads, query, modeFilter) {
        threads.filter { thread ->
            val modeMatch = modeFilter == null || ThreadMode.fromRaw(thread.mode) == modeFilter
            val q = query.trim().lowercase()
            val queryMatch = q.isEmpty() ||
                thread.agentName.lowercase().contains(q) ||
                thread.title.lowercase().contains(q) ||
                thread.lastMessage.lowercase().contains(q)
            modeMatch && queryMatch
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = "History",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "All voice calls, video sessions & text chats",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Search agents or transcripts...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModeFilterPill("All (${threads.size})", modeFilter == null) { modeFilter = null }
                ThreadMode.entries.forEach { mode ->
                    ModeFilterPill(mode.label, modeFilter == mode) {
                        modeFilter = if (modeFilter == mode) null else mode
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                VoxaEmptyState(
                    icon = Icons.Rounded.History,
                    title = if (threads.isEmpty()) "No history yet" else "No matching chats",
                    description = "Start a Gemini Live voice call, video session, or text chat to save full transcripts here.",
                    actionLabel = if (agents.isNotEmpty() && threads.isEmpty()) "Chat with ${agents.first().name}" else null,
                    onAction = if (agents.isNotEmpty() && threads.isEmpty()) { { onStartNewChat(agents.first()) } } else null,
                )
            }
        } else {
            items(filtered, key = { it.id }) { thread ->
                val mode = ThreadMode.fromRaw(thread.mode)
                val accent = when (mode) {
                    ThreadMode.VOICE -> MaterialTheme.colorScheme.primary
                    ThreadMode.VIDEO -> MaterialTheme.colorScheme.secondary
                    ThreadMode.CHAT -> MaterialTheme.colorScheme.tertiary
                }
                val dateLabel = remember(thread.updatedAt, thread.createdAt) {
                    val ts = thread.updatedAt ?: thread.createdAt
                    if (ts != null) SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(ts.toDate()) else "Now"
                }

                StudioCard(onClick = { onSelectThread(thread) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AgentOrbAvatar(
                            name = thread.agentName,
                            roleCategory = thread.roleCategory,
                            colorToken = when (mode) {
                                ThreadMode.VOICE -> "CYAN"
                                ThreadMode.VIDEO -> "INDIGO"
                                ThreadMode.CHAT -> "EMERALD"
                            },
                            size = 46.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = thread.title.ifBlank { thread.agentName },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                RoleBadge(label = mode.label, accent = accent)
                            }
                            Text(
                                text = thread.lastMessage.ifBlank { "Tap to view conversation" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$dateLabel · ${thread.messageCount} msgs" +
                                    if (thread.durationSeconds > 0) " · ${formatDuration(thread.durationSeconds)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteThread(thread) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete chat", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ModeFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        modifier = Modifier.height(48.dp),
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ThreadDetailScreen(
    thread: ConversationThread,
    agent: Agent,
    messagesState: UiState<List<ChatMessage>>,
    streamingReply: String,
    isSending: Boolean,
    aiError: String?,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingReply.length) {
        val total = messages.size + if (streamingReply.isNotEmpty()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
    ) {
        // Top header bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = thread.agentName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = thread.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onVoiceCall) {
                    Icon(Icons.Rounded.Call, "Voice call", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onVideoCall) {
                    Icon(Icons.Rounded.Videocam, "Video call", tint = MaterialTheme.colorScheme.secondary)
                }
                IconButton(
                    onClick = {
                        val transcript = buildString {
                            append("${thread.title} (${thread.agentName})\n\n")
                            messages.forEach { msg ->
                                append("${if (msg.sender == "USER") "You" else thread.agentName}: ${msg.content}\n\n")
                            }
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, transcript)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Transcript"))
                    }
                ) {
                    Icon(Icons.Rounded.Share, "Share transcript")
                }
            }
        }

        // Messages list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messagesState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            items(messages, key = { it.id.ifBlank { "${it.sender}_${it.content.hashCode()}" } }) { msg ->
                ChatBubble(message = msg, agentName = agent.name)
            }
            if (streamingReply.isNotEmpty()) {
                item(key = "streaming") {
                    ChatBubble(
                        message = ChatMessage(sender = "AGENT", content = streamingReply),
                        agentName = agent.name,
                    )
                }
            }
        }

        if (!aiError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = aiError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        // Reply composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Continue chatting with ${agent.name}...") },
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_reply_input"),
            )
            Surface(
                onClick = {
                    val toSend = draft
                    draft = ""
                    onSend(toSend)
                },
                enabled = draft.isNotBlank() && !isSending,
                shape = RoundedCornerShape(16.dp),
                color = if (draft.isNotBlank() && !isSending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("chat_send_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            "Send",
                            tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage, agentName: String) {
    val isUser = message.sender == "USER"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = if (isUser) "You" else agentName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f) else MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (message.hasImage) "[Camera frame shared]\n${message.content}" else message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
