package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MemoryCategory
import com.example.data.model.UiState
import com.example.data.remote.NewsHeadline
import com.example.data.remote.WeatherReport
import com.example.ui.PendingActionPrompt
import com.example.ui.TypingFootstepsState
import com.example.ui.components.ActionConfirmationCard
import com.example.ui.components.AnimatedFootstepsTrail
import com.example.ui.components.BipTypingFootstepsIndicator
import com.example.ui.components.BlinkingTypingCursor
import com.example.ui.components.MemorySuggestionBanner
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
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun TextChatScreen(
    messagesState: UiState<List<ChatMessage>>,
    streamingReply: String,
    isThinking: Boolean,
    typingFootsteps: TypingFootstepsState,
    pendingAction: PendingActionPrompt?,
    suggestedMemory: Pair<MemoryCategory, String>?,
    activeWeather: WeatherReport?,
    activeNews: List<NewsHeadline>,
    aiError: String?,
    onSendPrompt: (String) -> Unit,
    onMicClick: () -> Unit,
    onSpeakText: (String) -> Unit,
    onNewChat: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onAcceptMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(messages.size, streamingReply, isThinking, typingFootsteps.currentStep) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, DeepSpace, ObsidianBlack)))
            .imePadding()
    ) {
        val isDesktopWide = maxWidth >= 900.dp

        Row(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1.7f)
                    .fillMaxHeight()
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column {
                        Text("BIP Chat", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text(
                            text = if (isThinking) "Generating response..." else "Context-aware AI assistant",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isThinking) ElectricBlue else TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = onNewChat,
                        border = BorderStroke(1.dp, BorderHairline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_chat_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Chat")
                    }
                }

                // Messages area
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                ) {
            if (messages.isEmpty() && streamingReply.isBlank() && !isThinking) {
                item {
                    EmptyChatWelcome(onPickPrompt = { onSendPrompt(it) })
                }
            }

            items(messages, key = { it.id.ifBlank { it.hashCode() } }) { msg ->
                ChatMessageBubble(
                    message = msg,
                    onSpeak = { onSpeakText(msg.content) }
                )
            }

            if (activeWeather != null) {
                item(key = "live_weather_card") {
                    LiveWeatherCard(activeWeather)
                }
            }

            if (activeNews.isNotEmpty()) {
                item(key = "live_news_card") {
                    LiveNewsDigestCard(activeNews)
                }
            }

            if (streamingReply.isNotBlank()) {
                item(key = "streaming_bubble") {
                    ChatMessageBubble(
                        message = ChatMessage(role = "assistant", content = streamingReply),
                        isActivelyTyping = true,
                        onSpeak = {}
                    )
                }
            }

            if (isThinking || typingFootsteps.active) {
                item(key = "thinking_footsteps_indicator") {
                    BipTypingFootstepsIndicator(
                        footsteps = if (typingFootsteps.active) {
                            typingFootsteps
                        } else {
                            TypingFootstepsState(
                                active = true,
                                currentStep = if (streamingReply.isNotBlank()) "Typing response..." else "BIP is thinking...",
                                isTypingChars = streamingReply.isNotBlank()
                            )
                        }
                    )
                }
            }

            if (pendingAction != null) {
                item(key = "pending_action_card") {
                    ActionConfirmationCard(
                        pending = pendingAction,
                        onConfirm = onConfirmAction,
                        onCancel = onCancelAction
                    )
                }
            }

            if (suggestedMemory != null) {
                item(key = "suggested_memory_banner") {
                    MemorySuggestionBanner(
                        suggestion = suggestedMemory,
                        onAccept = onAcceptMemory,
                        onDismiss = onDismissMemory
                    )
                }
            }

            if (aiError != null) {
                item(key = "chat_error_banner") {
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
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = CoralError)
                            }
                        }
                    }
                }
            }
        }

        // Input Composer
        Surface(
            color = MidnightSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_mic_button")
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "Voice input", tint = ElectricBlue)
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Ask BIP anything...", color = TextMuted) },
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (draft.isNotBlank() && !isThinking) {
                            onSendPrompt(draft)
                            draft = ""
                        }
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = BorderHairline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { evt ->
                            if (evt.type == KeyEventType.KeyDown && evt.key == Key.Enter && !evt.isShiftPressed) {
                                if (draft.isNotBlank() && !isThinking) {
                                    onSendPrompt(draft)
                                    draft = ""
                                }
                                true
                            } else false
                        }
                        .testTag("chat_input_field")
                )

                FilledIconButton(
                    onClick = {
                        if (draft.isNotBlank() && !isThinking) {
                            onSendPrompt(draft)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank() && !isThinking,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = ElectricBlue,
                        contentColor = ObsidianBlack,
                        disabledContainerColor = MidnightElevated
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
                }
            }
        }
            }

            if (isDesktopWide) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MidnightSurface.copy(alpha = 0.55f))
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    Text(
                        text = "DESKTOP WORKSPACE",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricBlue
                    )
                    if (activeWeather != null) {
                        LiveWeatherCard(activeWeather)
                    }
                    if (activeNews.isNotEmpty()) {
                        LiveNewsDigestCard(activeNews)
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
                        border = BorderStroke(1.dp, BorderHairline),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text("Keyboard Shortcuts", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("• Enter: Send chat prompt", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("• Shift + Enter: New line", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("• Ctrl + M: Toggle voice orb", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("• Ctrl + N: Start new chat", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("• Esc: Stop voice output", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatWelcome(onPickPrompt: (String) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = ElectricBlue,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = "Ask me anything or give a phone command",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )
        Text(
            text = "Try coding help, math derivations, translations, live weather & news, or device controls.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        val starters = listOf(
            "Summarize quantum entanglement simply",
            "Write a Kotlin coroutine retry helper",
            "Translate 'Where is the train station?' to Japanese",
            "Set an alarm for 7:30 AM labeled Workout",
            "Remember that I prefer concise bullet summaries"
        )
        starters.forEachIndexed { idx, s ->
            AssistChip(
                onClick = { onPickPrompt(s) },
                label = { Text(s) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MidnightSurface,
                    labelColor = TextPrimary
                ),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.testTag("empty_chat_prompt_$idx")
            )
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isActivelyTyping: Boolean = false,
    onSpeak: () -> Unit
) {
    val isUser = message.role == "user"
    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) PlasmaPurple.copy(alpha = 0.28f) else MidnightSurface
            ),
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> PlasmaPurple.copy(alpha = 0.65f)
                    isActivelyTyping -> ElectricBlue.copy(alpha = 0.75f)
                    else -> BorderHairline
                }
            ),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!message.actionSummary.isNullOrBlank()) {
                    Surface(
                        color = ElectricBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "${message.actionStatus ?: "ACTION"} · ${message.actionSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                if (isActivelyTyping) {
                    Spacer(modifier = Modifier.height(10.dp))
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
                            text = "Typing here...",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue
                        )
                        BlinkingTypingCursor()
                    }
                } else if (!isUser && message.content.isNotBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Read aloud",
                                tint = NeonLavender,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveWeatherCard(weather: WeatherReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(Icons.Filled.WbSunny, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(weather.locationLabel, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    "${weather.condition} · Feels like ${weather.feelsLikeC.toInt()}°C · Wind ${weather.windKmh.toInt()} km/h",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Text(
                text = "${weather.temperatureC.toInt()}°C",
                style = MaterialTheme.typography.headlineMedium,
                color = ElectricBlue
            )
        }
    }
}

@Composable
private fun LiveNewsDigestCard(headlines: List<NewsHeadline>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
        border = BorderStroke(1.dp, PlasmaPurple.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Newspaper, contentDescription = null, tint = NeonLavender, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("LIVE HEADLINES", style = MaterialTheme.typography.labelMedium, color = NeonLavender)
            }
            headlines.take(4).forEach { item ->
                Text(
                    text = "• ${item.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
fun ConversationHistoryScreen(
    conversationsState: UiState<List<Conversation>>,
    activeConversationId: String?,
    onSelectConversation: (String) -> Unit,
    onNewConversation: () -> Unit,
    onDeleteConversation: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var search by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, DeepSpace, ObsidianBlack)))
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
        ) {
            Column {
                Text("History", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text("Synced conversations", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_all_history_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear all history", tint = CoralError)
                }
                Button(
                    onClick = onNewConversation,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("history_new_chat_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search past conversations...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricBlue,
                unfocusedBorderColor = BorderHairline,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .testTag("history_search_field")
        )

        Spacer(modifier = Modifier.height(12.dp))

        when (conversationsState) {
            UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricBlue)
                }
            }
            is UiState.Error -> {
                Text(conversationsState.message, color = CoralError, style = MaterialTheme.typography.bodyMedium)
            }
            is UiState.Success -> {
                val filtered = conversationsState.data.filter {
                    search.isBlank() ||
                        it.title.contains(search, ignoreCase = true) ||
                        it.preview.contains(search, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = TextMuted, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("No conversations yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Start talking or chatting with BIP to build your history.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxWidth()
                    ) {
                        items(filtered, key = { it.id }) { conv ->
                            val isActive = conv.id == activeConversationId
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isActive) MidnightElevated else MidnightSurface
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) ElectricBlue.copy(alpha = 0.7f) else BorderHairline
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectConversation(conv.id) }
                                    .testTag("history_item_${conv.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Surface(
                                        color = ElectricBlue.copy(alpha = 0.14f),
                                        shape = CircleShape
                                    ) {
                                        Icon(
                                            Icons.Filled.History,
                                            contentDescription = null,
                                            tint = ElectricBlue,
                                            modifier = Modifier.padding(9.dp).size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = conv.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (conv.preview.isNotBlank()) {
                                            Text(
                                                text = conv.preview,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val stamp = (conv.updatedAt ?: conv.createdAt)?.toDate()
                                        Text(
                                            text = "${conv.messageCount} msgs · ${stamp?.let { dateFmt.format(it) } ?: "Just now"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldSuccess
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteConversation(conv.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete conversation", tint = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Delete all conversation history?") },
            text = { Text("This permanently deletes all synced conversation threads from your account.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    onClearAll()
                }) {
                    Text("Delete All", color = CoralError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
