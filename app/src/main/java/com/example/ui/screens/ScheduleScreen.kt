package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.Agent
import com.example.data.CallMode
import com.example.data.CallSchedule
import com.example.data.dayShortLabel
import com.example.scheduler.CallScheduler
import com.example.ui.components.RoleBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.VoxaEmptyState

@Composable
fun ScheduleScreen(
    agents: List<Agent>,
    schedules: List<CallSchedule>,
    onSaveSchedule: (
        existingId: String?,
        agent: Agent,
        title: String,
        topic: String,
        hour: Int,
        minute: Int,
        daysOfWeek: List<Int>,
        callMode: CallMode,
        enabled: Boolean,
    ) -> Unit,
    onToggleSchedule: (CallSchedule, Boolean) -> Unit,
    onDeleteSchedule: (CallSchedule) -> Unit,
    onRingNow: (CallSchedule) -> Unit,
    onNeedAgents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showEditor by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<CallSchedule?>(null) }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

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
                        text = "Auto Calls",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Your AI calls you automatically on schedule",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = {
                        if (agents.isEmpty()) {
                            onNeedAgents()
                        } else {
                            editingSchedule = null
                            showEditor = true
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_schedule_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New")
                }
            }
        }

        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                StudioCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable call notifications", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Allow notifications so scheduled AI calls ring on time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }
        }

        if (schedules.isEmpty()) {
            item {
                VoxaEmptyState(
                    icon = Icons.Rounded.Alarm,
                    title = "No scheduled calls yet",
                    description = "Set a daily morning check-in, evening friend call, or company standup. Your chosen AI agent will ring you automatically.",
                    actionLabel = if (agents.isNotEmpty()) "Schedule First Call" else "Create an Agent First",
                    onAction = {
                        if (agents.isNotEmpty()) {
                            editingSchedule = null
                            showEditor = true
                        } else {
                            onNeedAgents()
                        }
                    },
                )
            }
        } else {
            items(schedules, key = { it.id }) { schedule ->
                val isVideo = CallMode.fromRaw(schedule.callMode) == CallMode.VIDEO
                val nextMs = CallScheduler.computeNextTriggerMillis(schedule)
                StudioCard(
                    borderColor = if (schedule.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = schedule.formattedTime(),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = if (schedule.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                RoleBadge(
                                    label = if (isVideo) "Video" else "Voice",
                                    accent = if (isVideo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = schedule.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${schedule.agentName} · ${schedule.repeatLabel()}" +
                                    if (schedule.enabled) " · ${CallScheduler.formatCountdown(nextMs)}" else " · Paused",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (schedule.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (schedule.topic.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Topic: ${schedule.topic}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Switch(
                            checked = schedule.enabled,
                            onCheckedChange = { onToggleSchedule(schedule, it) },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { onRingNow(schedule) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ring_now_button_${schedule.id}"),
                        ) {
                            Icon(Icons.Rounded.RingVolume, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ring Now")
                        }
                        IconButton(
                            onClick = {
                                editingSchedule = schedule
                                showEditor = true
                            }
                        ) {
                            Icon(Icons.Rounded.Edit, "Edit schedule", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteSchedule(schedule) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete schedule", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showEditor && agents.isNotEmpty()) {
        ScheduleEditorSheet(
            agents = agents,
            editing = editingSchedule,
            onDismiss = { showEditor = false },
            onSave = { agent, title, topic, hour, minute, days, mode ->
                onSaveSchedule(
                    editingSchedule?.id,
                    agent,
                    title,
                    topic,
                    hour,
                    minute,
                    days,
                    mode,
                    editingSchedule?.enabled ?: true,
                )
                showEditor = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleEditorSheet(
    agents: List<Agent>,
    editing: CallSchedule?,
    onDismiss: () -> Unit,
    onSave: (
        agent: Agent,
        title: String,
        topic: String,
        hour: Int,
        minute: Int,
        days: List<Int>,
        callMode: CallMode,
    ) -> Unit,
) {
    val initialAgent = agents.firstOrNull { it.id == editing?.agentId } ?: agents.first()
    var selectedAgent by remember { mutableStateOf(initialAgent) }
    var title by remember { mutableStateOf(editing?.title ?: "Daily Check-In") }
    var topic by remember { mutableStateOf(editing?.topic.orEmpty()) }
    var callMode by remember { mutableStateOf(CallMode.fromRaw(editing?.callMode ?: if (initialAgent.videoDefault) "VIDEO" else "VOICE")) }
    var selectedDays by remember {
        mutableStateOf(
            editing?.daysOfWeek?.map { it.toInt() }?.toSet() ?: setOf(1, 2, 3, 4, 5)
        )
    }
    val timeState = rememberTimePickerState(
        initialHour = editing?.hour?.toInt() ?: 9,
        initialMinute = editing?.minute?.toInt() ?: 0,
        is24Hour = false,
    )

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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (editing == null) "Schedule Auto-Call" else "Edit Auto-Call",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth(),
            )

            TimePicker(state = timeState)

            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Which agent should call you?", style = MaterialTheme.typography.labelLarge)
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

            // Call mode selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CallMode.entries.forEach { mode ->
                    val selected = callMode == mode
                    Surface(
                        onClick = { callMode = mode },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (mode == CallMode.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(mode.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Repeat days
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (selectedDays.isEmpty()) "Repeat: Once" else "Repeat days",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    (1..7).forEach { day ->
                        val active = day in selectedDays
                        Surface(
                            onClick = {
                                selectedDays = if (active) selectedDays - day else selectedDays + day
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = dayShortLabel(day).take(2),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 80) title = it },
                label = { Text("Call title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = topic,
                onValueChange = { if (it.length <= 400) topic = it },
                label = { Text("What should we talk about? (optional)") },
                placeholder = { Text("Review my goals, practice English, check company tasks") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    onSave(
                        selectedAgent,
                        title,
                        topic,
                        timeState.hour,
                        timeState.minute,
                        selectedDays.sorted(),
                        callMode,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_schedule_button"),
            ) {
                Text("Save Scheduled Call")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
