package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AgentRoleCategory
import com.example.ui.ActiveCallSession
import com.example.ui.components.RoleBadge
import com.example.ui.theme.accentColorForToken

@Composable
fun IncomingCallScreen(
    session: ActiveCallSession,
    onAnswerVoice: () -> Unit,
    onAnswerVideo: () -> Unit,
    onSnooze: () -> Unit,
    onDecline: () -> Unit,
) {
    val accent = accentColorForToken(session.agent.colorToken)
    val transition = rememberInfiniteTransition(label = "incoming_pulse")
    val ring1 by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "ring1",
    )
    val ring2 by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(tween(1500, delayMillis = 750, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "ring2",
    )
    val previewOrb = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_voice_orb_1798557440806)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background,
                    )
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RoleBadge(
                    label = if (session.videoOn) "INCOMING VIDEO CALL" else "INCOMING VOICE CALL",
                    accent = accent,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = session.agent.name,
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = AgentRoleCategory.fromRaw(session.agent.roleCategory).label +
                        if (session.scheduleTitle.isNotBlank()) " · ${session.scheduleTitle}" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (session.topic.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Text(
                            text = "Agenda: ${session.topic}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // Pulsing live orb
            Box(
                modifier = Modifier.size(260.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseR = size.minDimension * 0.34f
                    drawCircle(
                        color = accent.copy(alpha = (1.4f - ring1).coerceIn(0f, 0.55f)),
                        radius = baseR * ring1,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        color = accent.copy(alpha = (1.4f - ring2).coerceIn(0f, 0.45f)),
                        radius = baseR * ring2,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                AsyncImage(
                    model = R.drawable.img_voice_orb_1798557440806,
                    contentDescription = "${session.agent.name} incoming call orb",
                    placeholder = previewOrb,
                    error = previewOrb,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape),
                )
            }

            // Actions
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Surface(
                    onClick = onSnooze,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("snooze_call_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Snooze, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text("Snooze 5 min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallCircleAction(
                        icon = Icons.Rounded.CallEnd,
                        label = "Decline",
                        bg = MaterialTheme.colorScheme.error,
                        tint = Color.White,
                        onClick = onDecline,
                        testTag = "decline_call_button",
                    )
                    CallCircleAction(
                        icon = Icons.Rounded.Call,
                        label = "Voice",
                        bg = MaterialTheme.colorScheme.tertiary,
                        tint = MaterialTheme.colorScheme.onTertiary,
                        onClick = onAnswerVoice,
                        testTag = "answer_voice_button",
                    )
                    CallCircleAction(
                        icon = Icons.Rounded.Videocam,
                        label = "Video",
                        bg = MaterialTheme.colorScheme.secondary,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        onClick = onAnswerVideo,
                        testTag = "answer_video_button",
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = bg,
            modifier = Modifier
                .size(72.dp)
                .testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(30.dp))
            }
        }
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
