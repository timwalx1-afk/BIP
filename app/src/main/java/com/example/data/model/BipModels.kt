package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class BipPersonality(
    val displayName: String,
    val tagline: String,
    val systemPromptDirective: String
) {
    CONFIDENT_WARM(
        displayName = "Confident & Warm",
        tagline = "Calm, articulate, supportive, and decisive",
        systemPromptDirective = "Speak with a confident, warm, encouraging, and intelligent tone."
    ),
    CONCISE_TECH(
        displayName = "Concise & Technical",
        tagline = "Direct, crisp, engineering-focused answers",
        systemPromptDirective = "Be ultra-concise, precise, structured, and technical."
    ),
    FRIENDLY_PLAYFUL(
        displayName = "Friendly & Upbeat",
        tagline = "Conversational, bright, and energetic",
        systemPromptDirective = "Be friendly, upbeat, conversational, and motivating."
    ),
    ACADEMIC_TUTOR(
        displayName = "Patient Tutor",
        tagline = "Step-by-step explanations and Socratic clarity",
        systemPromptDirective = "Explain concepts step by step like a patient, encouraging tutor."
    );

    companion object {
        fun fromRaw(raw: String?): BipPersonality =
            entries.firstOrNull { it.name == raw } ?: CONFIDENT_WARM
    }
}

enum class WakeWordMode(val label: String, val description: String) {
    OFF("Manual Only", "Tap the mic or orb whenever you want to talk."),
    IN_APP("In-App Wake Word", "Say \"Hey BIP\" while BIP is open on screen."),
    BACKGROUND_FGS("Background Service", "Keep \"Hey BIP\" active via a foreground notification.");

    companion object {
        fun fromRaw(raw: String?): WakeWordMode =
            entries.firstOrNull { it.name == raw } ?: IN_APP
    }
}

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    ROUTINE("Routine"),
    NOTE("Important Note"),
    COMMAND("Frequent Command");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class MemorySource {
    VOICE,
    TEXT,
    MANUAL;

    companion object {
        fun fromRaw(raw: String?): MemorySource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class ActionStatus {
    NONE,
    PENDING,
    EXECUTED,
    CANCELLED,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): ActionStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredLanguage: String = "en-US",
    val selectedVoiceName: String = "",
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    val personality: String = BipPersonality.CONFIDENT_WARM.name,
    val wakeWordMode: String = WakeWordMode.IN_APP.name,
    val customInstructions: String = "",
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun personalityEnum(): BipPersonality = BipPersonality.fromRaw(personality)
    fun wakeWordEnum(): WakeWordMode = WakeWordMode.fromRaw(wakeWordMode)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val preview: String = "",
    val languageCode: String = "en-US",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val content: String = "",
    val actionType: String? = null,
    val actionSummary: String? = null,
    val actionStatus: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.NOTE.name,
    val content: String = "",
    val pinned: Boolean = false,
    val source: String = MemorySource.MANUAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): MemoryCategory = MemoryCategory.fromRaw(category)
    fun sourceEnum(): MemorySource = MemorySource.fromRaw(source)
}

@Keep
@IgnoreExtraProperties
data class TaskReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val dueEpochMs: Long? = null,
    val completed: Boolean = false,
    val alarmId: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface AssistantAction {
    val requiresConfirmation: Boolean
    val summary: String
    val actionTypeKey: String

    data class DialPhone(
        val phoneNumber: String,
        val contactLabel: String
    ) : AssistantAction {
        override val requiresConfirmation = true
        override val actionTypeKey = "DIAL_PHONE"
        override val summary = "Open Dialer for ${contactLabel.ifBlank { phoneNumber }} ($phoneNumber)"
    }

    data class SendSms(
        val phoneNumber: String,
        val recipientLabel: String,
        val messageBody: String
    ) : AssistantAction {
        override val requiresConfirmation = true
        override val actionTypeKey = "SEND_SMS"
        override val summary = "Draft SMS to ${recipientLabel.ifBlank { phoneNumber }}: \"$messageBody\""
    }

    data class OpenApp(
        val appName: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "OPEN_APP"
        override val summary = "Launch $appName"
    }

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val label: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "SET_ALARM"
        override val summary = "Set alarm for %02d:%02d (%s)".format(hour, minute, label.ifBlank { "BIP Alarm" })
    }

    data class SetTimer(
        val seconds: Int,
        val label: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "SET_TIMER"
        override val summary = "Start ${seconds}s timer (${label.ifBlank { "BIP Timer" }})"
    }

    data class AdjustVolume(
        val stream: String,
        val direction: String,
        val percent: Int?
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "ADJUST_VOLUME"
        override val summary = "Adjust $stream volume ($direction)"
    }

    data class OpenSettingsPanel(
        val panel: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "OPEN_SETTINGS"
        override val summary = "Open $panel settings"
    }

    data class MediaControl(
        val command: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "MEDIA_CONTROL"
        override val summary = "Media playback: $command"
    }

    data class OpenUrl(
        val url: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "OPEN_URL"
        override val summary = "Open website $url"
    }

    data class WebSearch(
        val query: String
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "WEB_SEARCH"
        override val summary = "Search the web for \"$query\""
    }

    data class ReadNotifications(
        val filterApp: String?
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "READ_NOTIFICATIONS"
        override val summary = "Read recent notifications"
    }

    data object GetBattery : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "GET_BATTERY"
        override val summary = "Check device battery telemetry"
    }

    data object GetLocation : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "GET_LOCATION"
        override val summary = "Share current device location"
    }

    data class GetWeather(
        val cityQuery: String?
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "GET_WEATHER"
        override val summary = "Check live weather${cityQuery?.let { " for $it" } ?: ""}"
    }

    data class GetNews(
        val topic: String?
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "GET_NEWS"
        override val summary = "Fetch latest news headlines"
    }

    data object GetCalendar : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "GET_CALENDAR"
        override val summary = "Read upcoming calendar events"
    }

    data class CreateCalendarEvent(
        val title: String,
        val description: String,
        val startOffsetMinutes: Int,
        val durationMinutes: Int
    ) : AssistantAction {
        override val requiresConfirmation = true
        override val actionTypeKey = "CREATE_CALENDAR_EVENT"
        override val summary = "Add calendar event: $title"
    }

    data class SaveMemory(
        val category: MemoryCategory,
        val content: String
    ) : AssistantAction {
        override val requiresConfirmation = true
        override val actionTypeKey = "SAVE_MEMORY"
        override val summary = "Remember (${category.label}): $content"
    }

    data class CreateReminder(
        val title: String,
        val notes: String,
        val delayMinutes: Int?
    ) : AssistantAction {
        override val requiresConfirmation = false
        override val actionTypeKey = "CREATE_REMINDER"
        override val summary = "Save reminder: $title"
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
