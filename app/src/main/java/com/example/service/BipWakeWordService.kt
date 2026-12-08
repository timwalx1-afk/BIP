package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.voice.BipVoiceEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

object WakeServiceBridge {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _wakeDetections = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val wakeDetections: SharedFlow<String> = _wakeDetections.asSharedFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    internal fun emitWake(command: String) {
        _wakeDetections.tryEmit(command)
    }
}

class BipWakeWordService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var languageCode: String = "en-US"
    private var isStopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "RECORD_AUDIO permission missing; stopping wake service")
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        languageCode = intent?.getStringExtra(EXTRA_LANGUAGE) ?: "en-US"
        val notification = buildNotification()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            WakeServiceBridge.setRunning(true)
            scheduleListen(delayMs = 200L)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote BipWakeWordService to foreground", e)
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun scheduleListen(delayMs: Long) {
        if (isStopping) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startWakeRecognition() }, delayMs)
    }

    private fun startWakeRecognition() {
        if (isStopping) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer unavailable in service")
            return
        }
        destroyRecognizer()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                destroyRecognizer()
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopServiceCleanly()
                } else if (!isStopping) {
                    scheduleListen(800L)
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty().trim()
                destroyRecognizer()
                if (BipVoiceEngine.containsWakePhrase(text)) {
                    val trailing = BipVoiceEngine.extractTrailingCommand(text)
                    triggerWakeActivation(trailing)
                } else if (!isStopping) {
                    scheduleListen(400L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty().trim()
                if (partial.isNotBlank() && BipVoiceEngine.containsWakePhrase(partial)) {
                    val trailing = BipVoiceEngine.extractTrailingCommand(partial)
                    if (trailing.isBlank()) {
                        destroyRecognizer()
                        triggerWakeActivation("")
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Service SpeechRecognizer start failed", e)
            scheduleListen(1500L)
        }
    }

    private fun triggerWakeActivation(trailingCommand: String) {
        WakeServiceBridge.emitWake(trailingCommand)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WAKE_TRIGGERED, true)
            if (trailingCommand.isNotBlank()) {
                putExtra(EXTRA_WAKE_COMMAND, trailingCommand)
            }
        }
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Background activity launch blocked by OS; notification action remains available", e)
        }
        if (!isStopping) {
            scheduleListen(2000L)
        }
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
        }
    }

    private fun stopServiceCleanly() {
        isStopping = true
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        WakeServiceBridge.setRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isStopping = true
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        WakeServiceBridge.setRunning(false)
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent indicator while BIP listens for \"Hey BIP\""
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WAKE_TRIGGERED, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, BipWakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("BIP Wake Listening Active")
            .setContentText("Say \"Hey BIP\" or tap to speak")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Talk to BIP", openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "BipWakeWordService"
        private const val CHANNEL_ID = "bip_wake_word"
        private const val NOTIFICATION_ID = 4001
        const val ACTION_STOP = "com.example.action.STOP_WAKE_SERVICE"
        const val EXTRA_LANGUAGE = "extra_language"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"
        const val EXTRA_WAKE_COMMAND = "extra_wake_command"

        fun start(context: Context, languageCode: String) {
            val intent = Intent(context, BipWakeWordService::class.java).apply {
                putExtra(EXTRA_LANGUAGE, languageCode)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BipWakeWordService::class.java))
        }
    }
}
