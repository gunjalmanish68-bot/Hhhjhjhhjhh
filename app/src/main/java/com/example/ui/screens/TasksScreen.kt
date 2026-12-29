package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Agent
import com.example.data.AgentTask
import com.example.data.TaskStatus
import com.example.ui.components.RoleBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.VoxaEmptyState

@Composable
fun TasksScreen(
    agents: List<Agent>,
    tasks: List<AgentTask>,
    onDelegateTask: (agent: Agent, title: String, prompt: String) -> Unit,
    onToggleStep: (AgentTask, Int) -> Unit,
    onDeleteTask: (AgentTask) -> Unit,
    onNeedAgents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showCreate by remember { mutableStateOf(false) }
    var selectedTask by remember { mutableStateOf<AgentTask?>(null) }
    var statusFilter by remember { mutableStateOf<TaskStatus?>(null) }

    val filtered = remember(tasks, statusFilter) {
        if (statusFilter == null) tasks
        else tasks.filter { TaskStatus.fromRaw(it.status) == statusFilter }
    }

    // Keep detail sheet synced with live Firestore updates
    val liveSelected = selectedTask?.let { sel -> tasks.firstOrNull { it.id == sel.id } ?: sel }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Tasks",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Give any task — your agents execute it with Gemini",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = {
                        if (agents.isEmpty()) onNeedAgents() else showCreate = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("delegate_task_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Give Task")
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TaskFilterChip("All (${tasks.size})", statusFilter == null) { statusFilter = null }
                TaskFilterChip("Done", statusFilter == TaskStatus.COMPLETED) {
                    statusFilter = if (statusFilter == TaskStatus.COMPLETED) null else TaskStatus.COMPLETED
                }
                TaskFilterChip("Running", statusFilter == TaskStatus.RUNNING) {
                    statusFilter = if (statusFilter == TaskStatus.RUNNING) null else TaskStatus.RUNNING
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                VoxaEmptyState(
                    icon = Icons.Rounded.TaskAlt,
                    title = "No tasks delegated yet",
                    description = "Ask your Company agent to draft a pitch email, your Planner to organize your week, or your Coach to build a workout plan.",
                    actionLabel = if (agents.isNotEmpty()) "Give First Task" else "Create an Agent First",
                    onAction = {
                        if (agents.isNotEmpty()) showCreate = true else onNeedAgents()
                    },
                )
            }
        } else {
            items(filtered, key = { it.id }) { task ->
                val status = TaskStatus.fromRaw(task.status)
                val badgeColor = when (status) {
                    TaskStatus.COMPLETED -> MaterialTheme.colorScheme.tertiary
                    TaskStatus.RUNNING -> MaterialTheme.colorScheme.primary
                    TaskStatus.FAILED -> MaterialTheme.colorScheme.error
                    TaskStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                StudioCard(onClick = { selectedTask = task }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            when (status) {
                                TaskStatus.RUNNING -> CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TaskStatus.COMPLETED -> Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                TaskStatus.FAILED -> Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                TaskStatus.PENDING -> Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        RoleBadge(label = status.label, accent = badgeColor)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = task.summary.ifBlank { task.prompt },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "By ${task.agentName}" +
                                if (task.steps.isNotEmpty()) " · ${task.completedSteps.size}/${task.steps.size} steps" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        IconButton(onClick = { onDeleteTask(task) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete task", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCreate && agents.isNotEmpty()) {
        TaskComposerSheet(
            agents = agents,
            onDismiss = { showCreate = false },
            onSubmit = { agent, title, prompt ->
                showCreate = false
                onDelegateTask(agent, title, prompt)
            },
        )
    }

    liveSelected?.let { task ->
        TaskDetailSheet(
            task = task,
            onDismiss = { selectedTask = null },
            onToggleStep = { idx -> onToggleStep(task, idx) },
            onShare = {
                val shareText = buildString {
                    append(task.title).append("\n")
                    append("By ${task.agentName}\n\n")
                    if (task.summary.isNotBlank()) append(task.summary).append("\n\n")
                    if (task.deliverable.isNotBlank()) append(task.deliverable).append("\n\n")
                    if (task.steps.isNotEmpty()) {
                        append("Action steps:\n")
                        task.steps.forEachIndexed { idx, step ->
                            val mark = if (idx.toLong() in task.completedSteps) "[x]" else "[ ]"
                            append("$mark $step\n")
                        }
                    }
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(intent, "Share AI Deliverable"))
            },
        )
    }
}

@Composable
private fun TaskFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskComposerSheet(
    agents: List<Agent>,
    onDismiss: () -> Unit,
    onSubmit: (Agent, String, String) -> Unit,
) {
    var selectedAgent by remember { mutableStateOf(agents.first()) }
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Delegate Task to Agent", style = MaterialTheme.typography.headlineMedium)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Assign to", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    agents.forEach { agent ->
                        val selected = agent.id == selectedAgent.id
                        Surface(
                            onClick = { selectedAgent = agent },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = agent.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 120) title = it },
                label = { Text("Task title (optional)") },
                placeholder = { Text("e.g. Launch email sequence") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = prompt,
                onValueChange = { if (it.length <= 2000) prompt = it },
                label = { Text("What should ${selectedAgent.name} do?") },
                placeholder = { Text("Write a clear pitch email, plan my week, outline a YouTube video...") },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_prompt_input"),
            )

            Button(
                onClick = { onSubmit(selectedAgent, title, prompt) },
                enabled = prompt.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_task_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run with ${selectedAgent.name}")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskDetailSheet(
    task: AgentTask,
    onDismiss: () -> Unit,
    onToggleStep: (Int) -> Unit,
    onShare: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Completed by ${task.agentName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Rounded.Share, "Share deliverable", tint = MaterialTheme.colorScheme.primary)
                }
            }

            if (task.summary.isNotBlank()) {
                StudioCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text("Summary", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text(task.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            if (task.deliverable.isNotBlank()) {
                StudioCard {
                    Text("Deliverable", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(task.deliverable, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            if (task.steps.isNotEmpty()) {
                Text("Action Checklist", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    task.steps.forEachIndexed { idx, step ->
                        val checked = idx.toLong() in task.completedSteps
                        Surface(
                            onClick = { onToggleStep(idx) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (checked) "Completed" else "Pending",
                                    tint = if (checked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
