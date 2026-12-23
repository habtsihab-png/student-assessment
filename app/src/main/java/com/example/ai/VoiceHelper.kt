package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceHelper"

class VoiceAssistantHelper(
    private val context: Context,
    private val onSpeechResult: (String) -> Unit,
    private val onSpeechError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingChanged(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingChanged(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingChanged(false)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onSpeakingChanged(false)
                    }
                })
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech init failed", e)
        }
    }

    fun startListening(isAmharic: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onSpeechError(
                if (isAmharic) {
                    "በዚህ ስልክ ላይ የድምጽ መለያ አገልግሎት አልተገኘም። እባክዎ Google Voice ወይም Samsung Voice ያንቁ።"
                } else {
                    "Speech recognition is unavailable on this device. Please enable Google or Samsung voice input."
                }
            )
            return
        }

        stopSpeaking()
        stopListening()

        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onListeningChanged(true)
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() = onListeningChanged(false)
            override fun onError(error: Int) {
                onListeningChanged(false)
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        if (isAmharic) "ድምጹ አልተሰማም። እባክዎ እንደገና ይሞክሩ።" else "Didn't catch that. Please try again."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        if (isAmharic) "ለድምጽ ትንተና ኢንተርኔት ያስፈልጋል።" else "Network needed for speech recognition."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        if (isAmharic) "የማይክሮፎን ፈቃድ ያስፈልጋል።" else "Microphone permission required."
                    else ->
                        if (isAmharic) "የድምጽ ግቤት አልተሳካም ($error)።" else "Voice input failed (code $error)."
                }
                onSpeechError(msg)
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!text.isNullOrEmpty()) {
                    onSpeechResult(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val localeTag = if (isAmharic) "am-ET" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }

        try {
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "startListening failed", e)
            onListeningChanged(false)
            onSpeechError(
                if (isAmharic) "የድምጽ ማዳመጥ መጀመር አልተቻለም።" else "Could not start voice recognition."
            )
        }
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping recognizer", e)
        } finally {
            recognizer = null
            onListeningChanged(false)
        }
    }

    fun speak(text: String, isAmharic: Boolean) {
        val engine = tts ?: return
        if (!ttsReady) return
        val cleanText = text
            .replace(Regex("[*#_`>]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isEmpty()) return

        val targetLocale = if (isAmharic) Locale.forLanguageTag("am-ET") else Locale.US
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (isAmharic) {
                engine.setLanguage(Locale.US)
                onSpeechError("Amharic TTS voice pack is not installed on this device; falling back to default voice.")
            }
        }
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        } finally {
            onSpeakingChanged(false)
        }
    }

    fun release() {
        stopListening()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
