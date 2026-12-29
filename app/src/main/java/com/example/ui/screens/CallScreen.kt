package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AgentRoleCategory
import com.example.ui.ActiveCallSession
import com.example.ui.CallPhase
import com.example.ui.components.LiveWaveformBars
import com.example.ui.components.RoleBadge
import com.example.ui.components.formatDuration
import com.example.ui.theme.accentColorForToken

@Composable
fun CallScreen(
    session: ActiveCallSession,
    isListening: Boolean,
    isSpeaking: Boolean,
    partialTranscript: String,
    audioLevel: Float,
    onToggleMic: () -> Unit,
    onToggleVideo: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onInterruptSpeaking: () -> Unit,
    onSendTurn: (text: String, cameraFrame: Bitmap?) -> Unit,
    onSaveLastAsTask: (String) -> Unit,
    onHangUp: () -> Unit,
) {
    BackHandler { onHangUp() }

    val context = LocalContext.current
    val accent = accentColorForToken(session.agent.colorToken)
    var typedDraft by remember { mutableStateOf("") }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasAudioPerm = result[Manifest.permission.RECORD_AUDIO] == true || hasAudioPerm
        hasCameraPerm = result[Manifest.permission.CAMERA] == true || hasCameraPerm
    }

    LaunchedEffect(session.videoOn) {
        val needed = buildList {
            if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
            if (session.videoOn && !hasCameraPerm) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        }
    }

    val transition = rememberInfiniteTransition(label = "live_orb_pulse")
    val breathe by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )

    val previewOrb = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_voice_orb_1798557440806)
    } else null

    val latestCaption = when {
        session.streamingReply.isNotBlank() -> session.streamingReply
        partialTranscript.isNotBlank() -> "You: $partialTranscript"
        else -> session.messages.lastOrNull()?.content.orEmpty()
    }

    val statusLabel = when {
        session.phase == CallPhase.THINKING -> "Thinking with Gemini..."
        isSpeaking || session.phase == CallPhase.SPEAKING -> "${session.agent.name} is speaking"
        isListening || session.phase == CallPhase.LISTENING -> "Listening live..."
        else -> "Connected"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.18f),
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
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar with agent info, duration & camera PiP indicator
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
                            text = session.agent.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        RoleBadge(
                            label = AgentRoleCategory.fromRaw(session.agent.roleCategory).label,
                            accent = accent,
                        )
                    }
                    Text(
                        text = "$statusLabel · ${formatDuration(session.durationSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }

                // Hands-free toggle pill
                Surface(
                    onClick = onToggleHandsFree,
                    shape = RoundedCornerShape(999.dp),
                    color = if (session.autoHandsFree) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (session.autoHandsFree) accent else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.height(48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            "Hands-free mode",
                            tint = if (session.autoHandsFree) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (session.autoHandsFree) "Live" else "Manual",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (session.autoHandsFree) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Center visual stage: live camera preview (when video ON) + glowing Gemini orb
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            ) {
                if (session.videoOn && hasCameraPerm) {
                    LiveCameraPreview(
                        useFrontCamera = session.useFrontCamera,
                        onPreviewReady = { previewViewRef = it },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(width = 132.dp, height = 178.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        IconButton(onClick = onFlipCamera) {
                            Icon(
                                Icons.Rounded.Cameraswitch,
                                "Switch camera",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(210.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val activeBoost = if (isListening) (1f + audioLevel * 0.25f) else breathe
                            drawCircle(
                                color = accent.copy(alpha = if (isSpeaking || isListening) 0.42f else 0.18f),
                                radius = size.minDimension * 0.38f * activeBoost,
                                style = Stroke(width = 3.dp.toPx()),
                            )
                            drawCircle(
                                color = accent.copy(alpha = 0.16f),
                                radius = size.minDimension * 0.46f * breathe,
                            )
                        }
                        AsyncImage(
                            model = R.drawable.img_voice_orb_1798557440806,
                            contentDescription = "Gemini Live voice presence orb",
                            placeholder = previewOrb,
                            error = previewOrb,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(144.dp)
                                .clip(CircleShape),
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    if (session.phase == CallPhase.THINKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = accent,
                        )
                    } else {
                        LiveWaveformBars(
                            active = isListening || isSpeaking,
                            color = accent,
                            level = if (isListening) audioLevel else 0.7f,
                            modifier = Modifier.height(32.dp),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    if (latestCaption.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = latestCaption,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }

                    if (!session.errorText.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = session.errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }

                    // Quick contextual actions
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (session.videoOn && hasCameraPerm) {
                            Surface(
                                onClick = {
                                    val frame = runCatching { previewViewRef?.bitmap }.getOrNull()
                                    onSendTurn(
                                        typedDraft.ifBlank { "Look at my live camera and tell me what you notice." },
                                        frame,
                                    )
                                    typedDraft = ""
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("vision_ask_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                    Text("Show & Ask", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }

                        val lastUserPrompt = session.messages.lastOrNull { it.sender == "USER" }?.content
                        if (!lastUserPrompt.isNullOrBlank()) {
                            Surface(
                                onClick = { onSaveLastAsTask(lastUserPrompt) },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.TaskAlt, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                                    Text("Run as Task", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom type-or-talk bar + call controls
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = typedDraft,
                        onValueChange = { typedDraft = it },
                        placeholder = { Text("Speak freely or type a message / task...") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("call_message_input"),
                    )
                    Surface(
                        onClick = {
                            val toSend = typedDraft
                            val frame = if (session.videoOn && hasCameraPerm) {
                                runCatching { previewViewRef?.bitmap }.getOrNull()
                            } else null
                            typedDraft = ""
                            onSendTurn(toSend, frame)
                        },
                        enabled = typedDraft.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                        color = if (typedDraft.isNotBlank()) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("call_send_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                "Send",
                                tint = if (typedDraft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Main hardware-style call control dock
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Video Toggle
                        DockIconButton(
                            icon = if (session.videoOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = if (session.videoOn) "Video on" else "Video off",
                            bg = if (session.videoOn) MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
                            tint = if (session.videoOn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = {
                                if (!hasCameraPerm && !session.videoOn) {
                                    permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                }
                                onToggleVideo()
                            },
                            testTag = "toggle_video_button",
                        )

                        // Mic / Speak Toggle
                        DockIconButton(
                            icon = if (isListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            label = if (isListening) "Listening" else "Speak",
                            bg = if (isListening) accent else MaterialTheme.colorScheme.surfaceContainer,
                            tint = if (isListening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                if (!hasAudioPerm) {
                                    permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                } else {
                                    onToggleMic()
                                }
                            },
                            testTag = "toggle_mic_button",
                        )

                        // Barge-in / Stop Speaking
                        if (isSpeaking || session.phase == CallPhase.THINKING) {
                            DockIconButton(
                                icon = Icons.Rounded.Stop,
                                label = "Interrupt",
                                bg = MaterialTheme.colorScheme.surfaceContainerHighest,
                                tint = MaterialTheme.colorScheme.onSurface,
                                onClick = onInterruptSpeaking,
                                testTag = "interrupt_button",
                            )
                        } else {
                            DockIconButton(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Ask AI",
                                bg = MaterialTheme.colorScheme.surfaceContainer,
                                tint = accent,
                                onClick = {
                                    val frame = if (session.videoOn && hasCameraPerm) {
                                        runCatching { previewViewRef?.bitmap }.getOrNull()
                                    } else null
                                    onSendTurn("Give me a quick check-in thought or suggestion.", frame)
                                },
                                testTag = "quick_checkin_button",
                            )
                        }

                        // Hang up
                        DockIconButton(
                            icon = Icons.Rounded.CallEnd,
                            label = "End call",
                            bg = MaterialTheme.colorScheme.error,
                            tint = Color.White,
                            onClick = onHangUp,
                            testTag = "end_call_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .size(56.dp)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun LiveCameraPreview(
    useFrontCamera: Boolean,
    onPreviewReady: (PreviewView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    LaunchedEffect(previewView) {
        onPreviewReady(previewView)
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null
        future.addListener({
            try {
                val provider = future.get()
                boundProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val selector = if (useFrontCamera && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (e: Exception) {
                Log.w("LiveCameraPreview", "Camera bind unavailable: ${e.message}")
            }
        }, executor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
