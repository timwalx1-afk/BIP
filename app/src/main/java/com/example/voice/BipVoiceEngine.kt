package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class BipVoiceOption(
    val name: String,
    val label: String,
    val localeTag: String,
    val isNetwork: Boolean
)

data class BipLanguageOption(
    val code: String,
    val label: String
)

val SUPPORTED_BIP_LANGUAGES = listOf(
    BipLanguageOption("en-US", "English (US)"),
    BipLanguageOption("en-GB", "English (UK)"),
    BipLanguageOption("es-ES", "Español"),
    BipLanguageOption("fr-FR", "Français"),
    BipLanguageOption("de-DE", "Deutsch"),
    BipLanguageOption("it-IT", "Italiano"),
    BipLanguageOption("pt-BR", "Português"),
    BipLanguageOption("ja-JP", "日本語"),
    BipLanguageOption("ko-KR", "한국어"),
    BipLanguageOption("hi-IN", "हिन्दी"),
    BipLanguageOption("ar-SA", "العربية")
)

sealed interface VoiceSessionState {
    data object Idle : VoiceSessionState
    data object WakeStandby : VoiceSessionState
    data class Listening(val partialText: String = "", val rmsLevel: Float = 0f) : VoiceSessionState
    data object Speaking : VoiceSessionState
    data class Error(val message: String) : VoiceSessionState
}

sealed interface VoiceEvent {
    data class FinalTranscript(val text: String, val fromWakeWord: Boolean) : VoiceEvent
    data class WakeWordTriggered(val trailingCommand: String?) : VoiceEvent
}

class BipVoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<VoiceSessionState>(VoiceSessionState.Idle)
    val state: StateFlow<VoiceSessionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<VoiceEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<VoiceEvent> = _events.asSharedFlow()

    private val _availableVoices = MutableStateFlow<List<BipVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<BipVoiceOption>> = _availableVoices.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var currentLanguageTag: String = "en-US"
    private var selectedVoiceName: String = ""
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var inAppWakeEnabled: Boolean = false
    private var isWakeListeningMode: Boolean = false
    private var isDestroyed = false

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                _ttsReady.value = true
                applyTtsConfig(currentLanguageTag, selectedVoiceName, speechRate, speechPitch)
                refreshAvailableVoices(currentLanguageTag)
            } else {
                Log.e(TAG, "TextToSpeech init failed with status=$status")
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = VoiceSessionState.Speaking
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    if (_state.value is VoiceSessionState.Speaking) {
                        _state.value = VoiceSessionState.Idle
                        if (inAppWakeEnabled && !isDestroyed) {
                            startWakeStandby()
                        }
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    if (_state.value is VoiceSessionState.Speaking) {
                        _state.value = VoiceSessionState.Idle
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    if (_state.value is VoiceSessionState.Speaking) {
                        _state.value = VoiceSessionState.Idle
                    }
                }
            }
        })
    }

    fun applyTtsConfig(
        languageTag: String,
        voiceName: String,
        rate: Float,
        pitch: Float
    ) {
        currentLanguageTag = languageTag.ifBlank { "en-US" }
        selectedVoiceName = voiceName
        speechRate = rate.coerceIn(0.5f, 2.0f)
        speechPitch = pitch.coerceIn(0.5f, 2.0f)
        val engine = tts ?: return
        val locale = Locale.forLanguageTag(currentLanguageTag)
        engine.language = locale
        engine.setSpeechRate(speechRate)
        engine.setPitch(speechPitch)
        if (voiceName.isNotBlank()) {
            val match = engine.voices?.firstOrNull { it.name == voiceName }
            if (match != null) {
                engine.voice = match
            }
        }
        refreshAvailableVoices(currentLanguageTag)
    }

    fun refreshAvailableVoices(languageTag: String) {
        val engine = tts ?: return
        val langPrefix = Locale.forLanguageTag(languageTag).language
        val voices = engine.voices.orEmpty()
            .filter { it.locale.language.equals(langPrefix, ignoreCase = true) }
            .sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }.thenBy { it.name })
            .take(15)
            .mapIndexed { idx, v ->
                BipVoiceOption(
                    name = v.name,
                    label = "Voice ${idx + 1} (${v.locale.displayCountry.ifBlank { v.locale.language }})" +
                        if (v.isNetworkConnectionRequired) " · HD" else " · Offline",
                    localeTag = v.locale.toLanguageTag(),
                    isNetwork = v.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = voices
    }

    fun setInAppWakeWordEnabled(enabled: Boolean) {
        inAppWakeEnabled = enabled
        if (enabled) {
            if (_state.value == VoiceSessionState.Idle) {
                startWakeStandby()
            }
        } else if (isWakeListeningMode) {
            stopListening()
        }
    }

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun speak(text: String) {
        val clean = sanitizeForSpeech(text)
        if (clean.isBlank()) return
        mainHandler.post {
            stopRecognizerInternal()
            val engine = tts
            if (engine == null || !_ttsReady.value) {
                Log.w(TAG, "TTS not ready yet; skipping speech")
                return@post
            }
            _state.value = VoiceSessionState.Speaking
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    fun interruptAndListen() {
        mainHandler.post {
            tts?.stop()
            startActiveListening()
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            tts?.stop()
            if (_state.value is VoiceSessionState.Speaking) {
                _state.value = VoiceSessionState.Idle
            }
            if (inAppWakeEnabled && !isDestroyed) {
                startWakeStandby()
            }
        }
    }

    fun startActiveListening() {
        mainHandler.post {
            if (!hasRecordPermission()) {
                _state.value = VoiceSessionState.Error("Microphone permission is required for voice input.")
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = VoiceSessionState.Error("Speech recognition service is unavailable on this device.")
                return@post
            }
            tts?.stop()
            isWakeListeningMode = false
            beginRecognition(isWakeMode = false)
        }
    }

    fun startWakeStandby() {
        mainHandler.post {
            if (isDestroyed || !inAppWakeEnabled || !hasRecordPermission()) return@post
            if (_state.value is VoiceSessionState.Listening || _state.value is VoiceSessionState.Speaking) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) return@post
            isWakeListeningMode = true
            beginRecognition(isWakeMode = true)
        }
    }

    fun stopListening() {
        mainHandler.post {
            isWakeListeningMode = false
            stopRecognizerInternal()
            if (_state.value !is VoiceSessionState.Speaking) {
                _state.value = VoiceSessionState.Idle
            }
        }
    }

    private fun stopRecognizerInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping SpeechRecognizer", e)
        } finally {
            speechRecognizer = null
        }
    }

    private fun beginRecognition(isWakeMode: Boolean) {
        stopRecognizerInternal()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = if (isWakeMode) {
                    VoiceSessionState.WakeStandby
                } else {
                    VoiceSessionState.Listening()
                }
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                if (!isWakeMode) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    val prev = _state.value as? VoiceSessionState.Listening
                    _state.value = VoiceSessionState.Listening(
                        partialText = prev?.partialText.orEmpty(),
                        rmsLevel = normalized
                    )
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                stopRecognizerInternal()
                if (isWakeMode) {
                    if (inAppWakeEnabled && !isDestroyed &&
                        error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    ) {
                        mainHandler.postDelayed({ startWakeStandby() }, 550L)
                    } else {
                        _state.value = VoiceSessionState.Idle
                    }
                    return
                }
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap the orb to speak again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the orb whenever you're ready."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Speech recognition network unavailable."
                    else -> "Voice recognition interrupted (code $error)."
                }
                _state.value = VoiceSessionState.Error(msg)
                if (inAppWakeEnabled && !isDestroyed && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    mainHandler.postDelayed({
                        if (_state.value is VoiceSessionState.Error) {
                            _state.value = VoiceSessionState.Idle
                            startWakeStandby()
                        }
                    }, 2200L)
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val text = matches.firstOrNull().orEmpty().trim()
                stopRecognizerInternal()
                if (isWakeMode) {
                    handleWakePhraseCandidate(text, isFinal = true)
                } else {
                    _state.value = VoiceSessionState.Idle
                    if (text.isNotBlank()) {
                        _events.tryEmit(VoiceEvent.FinalTranscript(text, fromWakeWord = false))
                    } else if (inAppWakeEnabled) {
                        startWakeStandby()
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val partial = matches.firstOrNull().orEmpty().trim()
                if (partial.isBlank()) return
                if (isWakeMode) {
                    if (containsWakePhrase(partial)) {
                        val trailing = extractTrailingCommand(partial)
                        if (trailing.isNotBlank() && trailing.length > 4) {
                            // Wait briefly for final results unless user paused
                        } else {
                            handleWakePhraseCandidate(partial, isFinal = false)
                        }
                    }
                } else {
                    val prev = _state.value as? VoiceSessionState.Listening
                    _state.value = VoiceSessionState.Listening(
                        partialText = partial,
                        rmsLevel = prev?.rmsLevel ?: 0.3f
                    )
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (isWakeMode) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
        }
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _state.value = VoiceSessionState.Error(e.localizedMessage ?: "Failed to start microphone.")
        }
    }

    private fun handleWakePhraseCandidate(text: String, isFinal: Boolean) {
        if (containsWakePhrase(text)) {
            val trailing = extractTrailingCommand(text)
            isWakeListeningMode = false
            stopRecognizerInternal()
            if (isFinal && trailing.isNotBlank()) {
                _state.value = VoiceSessionState.Idle
                _events.tryEmit(VoiceEvent.FinalTranscript(trailing, fromWakeWord = true))
            } else {
                _events.tryEmit(VoiceEvent.WakeWordTriggered(trailing.takeIf { it.isNotBlank() }))
                startActiveListening()
            }
        } else if (isFinal && inAppWakeEnabled && !isDestroyed) {
            mainHandler.postDelayed({ startWakeStandby() }, 350L)
        }
    }

    fun destroy() {
        isDestroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        stopRecognizerInternal()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        private const val TAG = "BipVoiceEngine"
        private val WAKE_REGEX = Regex("\\b(hey|hi|okay|ok)\\s+(bip|beep|vip|pip)\\b", RegexOption.IGNORE_CASE)

        fun containsWakePhrase(text: String): Boolean = WAKE_REGEX.containsMatchIn(text)

        fun extractTrailingCommand(text: String): String {
            val match = WAKE_REGEX.find(text) ?: return ""
            return text.substring(match.range.last + 1).trim(' ', ',', '.', '!', '?')
        }

        fun sanitizeForSpeech(raw: String): String {
            return raw
                .replace(Regex("```[\\s\\S]*?```"), "Code snippet displayed on screen.")
                .replace(Regex("[*#_`~>]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(1800)
        }
    }
}
