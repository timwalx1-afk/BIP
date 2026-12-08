package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiTurnDecision
import com.example.ai.BipAiEngine
import com.example.data.model.ActionStatus
import com.example.data.model.AssistantAction
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MemorySource
import com.example.data.model.TaskReminder
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.model.WakeWordMode
import com.example.data.remote.LiveFeedsClient
import com.example.data.remote.NewsHeadline
import com.example.data.remote.WeatherReport
import com.example.data.repository.BipRepository
import com.example.device.AndroidDeviceBridge
import com.example.device.BatteryTelemetry
import com.example.device.PermissionStatusSnapshot
import com.example.service.BipReminderReceiver
import com.example.service.BipWakeWordService
import com.example.service.CapturedNotification
import com.example.service.NotificationBridge
import com.example.service.WakeServiceBridge
import com.example.voice.BipVoiceEngine
import com.example.voice.BipVoiceOption
import com.example.voice.VoiceEvent
import com.example.voice.VoiceSessionState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OrbVisualPhase {
    IDLE,
    WAKE_STANDBY,
    LISTENING,
    THINKING,
    SPEAKING,
    AWAITING_CONFIRMATION,
    ERROR
}

data class PendingActionPrompt(
    val conversationId: String,
    val messageId: String,
    val action: AssistantAction
)

data class DailyBriefState(
    val weather: WeatherReport? = null,
    val battery: BatteryTelemetry? = null,
    val calendarCount: Int = 0,
    val motivation: String = "",
    val isLoading: Boolean = false
)

