package com.example.ai

import android.util.Log
import com.example.data.model.AssistantAction
import com.example.data.model.BipPersonality
import com.example.data.model.ChatMessage
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

sealed interface AiTurnDecision {
    data class PureChat(val memorySuggestion: Pair<MemoryCategory, String>?) : AiTurnDecision
    data class ActionRequired(
        val action: AssistantAction,
        val preReplyHint: String
    ) : AiTurnDecision
}

class BipAiEngine {

    private val routingSchema = Schema.obj(
        properties = mapOf(
            "intentType" to Schema.enumeration(
                values = listOf(
                    "CHAT",
                    "DIAL_PHONE",
                    "SEND_SMS",
                    "OPEN_APP",
                    "SET_ALARM",
                    "SET_TIMER",
                    "ADJUST_VOLUME",
                    "OPEN_SETTINGS",
                    "MEDIA_CONTROL",
                    "OPEN_URL",
                    "WEB_SEARCH",
                    "READ_NOTIFICATIONS",
                    "GET_BATTERY",
                    "GET_LOCATION",
                    "GET_WEATHER",
                    "GET_NEWS",
                    "GET_CALENDAR",
                    "CREATE_CALENDAR_EVENT",
                    "SAVE_MEMORY",
                    "CREATE_REMINDER"
                ),
                description = "Use CHAT for general questions, coding, math, translation, summarization, writing, tutoring. Otherwise pick the matching device/assistant action."
            ),
            "target" to Schema.string(description = "Phone number, app name, URL, search query, city, news topic, or event/reminder/memory title.", nullable = true),
            "secondaryText" to Schema.string(description = "SMS body, contact label, volume stream, media command, alarm label, or event description.", nullable = true),
            "numberA" to Schema.integer(description = "Hour (0-23) for alarm, duration in seconds for timer, volume percent (0-100), or calendar offset minutes.", nullable = true),
            "numberB" to Schema.integer(description = "Minute (0-59) for alarm, or calendar event duration minutes.", nullable = true),
            "memoryCategory" to Schema.enumeration(
                values = listOf("PREFERENCE", "ROUTINE", "NOTE", "COMMAND"),
                description = "Category if intentType is SAVE_MEMORY or if user shared a memorable preference."
            ),
            "memoryCandidate" to Schema.string(description = "Short fact worth saving to personal memory if the user revealed a preference or routine during chat.", nullable = true),
            "replyHint" to Schema.string(description = "Brief natural confirmation or response sentence.", nullable = true)
        ),
        optionalProperties = listOf(
            "target", "secondaryText", "numberA", "numberB",
            "memoryCategory", "memoryCandidate", "replyHint"
        )
    )

