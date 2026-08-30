package com.example.wakeword

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class WakeWordDetector(
    private val context: Context,
    private val onWakeWordTriggered: (commandText: String?) -> Unit,
    private val onStatusChanged: (String) -> Unit = {}
) {
    private val TAG = "WakeWordDetector"
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var isContinuousMode = false
    private var restartRunnable: Runnable? = null

    private val _isWakeWordActive = MutableStateFlow(false)
    val isWakeWordActive = _isWakeWordActive.asStateFlow()

    private val _lastDetectedPhrase = MutableStateFlow<String?>(null)
    val lastDetectedPhrase = _lastDetectedPhrase.asStateFlow()

    // Key wake-word triggers and phonetic variations
    private val wakeWordTriggers = listOf(
        "hey aarushi",
        "hey arushi",
        "aarushi",
        "arushi",
        "hey rushi",
        "hey aaru",
        "aaru",
        "ok aarushi",
        "ok arushi",
        "suno aarushi",
        "suno arushi",
        "namaste aarushi",
        "namaste arushi",
        "हे आरुषी",
        "आरुषी",
        "हे आरुषि",
        "आरुषि",
        "नमस्ते आरुषी",
        "नमस्ते आरुषि"
    )

    fun start() {
        if (isListening) return
        isContinuousMode = true
        _isWakeWordActive.value = true
        onStatusChanged("Listening for 'Hey Aarushi'...")
        startInternalRecognizer()
    }

    fun stop() {
        isContinuousMode = false
        _isWakeWordActive.value = false
        cancelRestart()
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping SpeechRecognizer", e)
            } finally {
                speechRecognizer = null
                isListening = false
            }
        }
        onStatusChanged("Wake-word detection paused")
    }

    private fun startInternalRecognizer() {
        mainHandler.post {
            if (!isContinuousMode) return@post
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    Log.w(TAG, "SpeechRecognizer not available on device")
                    onStatusChanged("Speech recognizer unavailable")
                    return@post
                }

                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(createListener())
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
                    // Multi-lingual support hint (Hindi + English)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("hi-IN", "en-IN", "en-US"))
                }

                speechRecognizer?.startListening(intent)
                isListening = true
                Log.d(TAG, "Wake-word recognizer started listening.")
            } catch (e: Exception) {
                Log.e(TAG, "Exception starting recognizer: ${e.message}")
                scheduleRestart(1500)
            }
        }
    }

    private fun scheduleRestart(delayMillis: Long) {
        cancelRestart()
        if (!isContinuousMode) return
        restartRunnable = Runnable {
            if (isContinuousMode) {
                startInternalRecognizer()
            }
        }
        mainHandler.postDelayed(restartRunnable!!, delayMillis)
    }

    private fun cancelRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun createListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                onStatusChanged("Listening for 'Hey Aarushi'...")
            }

            override fun onBeginningOfSpeech() {
                // User started speaking
            }

            override fun onRmsChanged(rmsdB: Float) {
                // RMS amplitude
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                Log.d(TAG, "Recognizer error code: $error")
                // Restart listening for continuous background detection
                if (isContinuousMode) {
                    val delay = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> 300L
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 300L
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1000L
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> 3000L
                        else -> 800L
                    }
                    scheduleRestart(delay)
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                checkMatchesForWakeWord(matches)
                if (isContinuousMode) {
                    scheduleRestart(300)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                checkMatchesForWakeWord(matches, isPartial = true)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    private fun checkMatchesForWakeWord(matches: List<String>?, isPartial: Boolean = false) {
        if (matches.isNullOrEmpty()) return

        for (rawMatch in matches) {
            val text = rawMatch.trim().lowercase(Locale.ROOT)
            Log.d(TAG, "Speech matched: '$text' (partial: $isPartial)")

            for (trigger in wakeWordTriggers) {
                if (text.contains(trigger)) {
                    // Extract any command spoken immediately after the wake word
                    // e.g. "Hey Aarushi weather batao" -> command is "weather batao"
                    val triggerIndex = text.indexOf(trigger)
                    val afterTrigger = text.substring(triggerIndex + trigger.length).trim()
                    val command = if (afterTrigger.isNotBlank()) afterTrigger else null

                    triggerWakeActivation(trigger, command)
                    return
                }
            }

            // Phonetic / fuzzy check: e.g. "ay arushi", "hey a rushi", "aarusi"
            if (isFuzzyWakeWordMatch(text)) {
                triggerWakeActivation("hey aarushi", extractCommandFromFuzzy(text))
                return
            }
        }
    }

    private fun isFuzzyWakeWordMatch(text: String): Boolean {
        val normalized = text.replace(" ", "")
        val patterns = listOf(
            "heyaarushi", "heyarushi", "ayarushi", "aarushi", "arushi", "aarushisuno",
            "heyarusi", "heyrooshi", "heyarooshi", "heyaaru"
        )
        return patterns.any { normalized.contains(it) }
    }

    private fun extractCommandFromFuzzy(text: String): String? {
        val parts = text.split(" ")
        // If user said "Hey Aarushi open WhatsApp", remove the first 2 words if they are the wake word
        return if (parts.size > 2) {
            parts.drop(2).joinToString(" ").takeIf { it.isNotBlank() }
        } else {
            null
        }
    }

    private fun triggerWakeActivation(detectedPhrase: String, command: String?) {
        Log.i(TAG, "🚀 WAKE WORD DETECTED! Phrase: '$detectedPhrase', Command: '$command'")
        _lastDetectedPhrase.value = detectedPhrase
        onStatusChanged("⚡ 'Hey Aarushi' detected!")

        // Provide tactile haptic feedback
        provideHapticFeedback()

        // Temporarily pause recognizer so Arushi doesn't hear herself
        cancelRestart()
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Notify listener
        onWakeWordTriggered(command)

        // Resume continuous listening after a brief interval if still enabled
        if (isContinuousMode) {
            scheduleRestart(4000)
        }
    }

    private fun provideHapticFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vibratorManager?.defaultVibrator
                vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator?.vibrate(120)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Haptics not available: ${e.message}")
        }
    }
}
