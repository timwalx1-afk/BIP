package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.MemoryCategory
import com.example.data.model.UserSettings
import com.example.data.model.WakeWordMode
import com.example.data.remote.NewsHeadline
import com.example.data.remote.WeatherReport
import com.example.ui.DailyBriefState
import com.example.ui.OrbVisualPhase
import com.example.ui.PendingActionPrompt
import com.example.ui.TypingFootstepsState
import com.example.ui.components.ActionConfirmationCard
import com.example.ui.components.AnimatedFootstepsTrail
import com.example.ui.components.BipTypingFootstepsIndicator
import com.example.ui.components.BlinkingTypingCursor
import com.example.ui.components.MemorySuggestionBanner
import com.example.ui.components.PulsingPlasmaOrb
import com.example.ui.components.SpeakingAudioWaveform
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.NeonLavender
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlasmaPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voice.SUPPORTED_BIP_LANGUAGES
import com.example.voice.VoiceSessionState

@Composable
fun MainAssistantScreen(
    settings: UserSettings,
    orbPhase: OrbVisualPhase,
    voiceState: VoiceSessionState,
    dailyBrief: DailyBriefState,
    typingFootsteps: TypingFootstepsState,
    pendingAction: PendingActionPrompt?,
    suggestedMemory: Pair<MemoryCategory, String>?,
    streamingReply: String,
    latestAssistantMessage: ChatMessage?,
    aiError: String?,
    statusBanner: String?,
    wakeServiceRunning: Boolean,
    micGranted: Boolean,
    isDefaultAssistant: Boolean,
    onOrbClick: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    onOpenVoiceScreen: () -> Unit,
    onOpenChatScreen: () -> Unit,
    onOpenPermissions: () -> Unit,
    onSetDefaultAssistant: () -> Unit,
    onRefreshBrief: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onAcceptMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rms = (voiceState as? VoiceSessionState.Listening)?.rmsLevel ?: 0f

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianBlack, DeepSpace, ObsidianBlack)
                )
            )
    ) {
        val isWide = maxWidth >= 720.dp
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "BIP",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = when {
                            wakeServiceRunning -> "Hey BIP · Background Active"
                            settings.wakeWordEnum() == WakeWordMode.IN_APP -> "Hey BIP · In-App Standby"
                            else -> "Tap orb to speak"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (wakeServiceRunning) EmeraldSuccess else ElectricBlue
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isDefaultAssistant) {
                        AssistChip(
                            onClick = onSetDefaultAssistant,
                            label = { Text("Set Default") },
                            leadingIcon = {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = ElectricBlue.copy(alpha = 0.14f),
                                labelColor = ElectricBlue,
                                leadingIconContentColor = ElectricBlue
                            ),
                            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("home_set_default_assistant_chip")
                        )
                    }
                    if (!micGranted) {
                        AssistChip(
                            onClick = onOpenPermissions,
                            label = { Text("Enable Mic") },
                            leadingIcon = {
                                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = CoralError.copy(alpha = 0.18f),
                                labelColor = CoralError,
                                leadingIconContentColor = CoralError
                            ),
                            modifier = Modifier.testTag("enable_mic_chip")
                        )
                    }
                    IconButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_permissions_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Permissions and setup",
                            tint = NeonLavender
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isWide) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .widthIn(max = 900.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        OrbStageSection(
                            orbPhase = orbPhase,
                            voiceState = voiceState,
                            rms = rms,
                            onOrbClick = onOrbClick,
                            onOpenVoiceScreen = onOpenVoiceScreen,
                            onOpenChatScreen = onOpenChatScreen
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        DailyBriefCard(dailyBrief = dailyBrief, onRefresh = onRefreshBrief)
                        FeedbackAndActionsSection(
                            typingFootsteps = typingFootsteps,
                            streamingReply = streamingReply,
                            latestAssistantMessage = latestAssistantMessage,
                            pendingAction = pendingAction,
                            suggestedMemory = suggestedMemory,
                            aiError = aiError,
                            statusBanner = statusBanner,
                            onConfirmAction = onConfirmAction,
                            onCancelAction = onCancelAction,
                            onAcceptMemory = onAcceptMemory,
                            onDismissMemory = onDismissMemory,
                            onDismissError = onDismissError
                        )
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    DailyBriefStrip(dailyBrief = dailyBrief, onRefresh = onRefreshBrief)
                    OrbStageSection(
                        orbPhase = orbPhase,
                        voiceState = voiceState,
                        rms = rms,
                        onOrbClick = onOrbClick,
                        onOpenVoiceScreen = onOpenVoiceScreen,
                        onOpenChatScreen = onOpenChatScreen
                    )
                    FeedbackAndActionsSection(
                        typingFootsteps = typingFootsteps,
                        streamingReply = streamingReply,
                        latestAssistantMessage = latestAssistantMessage,
                        pendingAction = pendingAction,
                        suggestedMemory = suggestedMemory,
                        aiError = aiError,
                        statusBanner = statusBanner,
                        onConfirmAction = onConfirmAction,
                        onCancelAction = onCancelAction,
                        onAcceptMemory = onAcceptMemory,
                        onDismissMemory = onDismissMemory,
                        onDismissError = onDismissError
                    )
                    if (dailyBrief.motivation.isNotBlank()) {
                        DailyBriefCard(dailyBrief = dailyBrief, onRefresh = onRefreshBrief)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick commands row
            Text(
                text = "QUICK COMMANDS",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted,
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                val quickPrompts = listOf(
                    "What's the weather today?",
                    "Latest tech news",
                    "What's on my calendar?",
                    "Read my notifications",
                    "Check battery status",
                    "Give me a 5-minute focus plan"
                )
                quickPrompts.forEachIndexed { idx, prompt ->
                    AssistChip(
                        onClick = { onQuickPrompt(prompt) },
                        label = { Text(prompt) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightSurface,
                            labelColor = TextPrimary
                        ),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.testTag("quick_prompt_chip_$idx")
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OrbStageSection(
    orbPhase: OrbVisualPhase,
    voiceState: VoiceSessionState,
    rms: Float,
    onOrbClick: () -> Unit,
    onOpenVoiceScreen: () -> Unit,
    onOpenChatScreen: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        PulsingPlasmaOrb(
            phase = orbPhase,
            rmsLevel = rms,
            size = 216.dp,
            onClick = onOrbClick
        )
        Spacer(modifier = Modifier.height(8.dp))
        val phaseLabel = when (orbPhase) {
            OrbVisualPhase.IDLE -> "Ready · Tap orb or say \"Hey BIP\""
            OrbVisualPhase.WAKE_STANDBY -> "Standing by for \"Hey BIP\"..."
            OrbVisualPhase.LISTENING -> {
                val partial = (voiceState as? VoiceSessionState.Listening)?.partialText.orEmpty()
                if (partial.isNotBlank()) "\"$partial\"" else "Listening..."
            }
            OrbVisualPhase.THINKING -> "Thinking..."
            OrbVisualPhase.SPEAKING -> "Speaking · Tap orb to interrupt"
            OrbVisualPhase.AWAITING_CONFIRMATION -> "Awaiting your confirmation"
            OrbVisualPhase.ERROR -> "Check status below"
        }
        Text(
            text = phaseLabel,
            style = MaterialTheme.typography.titleMedium,
            color = ElectricBlue,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onOpenVoiceScreen,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlue,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_voice_studio_button")
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Voice Mode", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onOpenChatScreen,
                border = BorderStroke(1.dp, PlasmaPurple.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonLavender),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_text_chat_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Text Chat")
            }
        }
    }
}

@Composable
private fun DailyBriefStrip(
    dailyBrief: DailyBriefState,
    onRefresh: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        val weatherVal = dailyBrief.weather?.let { "${it.temperatureC.toInt()}°C · ${it.condition}" } ?: "Tap to sync"
        TelemetryPill(Icons.Filled.WbSunny, weatherVal, ElectricBlue)
        val batVal = dailyBrief.battery?.let { "${it.levelPercent}%${if (it.isCharging) " ⚡" else ""}" } ?: "--%"
        TelemetryPill(Icons.Filled.BatteryChargingFull, batVal, EmeraldSuccess)
        TelemetryPill(Icons.Filled.CalendarToday, "${dailyBrief.calendarCount} events", NeonLavender)
        IconButton(
            onClick = onRefresh,
            modifier = Modifier
                .size(36.dp)
                .testTag("refresh_brief_button")
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh daily brief", tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TelemetryPill(icon: ImageVector, label: String, tint: Color) {
    Surface(
        color = MidnightSurface,
        border = BorderStroke(1.dp, BorderHairline),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
    }
}

@Composable
private fun DailyBriefCard(
    dailyBrief: DailyBriefState,
    onRefresh: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, BorderHairline),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "DAILY BRIEFING",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricBlue
                )
                IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
            if (dailyBrief.weather != null) {
                Text(
                    text = "${dailyBrief.weather.locationLabel}: ${dailyBrief.weather.temperatureC.toInt()}°C, ${dailyBrief.weather.condition}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonLavender
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = dailyBrief.motivation.ifBlank {
                    "Syncing your live morning briefing..."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun FeedbackAndActionsSection(
    typingFootsteps: TypingFootstepsState,
    streamingReply: String,
    latestAssistantMessage: ChatMessage?,
    pendingAction: PendingActionPrompt?,
    suggestedMemory: Pair<MemoryCategory, String>?,
    aiError: String?,
    statusBanner: String?,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onAcceptMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onDismissError: () -> Unit
) {
    if (aiError != null) {
        Surface(
            color = CoralError.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(12.dp)
            ) {
                Text(aiError, style = MaterialTheme.typography.bodySmall, color = CoralError, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismissError) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = CoralError)
                }
            }
        }
    }

    if (statusBanner != null) {
        Surface(
            color = ElectricBlue.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(statusBanner, style = MaterialTheme.typography.bodySmall, color = ElectricBlue, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = ElectricBlue, modifier = Modifier.size(16.dp))
                }
            }
        }
    }

    BipTypingFootstepsIndicator(footsteps = typingFootsteps)

    if (pendingAction != null) {
        ActionConfirmationCard(
            pending = pendingAction,
            onConfirm = onConfirmAction,
            onCancel = onCancelAction
        )
    }

    MemorySuggestionBanner(
        suggestion = suggestedMemory,
        onAccept = onAcceptMemory,
        onDismiss = onDismissMemory
    )

    val isTypingHere = streamingReply.isNotBlank()
    val previewText = streamingReply.ifBlank { latestAssistantMessage?.content.orEmpty() }
    if (previewText.isNotBlank()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MidnightElevated),
            border = BorderStroke(
                1.dp,
                if (isTypingHere) ElectricBlue.copy(alpha = 0.7f) else PlasmaPurple.copy(alpha = 0.4f)
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isTypingHere) "BIP TYPING..." else "LATEST RESPONSE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isTypingHere) ElectricBlue else NeonLavender
                    )
                    if (isTypingHere) {
                        AnimatedFootstepsTrail(
                            modifier = Modifier
                                .width(72.dp)
                                .height(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
                if (isTypingHere) {
                    Spacer(modifier = Modifier.height(6.dp))
                    BlinkingTypingCursor()
                }
            }
        }
    }
}

@Composable
fun VoiceConversationScreen(
    settings: UserSettings,
    orbPhase: OrbVisualPhase,
    voiceState: VoiceSessionState,
    typingFootsteps: TypingFootstepsState,
    streamingReply: String,
    messages: List<ChatMessage>,
    pendingAction: PendingActionPrompt?,
    suggestedMemory: Pair<MemoryCategory, String>?,
    aiError: String?,
    onOrbClick: () -> Unit,
    onInterruptSpeech: () -> Unit,
    onStopVoice: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onAcceptMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showLangStrip by remember { mutableStateOf(false) }
    val rms = (voiceState as? VoiceSessionState.Listening)?.rmsLevel ?: 0f
    val partialTranscript = (voiceState as? VoiceSessionState.Listening)?.partialText.orEmpty()
    val lastUser = messages.lastOrNull { it.role == "user" }?.content.orEmpty()
    val lastAssistant = streamingReply.ifBlank {
        messages.lastOrNull { it.role == "assistant" }?.content.orEmpty()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, DeepSpace, ObsidianBlack)))
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Header + Language selector
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
        ) {
            Column {
                Text("Voice Session", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(
                    text = "Two-way interruptible AI voice",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            AssistChip(
                onClick = { showLangStrip = !showLangStrip },
                label = { Text(settings.preferredLanguage) },
                leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MidnightSurface,
                    labelColor = ElectricBlue,
                    leadingIconContentColor = ElectricBlue
                ),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.testTag("voice_language_chip")
            )
        }

        if (showLangStrip) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                SUPPORTED_BIP_LANGUAGES.forEach { lang ->
                    val selected = lang.code == settings.preferredLanguage
                    AssistChip(
                        onClick = {
                            onLanguageChange(lang.code)
                            showLangStrip = false
                        },
                        label = { Text(lang.label) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (selected) ElectricBlue else MidnightSurface,
                            labelColor = if (selected) ObsidianBlack else TextPrimary
                        )
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
        ) {
            PulsingPlasmaOrb(
                phase = orbPhase,
                rmsLevel = rms,
                size = 228.dp,
                onClick = onOrbClick
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (orbPhase == OrbVisualPhase.SPEAKING) {
                SpeakingAudioWaveform(onInterrupt = onInterruptSpeech)
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (partialTranscript.isNotBlank()) {
                Text(
                    text = "\"$partialTranscript\"",
                    style = MaterialTheme.typography.titleLarge,
                    color = ElectricBlue,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
            } else if (lastUser.isNotBlank()) {
                Text(
                    text = "You: $lastUser",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (typingFootsteps.active) {
                BipTypingFootstepsIndicator(footsteps = typingFootsteps)
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (lastAssistant.isNotBlank()) {
                val isTypingVoiceReply = streamingReply.isNotBlank()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, if (isTypingVoiceReply) ElectricBlue.copy(alpha = 0.65f) else BorderHairline),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = lastAssistant,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                        if (isTypingVoiceReply) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnimatedFootstepsTrail(
                                    modifier = Modifier
                                        .width(72.dp)
                                        .height(20.dp)
                                )
                                Text(
                                    text = "BIP is typing...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlue
                                )
                                BlinkingTypingCursor()
                            }
                        }
                    }
                }
            }

            if (pendingAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                ActionConfirmationCard(
                    pending = pendingAction,
                    onConfirm = onConfirmAction,
                    onCancel = onCancelAction
                )
            }

            if (suggestedMemory != null) {
                Spacer(modifier = Modifier.height(12.dp))
                MemorySuggestionBanner(
                    suggestion = suggestedMemory,
                    onAccept = onAcceptMemory,
                    onDismiss = onDismissMemory
                )
            }

            if (aiError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = CoralError.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(aiError, style = MaterialTheme.typography.bodySmall, color = CoralError, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismissError) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = CoralError)
                        }
                    }
                }
            }
        }

        // Bottom Voice Controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 10.dp)
        ) {
            FilledIconButton(
                onClick = onOrbClick,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = ElectricBlue,
                    contentColor = ObsidianBlack
                ),
                modifier = Modifier
                    .size(64.dp)
                    .testTag("voice_mic_fab")
            ) {
                Icon(
                    imageVector = if (orbPhase == OrbVisualPhase.LISTENING) Icons.Filled.NotificationsActive else Icons.Filled.Mic,
                    contentDescription = "Microphone toggle",
                    modifier = Modifier.size(30.dp)
                )
            }
            if (orbPhase == OrbVisualPhase.LISTENING || orbPhase == OrbVisualPhase.SPEAKING) {
                OutlinedButton(
                    onClick = onStopVoice,
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("voice_stop_button")
                ) {
                    Text("Stop")
                }
            }
        }
    }
}
