package com.example.ui.screens

import android.app.AlarmManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.MAX_AGENTS_LIMIT
import com.example.data.UserProfile
import com.example.ui.components.AgentCapacityBar
import com.example.ui.components.StudioCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    userEmail: String,
    profile: UserProfile?,
    agentCount: Int,
    onDismiss: () -> Unit,
    onSavePreferences: (displayName: String, defaultVideoOn: Boolean, defaultSpeechRate: Double) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    var displayName by remember { mutableStateOf(profile?.displayName.orEmpty()) }
    var defaultVideoOn by remember { mutableStateOf(profile?.defaultVideoOn ?: true) }
    var speechRate by remember { mutableDoubleStateOf(profile?.defaultSpeechRate ?: 1.0) }

    val canExactAlarm = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        } else true
    }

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
            Text("Profile & More", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = userEmail.ifBlank { "Signed in with Google" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            StudioCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                AgentCapacityBar(currentCount = agentCount, maxCount = MAX_AGENTS_LIMIT)
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 80) displayName = it },
                label = { Text("Your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Default Video On", style = MaterialTheme.typography.titleSmall)
                    Text("Open calls with live camera ready", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = defaultVideoOn, onCheckedChange = { defaultVideoOn = it })
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("AI Voice Speed", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "%.2fx".format(speechRate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = speechRate.toFloat(),
                    onValueChange = { speechRate = it.toDouble() },
                    valueRange = 0.75f..1.4f,
                )
            }

            StudioCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                borderColor = if (canExactAlarm) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outline,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (canExactAlarm) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (canExactAlarm) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Exact call timing", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (canExactAlarm) "Granted for precise scheduled calls" else "Optional: allow exact alarms for to-the-second ringing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Open Alarm Settings")
                    }
                }
            }

            Button(
                onClick = {
                    onSavePreferences(displayName, defaultVideoOn, speechRate)
                    onDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("Save Preferences")
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
