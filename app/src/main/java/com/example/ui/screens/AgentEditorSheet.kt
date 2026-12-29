package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.Agent
import com.example.data.AgentRoleCategory
import com.example.data.ColorToken
import com.example.data.VoiceStyle
import com.example.ui.theme.accentColorForToken

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentEditorSheet(
    editing: Agent?,
    onDismiss: () -> Unit,
    onPreviewVoice: (VoiceStyle, String) -> Unit,
    onSave: (
        name: String,
        roleCategory: AgentRoleCategory,
        tagline: String,
        personaPrompt: String,
        companyName: String,
        voiceStyle: VoiceStyle,
        colorToken: ColorToken,
        videoDefault: Boolean,
        greeting: String,
    ) -> Unit,
) {
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var category by remember { mutableStateOf(AgentRoleCategory.fromRaw(editing?.roleCategory ?: "FRIEND")) }
    var tagline by remember { mutableStateOf(editing?.tagline.orEmpty()) }
    var companyName by remember { mutableStateOf(editing?.companyName.orEmpty()) }
    var personaPrompt by remember {
        mutableStateOf(
            editing?.personaPrompt
                ?: "Be warm, natural, and conversational. Help the user think clearly and get things done."
        )
    }
    var voiceStyle by remember { mutableStateOf(VoiceStyle.fromRaw(editing?.voiceStyle ?: "NOVA")) }
    var colorToken by remember { mutableStateOf(ColorToken.fromRaw(editing?.colorToken ?: "CYAN")) }
    var videoDefault by remember { mutableStateOf(editing?.videoDefault ?: true) }
    var greeting by remember { mutableStateOf(editing?.greeting ?: "Hey! Good to hear your voice. What's up?") }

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
            Text(
                text = if (editing == null) "Create AI Agent" else "Edit ${editing.name}",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                label = { Text("Agent name") },
                placeholder = { Text("e.g. Nova, Apex CEO, Study Buddy") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_name_input"),
            )

            // Role category picker (Friend, Company, etc.)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Role / Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AgentRoleCategory.entries.forEach { role ->
                        val selected = category == role
                        Surface(
                            onClick = {
                                category = role
                                if (editing == null && tagline.isBlank()) tagline = role.subtitle
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = role.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            if (category == AgentRoleCategory.COMPANY || category == AgentRoleCategory.SUPPORT || category == AgentRoleCategory.DEVELOPER) {
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { if (it.length <= 80) companyName = it },
                    label = { Text("Company or Team name (optional)") },
                    placeholder = { Text("e.g. Acme Corp, Growth Team") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = tagline,
                onValueChange = { if (it.length <= 120) tagline = it },
                label = { Text("Short role summary") },
                placeholder = { Text("Warm everyday friend & brainstorm partner") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = personaPrompt,
                onValueChange = { if (it.length <= 2000) personaPrompt = it },
                label = { Text("Personality & instructions") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = greeting,
                onValueChange = { if (it.length <= 300) greeting = it },
                label = { Text("Opening greeting when calling") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            // Voice style picker + live preview
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gemini Live Voice Style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceStyle.entries.forEach { style ->
                        val selected = voiceStyle == style
                        Surface(
                            onClick = {
                                voiceStyle = style
                                onPreviewVoice(style, "Hi, I'm ${name.ifBlank { style.label }}. Ready to talk.")
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Column {
                                    Text(style.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(style.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Color accent picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aura Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ColorToken.entries.forEach { token ->
                        val swatch = accentColorForToken(token.name)
                        val selected = colorToken == token
                        Surface(
                            onClick = { colorToken = token },
                            shape = CircleShape,
                            color = if (selected) swatch.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) swatch else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Video on by default", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("Turn on live camera when calling this agent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = videoDefault, onCheckedChange = { videoDefault = it })
            }

            Button(
                onClick = {
                    onSave(
                        name.ifBlank { "New Agent" },
                        category,
                        tagline,
                        personaPrompt,
                        companyName,
                        voiceStyle,
                        colorToken,
                        videoDefault,
                        greeting,
                    )
                },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_agent_button"),
            ) {
                Text(if (editing == null) "Save Agent" else "Update Agent")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
