package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioRecordEngine
import com.example.audio.AudioTrackPlayer
import com.example.bridge.AppActionController
import com.example.data.FirebaseSyncManager
import com.example.gemini.GeminiLiveClient
import com.example.model.ArushiUiState
import com.example.model.AssistantState
import com.example.model.ChatMessage
import com.example.model.ConnectionStatus
import com.example.model.ContactInfo
import com.example.model.MessageSender
import com.example.model.ToolExecutionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class ArushiViewModel(application: Application) : AndroidViewModel(application) {

    val actionController = AppActionController(application)
    val recordEngine = AudioRecordEngine(application)
    val trackPlayer = AudioTrackPlayer()
    val geminiClient = GeminiLiveClient(application, actionController)
    val firebaseSync = FirebaseSyncManager(application)

    private val _uiState = MutableStateFlow(ArushiUiState())
    val uiState = _uiState.asStateFlow()

    init {
        trackPlayer.start(viewModelScope)

        // Monitor input amplitude
        viewModelScope.launch {
            recordEngine.currentAmplitude.collect { amp ->
                if (_uiState.value.isMicActive) {
                    _uiState.update { it.copy(inputAmplitude = amp) }
                }
            }
        }

        // Monitor playback amplitude
        viewModelScope.launch {
            trackPlayer.playbackAmplitude.collect { amp ->
                if (_uiState.value.assistantState == AssistantState.SPEAKING) {
                    _uiState.update { it.copy(outputAmplitude = amp) }
                }
            }
        }

        // Monitor playback state
        viewModelScope.launch {
            trackPlayer.isPlaying.collect { playing ->
                if (!playing && _uiState.value.assistantState == AssistantState.SPEAKING) {
                    _uiState.update { it.copy(assistantState = AssistantState.IDLE, outputAmplitude = 0f) }
                }
            }
        }

        // Monitor Firebase Auth
        viewModelScope.launch {
            firebaseSync.currentUserEmail.collect { email ->
                _uiState.update { it.copy(userEmail = email, isUserSignedIn = email != null) }
            }
        }

        // Initial welcome message from Arushi
        val welcomeMsg = ChatMessage(
            sender = MessageSender.ARUSHI,
            text = "Namaste! I am Arushi, your AI voice assistant. I understand Hindi, English, Hinglish, Marathi, Bengali, Tamil, Telugu, and more! Say 'WhatsApp kholo', 'Call Mom', or 'Open YouTube' to start.",
            language = "Hinglish / Multi"
        )
        _uiState.update { it.copy(messages = listOf(welcomeMsg)) }
    }

    /**
     * Start capturing voice from microphone
     */
    fun startListening() {
        // If Arushi is currently speaking, interrupt her
        trackPlayer.stopPlayback()

        val started = recordEngine.startRecording(viewModelScope)
        if (started) {
            _uiState.update {
                it.copy(
                    assistantState = AssistantState.LISTENING,
                    isMicActive = true,
                    pendingActionNotice = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    errorMessage = "Microphone permission required to speak with Arushi."
                )
            }
        }
    }

    /**
     * Stop capturing voice and send to Gemini Live
     */
    fun stopListeningAndProcess() {
        if (!_uiState.value.isMicActive) return

        val pcmBase64 = recordEngine.stopRecording()
        _uiState.update {
            it.copy(
                isMicActive = false,
                inputAmplitude = 0f,
                assistantState = AssistantState.THINKING
            )
        }

        if (pcmBase64.isNullOrBlank()) {
            _uiState.update { it.copy(assistantState = AssistantState.IDLE) }
            return
        }

        val userMessage = ChatMessage(
            sender = MessageSender.USER,
            text = "🎙️ [Voice Input]",
            audioBase64 = pcmBase64
        )
        _uiState.update { it.copy(messages = it.messages + userMessage) }

        viewModelScope.launch(Dispatchers.IO) {
            firebaseSync.saveMessage(userMessage)

            val turnResult = geminiClient.processTurn(
                userText = null,
                userAudioBase64 = pcmBase64,
                mimeType = "audio/wav"
            )

            handleTurnResult(turnResult)
        }
    }

    /**
     * Send text command to Arushi
     */
    fun sendTextMessage(text: String) {
        if (text.isBlank()) return
        trackPlayer.stopPlayback()

        val userMessage = ChatMessage(
            sender = MessageSender.USER,
            text = text.trim()
        )
        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                assistantState = AssistantState.THINKING,
                pendingActionNotice = null
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            firebaseSync.saveMessage(userMessage)

            val turnResult = geminiClient.processTurn(
                userText = text.trim(),
                userAudioBase64 = null
            )

            handleTurnResult(turnResult)
        }
    }

    private suspend fun handleTurnResult(turnResult: GeminiLiveClient.GeminiVoiceTurnResult) {
        val tool = turnResult.toolExecutionResult
        val disambiguationList = tool?.multipleContacts?.takeIf { it.isNotEmpty() }

        val arushiMessage = ChatMessage(
            sender = MessageSender.ARUSHI,
            text = turnResult.responseText,
            language = turnResult.detectedLanguage,
            toolExecution = tool,
            audioBase64 = turnResult.audioBase64
        )

        _uiState.update {
            it.copy(
                messages = it.messages + arushiMessage,
                assistantState = if (turnResult.audioBase64 != null) AssistantState.SPEAKING else AssistantState.IDLE,
                detectedLanguage = turnResult.detectedLanguage ?: it.detectedLanguage,
                pendingContactDisambiguation = disambiguationList,
                pendingActionNotice = tool?.summary
            )
        }

        firebaseSync.saveMessage(arushiMessage)

        // Play voice audio from Gemini
        if (!turnResult.audioBase64.isNullOrBlank()) {
            trackPlayer.enqueueBase64Audio(turnResult.audioBase64)
        }
    }

    /**
     * User chooses specific contact from disambiguation card
     */
    fun selectContactForCall(contact: ContactInfo) {
        _uiState.update { it.copy(pendingContactDisambiguation = null) }
        val callResult = actionController.makeCall(contact.phoneNumber)
        val notice = ChatMessage(
            sender = MessageSender.SYSTEM,
            text = "Calling ${contact.name} (${contact.phoneNumber})",
            toolExecution = callResult
        )
        _uiState.update { it.copy(messages = it.messages + notice) }
        viewModelScope.launch {
            firebaseSync.saveMessage(notice)
        }
    }

    /**
     * Immediate interrupt & stop playback
     */
    fun interruptAndStop() {
        trackPlayer.stopPlayback()
        if (_uiState.value.isMicActive) {
            recordEngine.stopRecording()
        }
        _uiState.update {
            it.copy(
                assistantState = AssistantState.IDLE,
                isMicActive = false,
                inputAmplitude = 0f,
                outputAmplitude = 0f
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearHistory() {
        trackPlayer.stopPlayback()
        geminiClient.clearHistory()
        val freshWelcome = ChatMessage(
            sender = MessageSender.ARUSHI,
            text = "Conversation cleared. Namaste! How can I assist you now?",
            language = "English"
        )
        _uiState.update {
            it.copy(
                messages = listOf(freshWelcome),
                pendingContactDisambiguation = null,
                pendingActionNotice = null,
                assistantState = AssistantState.IDLE
            )
        }
    }

    fun signInWithGoogle() {
        viewModelScope.launch {
            val res = firebaseSync.signInWithGoogle()
            if (res.isFailure) {
                _uiState.update { it.copy(errorMessage = "Google Sign-In: ${res.exceptionOrNull()?.localizedMessage}") }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            firebaseSync.signOut()
        }
    }

    override fun onCleared() {
        super.onCleared()
        trackPlayer.release()
    }
}