    private fun buildRouterModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = routingSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are BIP's fast intent router. Classify the user's latest message into CHAT or a device/assistant action. " +
                        "Only select device/assistant actions when the user is clearly asking to perform that phone action, check live weather/news/calendar/battery/location/notifications, set an alarm/timer/reminder, or explicitly remember something."
                )
            }
        )

    private val primaryRouter by lazy {
        buildRouterModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackRouter by lazy {
        buildRouterModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun buildChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    suspend fun classifyIntent(
        userPrompt: String,
        recentMessages: List<ChatMessage>
    ): AiTurnDecision {
        val contextSnippet = recentMessages.takeLast(4).joinToString("\n") {
            "${it.role}: ${it.content.take(180)}"
        }
        val prompt = buildString {
            if (contextSnippet.isNotBlank()) {
                appendLine("Recent context:")
                appendLine(contextSnippet)
                appendLine()
            }
            append("Latest user message: ")
            append(userPrompt)
        }

        val jsonText = runWithFallback(primaryRouter, fallbackRouter) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            return AiTurnDecision.PureChat(null)
        }

        return parseDecision(JSONObject(jsonText))
    }

    fun streamConversationalReply(
        userPrompt: String,
        history: List<ChatMessage>,
        settings: UserSettings,
        memories: List<MemoryItem>,
        deviceToolContext: String? = null
    ): Flow<String> = flow {
        val systemPrompt = buildSystemPrompt(settings, memories)
        val primary = buildChatModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallback = buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        val chatHistory = history.takeLast(14).map { msg ->
            content(if (msg.role == "assistant") "model" else "user") {
                text(msg.content)
            }
        }

        val finalPrompt = if (!deviceToolContext.isNullOrBlank()) {
            "$userPrompt\n\n[LIVE DEVICE / DATA CONTEXT FOR YOUR RESPONSE]:\n$deviceToolContext"
        } else {
            userPrompt
        }

        val fullText = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(finalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("BIP received an empty AI response.")
        }
    }

    suspend fun generateDailyBriefing(
        settings: UserSettings,
        memories: List<MemoryItem>,
        weatherSummary: String,
        calendarCount: Int,
        pendingTasksCount: Int
    ): String {
        val systemPrompt = buildSystemPrompt(settings, memories)
        val primary = buildChatModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallback = buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
        val prompt = """
            Give a crisp 2-sentence daily motivational briefing for ${settings.displayName.ifBlank { "the user" }}.
            Context: Weather is $weatherSummary. Upcoming calendar events: $calendarCount. Open tasks/reminders: $pendingTasksCount.
            Keep it uplifting, futuristic, and practical.
        """.trimIndent()

        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString().trim()
        }
    }

    private fun buildSystemPrompt(settings: UserSettings, memories: List<MemoryItem>): String {
        val personality = BipPersonality.fromRaw(settings.personality)
        val pinnedAndRecent = memories
            .sortedByDescending { it.pinned }
            .take(12)
        return buildString {
            appendLine("You are BIP, a personal AI voice and text assistant for Android.")
            appendLine("Personality: ${personality.displayName}. ${personality.systemPromptDirective}")
            appendLine("Preferred response language: ${settings.preferredLanguage}.")
            if (settings.displayName.isNotBlank()) {
                appendLine("User's name: ${settings.displayName}.")
            }
            if (settings.customInstructions.isNotBlank()) {
                appendLine("User custom instructions: ${settings.customInstructions}")
            }
            if (pinnedAndRecent.isNotEmpty()) {
                appendLine("User-approved personal memories:")
                pinnedAndRecent.forEach { m ->
                    appendLine("- [${m.category}] ${m.content}")
                }
            }
            appendLine("Capabilities: general knowledge, coding, mathematics, translation, summarization, creative writing, tutoring, and Android assistant actions.")
            appendLine("Rules: Be accurate and helpful. Never fabricate live sensor, calendar, notification, or weather values—only cite device/weather/news data provided in [LIVE DEVICE / DATA CONTEXT]. When spoken aloud, keep answers clear and natural.")
        }
    }

    private fun parseDecision(json: JSONObject): AiTurnDecision {
        val intent = json.optString("intentType", "CHAT")
        val target = json.optString("target", "").takeIf { it.isNotBlank() && it != "null" }
        val secondary = json.optString("secondaryText", "").takeIf { it.isNotBlank() && it != "null" }
        val numA = if (json.has("numberA") && !json.isNull("numberA")) json.optInt("numberA") else null
        val numB = if (json.has("numberB") && !json.isNull("numberB")) json.optInt("numberB") else null
        val hint = json.optString("replyHint", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val memCat = MemoryCategory.fromRaw(json.optString("memoryCategory", "NOTE"))
        val memCand = json.optString("memoryCandidate", "").takeIf { it.isNotBlank() && it != "null" }

        val action: AssistantAction? = when (intent) {
            "DIAL_PHONE" -> target?.let { AssistantAction.DialPhone(it, secondary.orEmpty()) }
            "SEND_SMS" -> AssistantAction.SendSms(
                phoneNumber = target.orEmpty(),
                recipientLabel = secondary.orEmpty(),
                messageBody = secondary.orEmpty()
            ).takeIf { !target.isNullOrBlank() || !secondary.isNullOrBlank() }
            "OPEN_APP" -> target?.let { AssistantAction.OpenApp(it) }
            "SET_ALARM" -> AssistantAction.SetAlarm(
                hour = (numA ?: 8).coerceIn(0, 23),
                minute = (numB ?: 0).coerceIn(0, 59),
                label = secondary ?: target.orEmpty()
            )
            "SET_TIMER" -> AssistantAction.SetTimer(
                seconds = (numA ?: 60).coerceIn(1, 86400),
                label = secondary ?: target.orEmpty()
            )
            "ADJUST_VOLUME" -> AssistantAction.AdjustVolume(
                stream = secondary ?: "media",
                direction = target ?: "up",
                percent = numA
            )
            "OPEN_SETTINGS" -> AssistantAction.OpenSettingsPanel(target ?: "general")
            "MEDIA_CONTROL" -> AssistantAction.MediaControl(target ?: secondary ?: "toggle")
            "OPEN_URL" -> target?.let { AssistantAction.OpenUrl(it) }
            "WEB_SEARCH" -> target?.let { AssistantAction.WebSearch(it) }
            "READ_NOTIFICATIONS" -> AssistantAction.ReadNotifications(target)
            "GET_BATTERY" -> AssistantAction.GetBattery
            "GET_LOCATION" -> AssistantAction.GetLocation
            "GET_WEATHER" -> AssistantAction.GetWeather(target)
            "GET_NEWS" -> AssistantAction.GetNews(target)
            "GET_CALENDAR" -> AssistantAction.GetCalendar
            "CREATE_CALENDAR_EVENT" -> target?.let {
                AssistantAction.CreateCalendarEvent(
                    title = it,
                    description = secondary.orEmpty(),
                    startOffsetMinutes = numA ?: 60,
                    durationMinutes = numB ?: 30
                )
            }
            "SAVE_MEMORY" -> (target ?: memCand)?.let {
                AssistantAction.SaveMemory(category = memCat, content = it)
            }
            "CREATE_REMINDER" -> target?.let {
                AssistantAction.CreateReminder(
                    title = it,
                    notes = secondary.orEmpty(),
                    delayMinutes = numA
                )
            }
            else -> null
        }

        return if (action != null) {
            AiTurnDecision.ActionRequired(action, hint)
        } else {
            val suggestion = memCand?.let { memCat to it }
            AiTurnDecision.PureChat(suggestion)
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    companion object {
        private const val TAG = "BipAiEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
