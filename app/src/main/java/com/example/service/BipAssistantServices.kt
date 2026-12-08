package com.example.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.MainActivity

/**
 * Primary system Digital Assistant entry point for BIP.
 * Declared with BIND_VOICE_INTERACTION so Android's "Default digital assistant app"
 * selector lists BIP alongside system assistants.
 */
class BipVoiceInteractionService : VoiceInteractionService()

class BipVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return BipVoiceInteractionSession(this)
    }
}

class BipVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        try {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_ASSIST
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                putExtra(EXTRA_ASSIST_LAUNCHED, true)
                putExtra(BipWakeWordService.EXTRA_WAKE_TRIGGERED, true)
            }
            startAssistantActivity(launchIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch BIP assistant activity from session", e)
            val fallback = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_ASSIST
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_ASSIST_LAUNCHED, true)
                putExtra(BipWakeWordService.EXTRA_WAKE_TRIGGERED, true)
            }
            context.startActivity(fallback)
        } finally {
            hide()
        }
    }

    companion object {
        private const val TAG = "BipVoiceSession"
        const val EXTRA_ASSIST_LAUNCHED = "bip_assist_launched"
    }
}

/**
 * RecognitionService wrapper required by Android's VoiceInteractionServiceInfo schema.
 * Delegates speech recognition to the platform's external RecognitionService component.
 */
class BipRecognitionService : RecognitionService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var delegate: SpeechRecognizer? = null

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        if (listener == null) return
        mainHandler.post {
            try {
                destroyDelegate()
                val externalComponent = findExternalRecognizerComponent()
                val recognizer = if (externalComponent != null) {
                    SpeechRecognizer.createSpeechRecognizer(this, externalComponent)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(this)
                }
                delegate = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        runCatching { listener.readyForSpeech(params ?: Bundle.EMPTY) }
                    }

                    override fun onBeginningOfSpeech() {
                        runCatching { listener.beginningOfSpeech() }
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        runCatching { listener.rmsChanged(rmsdB) }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {
                        if (buffer != null) runCatching { listener.bufferReceived(buffer) }
                    }

                    override fun onEndOfSpeech() {
                        runCatching { listener.endOfSpeech() }
                    }

                    override fun onError(error: Int) {
                        runCatching { listener.error(error) }
                    }

                    override fun onResults(results: Bundle?) {
                        runCatching { listener.results(results ?: Bundle.EMPTY) }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        runCatching { listener.partialResults(partialResults ?: Bundle.EMPTY) }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                recognizer.startListening(
                    recognizerIntent ?: Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                )
            } catch (e: Exception) {
                Log.w(TAG, "BipRecognitionService failed to start delegate", e)
                runCatching { listener.error(SpeechRecognizer.ERROR_CLIENT) }
            }
        }
    }

    override fun onCancel(listener: Callback?) {
        mainHandler.post { destroyDelegate() }
    }

    override fun onStopListening(listener: Callback?) {
        mainHandler.post {
            runCatching { delegate?.stopListening() }
        }
    }

    override fun onDestroy() {
        destroyDelegate()
        super.onDestroy()
    }

    private fun destroyDelegate() {
        runCatching {
            delegate?.cancel()
            delegate?.destroy()
        }
        delegate = null
    }

    private fun findExternalRecognizerComponent(): ComponentName? {
        val services = packageManager.queryIntentServices(Intent(SERVICE_INTERFACE), 0)
        val external = services.firstOrNull { it.serviceInfo.packageName != packageName } ?: return null
        return ComponentName(external.serviceInfo.packageName, external.serviceInfo.name)
    }

    companion object {
        private const val TAG = "BipRecognitionSvc"
    }
}