data class TypingFootstepsState(
    val active: Boolean = false,
    val currentStep: String = "",
    val trail: List<String> = emptyList(),
    val isTypingChars: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class BipAssistantViewModel(
    private val repository: BipRepository,
    private val currentUserId: String,
    private val currentUserDisplayName: String,
    private val aiEngine: BipAiEngine,
    private val liveFeeds: LiveFeedsClient,
    private val deviceBridge: AndroidDeviceBridge,
    private val voiceEngine: BipVoiceEngine,
    private val appContext: Context
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _typingFootsteps = MutableStateFlow(TypingFootstepsState())
    val typingFootsteps: StateFlow<TypingFootstepsState> = _typingFootsteps.asStateFlow()

    private val _pendingAction = MutableStateFlow<PendingActionPrompt?>(null)
    val pendingAction: StateFlow<PendingActionPrompt?> = _pendingAction.asStateFlow()

    private val _suggestedMemory = MutableStateFlow<Pair<MemoryCategory, String>?>(null)
    val suggestedMemory: StateFlow<Pair<MemoryCategory, String>?> = _suggestedMemory.asStateFlow()

    private val _activeWeather = MutableStateFlow<WeatherReport?>(null)
    val activeWeather: StateFlow<WeatherReport?> = _activeWeather.asStateFlow()

    private val _activeNews = MutableStateFlow<List<NewsHeadline>>(emptyList())
    val activeNews: StateFlow<List<NewsHeadline>> = _activeNews.asStateFlow()

    private val _dailyBrief = MutableStateFlow(DailyBriefState())
    val dailyBrief: StateFlow<DailyBriefState> = _dailyBrief.asStateFlow()

    private val _permissions = MutableStateFlow(deviceBridge.getPermissionSnapshot())
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

    val voiceState: StateFlow<VoiceSessionState> = voiceEngine.state
    val availableVoices: StateFlow<List<BipVoiceOption>> = voiceEngine.availableVoices
    val wakeServiceRunning: StateFlow<Boolean> = WakeServiceBridge.isRunning
    val liveNotifications: StateFlow<List<CapturedNotification>> = NotificationBridge.notifications

    val settingsState: StateFlow<UiState<UserSettings>> = repository.observeSettings(currentUserId)
        .map<UserSettings?, UiState<UserSettings>> { loaded ->
            val resolved = loaded ?: UserSettings(
                id = "settings",
                userId = currentUserId,
                displayName = currentUserDisplayName.take(80)
            )
            applyVoiceAndWakeConfig(resolved)
            UiState.Success(resolved)
        }
        .catch { error ->
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load settings")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { list ->
                if (_activeConversationId.value == null && list.isNotEmpty()) {
                    _activeConversationId.value = list.first().id
                }
                UiState.Success(list)
            }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load conversations")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, convId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load messages")))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId)
            .map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load memories")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val tasksState: StateFlow<UiState<List<TaskReminder>>> =
        repository.observeTasks(currentUserId)
            .map<List<TaskReminder>, UiState<List<TaskReminder>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load reminders")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val orbPhase: StateFlow<OrbVisualPhase> = combine(
        voiceState,
        _isThinking,
        _pendingAction,
        _aiError
    ) { vState, thinking, pending, err ->
        when {
            thinking -> OrbVisualPhase.THINKING
            vState is VoiceSessionState.Listening -> OrbVisualPhase.LISTENING
            vState is VoiceSessionState.Speaking -> OrbVisualPhase.SPEAKING
            pending != null -> OrbVisualPhase.AWAITING_CONFIRMATION
            err != null || vState is VoiceSessionState.Error -> OrbVisualPhase.ERROR
            vState is VoiceSessionState.WakeStandby -> OrbVisualPhase.WAKE_STANDBY
            else -> OrbVisualPhase.IDLE
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = OrbVisualPhase.IDLE
    )

    private var voiceModeSpeakBack: Boolean = true

    init {
        viewModelScope.launch {
            repository.ensureDefaultSettings(currentUserDisplayName)
        }
        viewModelScope.launch {
            voiceEngine.events.collect { event ->
                when (event) {
                    is VoiceEvent.FinalTranscript -> {
                        sendPrompt(event.text, speakResponse = true)
                    }
                    is VoiceEvent.WakeWordTriggered -> {
                        _statusBanner.value = "Listening for your command..."
                    }
                }
            }
        }
        viewModelScope.launch {
            WakeServiceBridge.wakeDetections.collect { trailing ->
                if (trailing.isNotBlank()) {
                    sendPrompt(trailing, speakResponse = true)
                } else {
                    voiceEngine.startActiveListening()
                }
            }
        }
        refreshDailyBrief()
    }

    fun refreshPermissions() {
        _permissions.value = deviceBridge.getPermissionSnapshot()
    }

    fun refreshDailyBrief() {
        viewModelScope.launch {
            _dailyBrief.value = _dailyBrief.value.copy(
                isLoading = true,
                battery = deviceBridge.getBatteryTelemetry()
            )
            val loc = if (deviceBridge.getPermissionSnapshot().location) {
                deviceBridge.getCurrentLocation().getOrNull()
            } else null
            val weather = liveFeeds.fetchWeather(
                cityQuery = null,
                fallbackLat = loc?.latitude,
                fallbackLon = loc?.longitude,
                fallbackLabel = loc?.label
            ).getOrNull()
            val calCount = deviceBridge.getUpcomingCalendarEvents().getOrNull()?.size ?: 0
            val settings = (settingsState.value as? UiState.Success)?.data
                ?: UserSettings(userId = currentUserId, displayName = currentUserDisplayName)
            val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
            val tasksCount = (tasksState.value as? UiState.Success)?.data?.count { !it.completed } ?: 0

            val weatherText = weather?.let {
                "${it.temperatureC.toInt()}°C, ${it.condition} in ${it.locationLabel}"
            } ?: "unavailable right now"

            val motivation = try {
                aiEngine.generateDailyBriefing(
                    settings = settings,
                    memories = memories,
                    weatherSummary = weatherText,
                    calendarCount = calCount,
                    pendingTasksCount = tasksCount
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Systems online and ready. Ask me to plan your day, check live weather, or help with any task."
            }

            _dailyBrief.value = DailyBriefState(
                weather = weather,
                battery = deviceBridge.getBatteryTelemetry(),
                calendarCount = calCount,
                motivation = motivation,
                isLoading = false
            )
            if (weather != null) _activeWeather.value = weather
        }
    }

    fun onOrbTap() {
        _aiError.value = null
        when (voiceState.value) {
            is VoiceSessionState.Speaking -> voiceEngine.interruptAndListen()
            is VoiceSessionState.Listening -> voiceEngine.stopListening()
            else -> {
                if (deviceBridge.getPermissionSnapshot().microphone) {
                    voiceEngine.startActiveListening()
                } else {
                    _aiError.value = "Grant Microphone permission in Setup to talk with BIP."
                }
            }
        }
    }

    fun startVoiceListening() {
        _aiError.value = null
        voiceEngine.startActiveListening()
    }

    fun interruptSpeech() {
        voiceEngine.interruptAndListen()
    }

    fun stopAllVoice() {
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
    }

    fun handleExternalWakeTrigger(command: String?) {
        if (!command.isNullOrBlank()) {
            sendPrompt(command, speakResponse = true)
        } else {
            voiceEngine.startActiveListening()
        }
    }

    fun selectConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        _pendingAction.value = null
        _aiError.value = null
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _pendingAction.value = null
        _streamingReply.value = ""
        _aiError.value = null
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId).onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to delete conversation."
            }
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllConversations()
                .onSuccess {
                    _activeConversationId.value = null
                    _statusBanner.value = "All conversation history cleared."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to clear history."
                }
        }
    }

    fun dismissError() {
        _aiError.value = null
        _statusBanner.value = null
    }

    private fun advanceFootstep(nextStep: String, isTypingChars: Boolean = false) {
        val current = _typingFootsteps.value
        val updatedTrail = if (current.currentStep.isNotBlank() && current.currentStep != nextStep) {
            (current.trail + current.currentStep).takeLast(4)
        } else {
            current.trail
        }
        _typingFootsteps.value = TypingFootstepsState(
            active = true,
            currentStep = nextStep,
            trail = updatedTrail,
            isTypingChars = isTypingChars
        )
    }

    private fun clearFootsteps() {
        _typingFootsteps.value = TypingFootstepsState()
    }

    fun sendPrompt(rawText: String, speakResponse: Boolean) {
        val text = rawText.trim()
        if (text.isBlank() || _isThinking.value) return
        voiceModeSpeakBack = speakResponse
        _aiError.value = null
        _suggestedMemory.value = null
        _pendingAction.value = null

        viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = ""
            _typingFootsteps.value = TypingFootstepsState(
                active = true,
                currentStep = "Understanding intent..."
            )
            try {
                val settings = (settingsState.value as? UiState.Success)?.data
                    ?: UserSettings(userId = currentUserId, displayName = currentUserDisplayName)
                val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
                val existingHistory = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
                val isFirstTurn = _activeConversationId.value == null || existingHistory.isEmpty()

                val convId = _activeConversationId.value ?: repository.createConversation(
                    title = text.take(56),
                    languageCode = settings.preferredLanguage
                ).getOrThrow().also { _activeConversationId.value = it }

                repository.appendMessage(
                    conversationId = convId,
                    role = "user",
                    content = text,
                    languageCode = settings.preferredLanguage,
                    updateTitleIfFirst = isFirstTurn
                ).getOrThrow()

                val decision = aiEngine.classifyIntent(text, existingHistory)

                when (decision) {
                    is AiTurnDecision.PureChat -> {
                        advanceFootstep("Loading memory & context...")
                        val fullReply = StringBuilder()
                        var startedTyping = false
                        aiEngine.streamConversationalReply(
                            userPrompt = text,
                            history = existingHistory,
                            settings = settings,
                            memories = memories
                        ).collect { accumulated ->
                            if (!startedTyping && accumulated.isNotBlank()) {
                                startedTyping = true
                                advanceFootstep("Typing response...", isTypingChars = true)
                            }
                            fullReply.setLength(0)
                            fullReply.append(accumulated)
                            _streamingReply.value = accumulated
                        }
                        val replyText = fullReply.toString().trim()
                        repository.appendMessage(
                            conversationId = convId,
                            role = "assistant",
                            content = replyText,
                            languageCode = settings.preferredLanguage
                        )
                        _streamingReply.value = ""
                        _suggestedMemory.value = decision.memorySuggestion
                        if (speakResponse) {
                            voiceEngine.speak(replyText)
                        }
                    }

                    is AiTurnDecision.ActionRequired -> {
                        handleActionDecision(
                            action = decision.action,
                            preHint = decision.preReplyHint,
                            userPrompt = text,
                            convId = convId,
                            history = existingHistory,
                            settings = settings,
                            memories = memories,
                            speakResponse = speakResponse
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "BIP turn failed", e)
                _streamingReply.value = ""
                _aiError.value = e.localizedMessage ?: "BIP encountered an unexpected error."
            } finally {
                _isThinking.value = false
                clearFootsteps()
            }
        }
    }

    private suspend fun handleActionDecision(
        action: AssistantAction,
        preHint: String,
        userPrompt: String,
        convId: String,
        history: List<ChatMessage>,
        settings: UserSettings,
        memories: List<MemoryItem>,
        speakResponse: Boolean
    ) {
        if (action.requiresConfirmation) {
            val promptCopy = preHint.ifBlank {
                "Please confirm if you'd like me to proceed: ${action.summary}"
            }
            val msgId = repository.appendMessage(
                conversationId = convId,
                role = "assistant",
                content = promptCopy,
                languageCode = settings.preferredLanguage,
                actionType = action.actionTypeKey,
                actionSummary = action.summary,
                actionStatus = ActionStatus.PENDING
            ).getOrDefault("")
            _pendingAction.value = PendingActionPrompt(convId, msgId, action)
            if (speakResponse) voiceEngine.speak(promptCopy)
            return
        }

        // Non-sensitive or live-data read actions
        when (action) {
            is AssistantAction.GetWeather -> {
                advanceFootstep("Checking live weather...")
                val loc = if (action.cityQuery.isNullOrBlank() && deviceBridge.getPermissionSnapshot().location) {
                    deviceBridge.getCurrentLocation().getOrNull()
                } else null
                val result = liveFeeds.fetchWeather(
                    cityQuery = action.cityQuery,
                    fallbackLat = loc?.latitude,
                    fallbackLon = loc?.longitude,
                    fallbackLabel = loc?.label
                )
                val toolCtx = result.fold(
                    onSuccess = { w ->
                        _activeWeather.value = w
                        "Location: ${w.locationLabel}, Temp: ${w.temperatureC}°C (feels like ${w.feelsLikeC}°C), Condition: ${w.condition}, Humidity: ${w.humidityPercent}%, Wind: ${w.windKmh} km/h, High/Low: ${w.highC ?: "--"}/${w.lowC ?: "--"}°C"
                    },
                    onFailure = { err -> "Weather lookup error: ${err.localizedMessage}" }
                )
                streamAndPersistToolReply(
                    userPrompt, convId, history, settings, memories,
                    toolCtx, action, ActionStatus.EXECUTED, speakResponse
                )
            }

            is AssistantAction.GetNews -> {
                advanceFootstep("Fetching live headlines...")
                val result = liveFeeds.fetchLiveNews(action.topic)
                val toolCtx = result.fold(
                    onSuccess = { list ->
                        _activeNews.value = list
                        list.mapIndexed { idx, n -> "${idx + 1}. ${n.title} (${n.source})" }
                            .joinToString("\n")
                    },
                    onFailure = { err -> "News fetch error: ${err.localizedMessage}" }
                )
                streamAndPersistToolReply(
                    userPrompt, convId, history, settings, memories,
                    toolCtx, action, ActionStatus.EXECUTED, speakResponse
                )
            }

            is AssistantAction.GetBattery -> {
                advanceFootstep("Reading battery telemetry...")
                val bat = deviceBridge.getBatteryTelemetry()
                val ctx = "Battery level: ${bat.levelPercent}%, Charging: ${bat.isCharging} via ${bat.source}, Temp: ${bat.temperatureC}°C"
                streamAndPersistToolReply(
                    userPrompt, convId, history, settings, memories,
                    ctx, action, ActionStatus.EXECUTED, speakResponse
                )
            }

            is AssistantAction.GetLocation -> {
                advanceFootstep("Locating device...")
                val res = deviceBridge.getCurrentLocation()
                val ctx = res.fold(
                    onSuccess = { l -> "Current device location: ${l.label} (lat ${l.latitude}, lon ${l.longitude})" },
                    onFailure = { err -> "Location error: ${err.localizedMessage}. Instruct user to grant Location permission in Setup if denied." }
                )
                val status = if (res.isSuccess) ActionStatus.EXECUTED else ActionStatus.FAILED
                streamAndPersistToolReply(
                    userPrompt, convId, history, settings, memories,
                    ctx, action, status, speakResponse
                )
            }

            is AssistantAction.GetCalendar -> {
                advanceFootstep("Checking device calendar...")
                val res = deviceBridge.getUpcomingCalendarEvents()
                val fmt = SimpleDateFormat("EEE MMM d, h:mm a", Locale.getDefault())
                val ctx = res.fold(
                    onSuccess = { events ->
                        if (events.isEmpty()) "No upcoming calendar events in the next 7 days."
                        else events.joinToString("\n") { ev ->
                            "- ${ev.title} at ${fmt.format(Date(ev.startMillis))}" +
                                if (ev.location.isNotBlank()) " (${ev.location})" else ""
                        }
                    },
                    onFailure = { err -> "Calendar error: ${err.localizedMessage}. Ask user to grant Calendar permission in Setup." }
                )
                val status = if (res.isSuccess) ActionStatus.EXECUTED else ActionStatus.FAILED
                streamAndPersistToolReply(
                    userPrompt, convId, history, settings, memories,
                    ctx, action, status, speakResponse
                )
            }

            is AssistantAction.ReadNotifications -> {
                advanceFootstep("Reading recent notifications...")
                val ctx = if (!deviceBridge.getPermissionSnapshot().notificationListener) {
                    "Notification Access is not granted yet. Explain clearly that the user can enable BIP Notification Reader in Permissions & Setup."
                } else {
                    val items = liveNotifications.value.filter {
                        action.filterApp.isNullOrBlank() ||
                            it.appName.contains(action.filterApp, ignoreCase = true)
                    }
                    if (items.isEmpty()) {
                        "No active notifications right now."
                    } else {
                        items.take(6).joinToString("\n") {
                            "- [${it.appName}] ${it.title}: ${it.text}"
                        }
                    }
                }
                val status = if (deviceBridge.getPermissionSnapshot().notificationListener) {
                    ActionStatus.EXECUTED
                } else ActionStatus.FAILED
                streamAndPersistToolReply(
                    userPrompt, convId, history, settings, memories,
                    ctx, action, status, speakResponse
                )
            }

            is AssistantAction.CreateReminder -> {
                advanceFootstep("Scheduling reminder...")
                val dueMs = action.delayMinutes?.let {
                    System.currentTimeMillis() + it.coerceAtLeast(1) * 60_000L
                }
                val alarmId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt().coerceAtLeast(1)
                val saveRes = repository.addTask(
                    title = action.title,
                    notes = action.notes,
                    dueEpochMs = dueMs,
                    alarmId = alarmId.toLong()
                )
                if (saveRes.isSuccess && dueMs != null) {
                    BipReminderReceiver.scheduleReminder(
                        appContext, alarmId, dueMs, action.title, action.notes
                    )
                }
                val reply = if (saveRes.isSuccess) {
                    preHint.ifBlank { "Saved reminder: \"${action.title}\"." }
                } else {
                    "Couldn't save reminder: ${saveRes.exceptionOrNull()?.localizedMessage ?: "unknown error"}"
                }
                repository.appendMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = reply,
                    languageCode = settings.preferredLanguage,
                    actionType = action.actionTypeKey,
                    actionSummary = action.summary,
                    actionStatus = if (saveRes.isSuccess) ActionStatus.EXECUTED else ActionStatus.FAILED
                )
                if (speakResponse) voiceEngine.speak(reply)
            }

            else -> {
                advanceFootstep("Running ${action.summary}...")
                val execRes = deviceBridge.executeAction(action)
                val reply = execRes.fold(
                    onSuccess = { msg -> preHint.ifBlank { msg } },
                    onFailure = { err -> "Unable to complete ${action.summary}: ${err.localizedMessage}" }
                )
                repository.appendMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = reply,
                    languageCode = settings.preferredLanguage,
                    actionType = action.actionTypeKey,
                    actionSummary = action.summary,
                    actionStatus = if (execRes.isSuccess) ActionStatus.EXECUTED else ActionStatus.FAILED
                )
                if (speakResponse) voiceEngine.speak(reply)
            }
        }
    }

    private suspend fun streamAndPersistToolReply(
        userPrompt: String,
        convId: String,
        history: List<ChatMessage>,
        settings: UserSettings,
        memories: List<MemoryItem>,
        toolContext: String,
        action: AssistantAction,
        status: ActionStatus,
        speakResponse: Boolean
    ) {
        val full = StringBuilder()
        var startedTyping = false
        aiEngine.streamConversationalReply(
            userPrompt = userPrompt,
            history = history,
            settings = settings,
            memories = memories,
            deviceToolContext = toolContext
        ).collect { acc ->
            if (!startedTyping && acc.isNotBlank()) {
                startedTyping = true
                advanceFootstep("Typing response...", isTypingChars = true)
            }
            full.setLength(0)
            full.append(acc)
            _streamingReply.value = acc
        }
        val finalReply = full.toString().trim()
        repository.appendMessage(
            conversationId = convId,
            role = "assistant",
            content = finalReply,
            languageCode = settings.preferredLanguage,
            actionType = action.actionTypeKey,
            actionSummary = action.summary,
            actionStatus = status
        )
        _streamingReply.value = ""
        if (speakResponse) voiceEngine.speak(finalReply)
    }

    fun confirmPendingAction() {
        val pending = _pendingAction.value ?: return
        _pendingAction.value = null
        viewModelScope.launch {
            val resultMsg: Result<String> = when (val act = pending.action) {
                is AssistantAction.SaveMemory -> {
                    val res = repository.addMemory(
                        category = act.category,
                        content = act.content,
                        pinned = false,
                        source = if (voiceModeSpeakBack) MemorySource.VOICE else MemorySource.TEXT
                    )
                    res.map { "Saved to personal memory: \"${act.content}\"." }
                }
                is AssistantAction.CreateCalendarEvent -> {
                    deviceBridge.insertCalendarEvent(
                        title = act.title,
                        description = act.description,
                        startOffsetMinutes = act.startOffsetMinutes,
                        durationMinutes = act.durationMinutes
                    )
                }
                else -> deviceBridge.executeAction(act)
            }

            val finalStatus = if (resultMsg.isSuccess) ActionStatus.EXECUTED else ActionStatus.FAILED
            val feedback = resultMsg.getOrElse { it.localizedMessage ?: "Action failed." }
            if (pending.messageId.isNotBlank()) {
                repository.updateMessageActionStatus(
                    conversationId = pending.conversationId,
                    messageId = pending.messageId,
                    status = finalStatus,
                    summaryOverride = feedback
                )
            }
            _statusBanner.value = feedback
            if (voiceModeSpeakBack) voiceEngine.speak(feedback)
        }
    }

    fun cancelPendingAction() {
        val pending = _pendingAction.value ?: return
        _pendingAction.value = null
        viewModelScope.launch {
            if (pending.messageId.isNotBlank()) {
                repository.updateMessageActionStatus(
                    conversationId = pending.conversationId,
                    messageId = pending.messageId,
                    status = ActionStatus.CANCELLED,
                    summaryOverride = "Cancelled by user"
                )
            }
            _statusBanner.value = "Action cancelled."
        }
    }

    fun acceptSuggestedMemory() {
        val suggestion = _suggestedMemory.value ?: return
        _suggestedMemory.value = null
        viewModelScope.launch {
            repository.addMemory(
                category = suggestion.first,
                content = suggestion.second,
                pinned = false,
                source = MemorySource.VOICE
            ).onSuccess {
                _statusBanner.value = "Saved to BIP Memory."
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to save memory."
            }
        }
    }

    fun dismissSuggestedMemory() {
        _suggestedMemory.value = null
    }

    fun addManualMemory(category: MemoryCategory, content: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.addMemory(category, content, pinned, MemorySource.MANUAL)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun updateMemory(memory: MemoryItem, newCategory: MemoryCategory, newContent: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.updateMemory(memory.id, newCategory, newContent, pinned)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(memoryId)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addTaskReminder(title: String, notes: String, delayMinutes: Int?) {
        viewModelScope.launch {
            val dueMs = delayMinutes?.let { System.currentTimeMillis() + it * 60_000L }
            val alarmId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt().coerceAtLeast(1)
            repository.addTask(title, notes, dueMs, alarmId.toLong())
                .onSuccess {
                    if (dueMs != null) {
                        BipReminderReceiver.scheduleReminder(appContext, alarmId, dueMs, title, notes)
                    }
                    _statusBanner.value = "Reminder added."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleTask(task: TaskReminder) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(task.id, !task.completed)
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
        }
    }

    fun updateSettings(updated: UserSettings) {
        viewModelScope.launch {
            applyVoiceAndWakeConfig(updated)
            repository.updateSettings(updated)
                .onSuccess { _statusBanner.value = "Settings updated." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save settings." }
        }
    }

    private fun applyVoiceAndWakeConfig(settings: UserSettings) {
        voiceEngine.applyTtsConfig(
            languageTag = settings.preferredLanguage,
            voiceName = settings.selectedVoiceName,
            rate = settings.speechRate.toFloat(),
            pitch = settings.speechPitch.toFloat()
        )
        val hasMic = deviceBridge.getPermissionSnapshot().microphone
        when (settings.wakeWordEnum()) {
            WakeWordMode.OFF -> {
                voiceEngine.setInAppWakeWordEnabled(false)
                BipWakeWordService.stop(appContext)
            }
            WakeWordMode.IN_APP -> {
                BipWakeWordService.stop(appContext)
                voiceEngine.setInAppWakeWordEnabled(hasMic)
            }
            WakeWordMode.BACKGROUND_FGS -> {
                voiceEngine.setInAppWakeWordEnabled(hasMic)
                if (hasMic) {
                    BipWakeWordService.start(appContext, settings.preferredLanguage)
                }
            }
        }
    }

    fun previewVoice(settings: UserSettings) {
        voiceEngine.applyTtsConfig(
            languageTag = settings.preferredLanguage,
            voiceName = settings.selectedVoiceName,
            rate = settings.speechRate.toFloat(),
            pitch = settings.speechPitch.toFloat()
        )
        voiceEngine.speak("Hello, I'm BIP. Ready whenever you need me.")
    }

    fun speakText(text: String) {
        if (text.isNotBlank()) {
            voiceEngine.speak(text)
        }
    }

    override fun onCleared() {
        voiceEngine.destroy()
        super.onCleared()
    }

    private fun unwrapFirestoreMessage(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) {
            throw error
        }
        return (firestoreError ?: error).message ?: fallback
    }

    companion object {
        private const val TAG = "BipAssistantVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
