package com.example.model

import java.util.UUID

enum class MessageSender {
    USER,
    ARUSHI,
    SYSTEM
}

enum class AssistantState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING_ACTION,
    ERROR
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class ToolExecutionResult(
    val toolName: String,
    val summary: String,
    val isSuccess: Boolean,
    val details: String? = null,
    val multipleContacts: List<ContactInfo> = emptyList()
)

data class ContactInfo(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val type: String = "Mobile"
)

sealed class ContactQueryResult {
    data class SingleMatch(val contact: ContactInfo, val actionTriggered: Boolean) : ContactQueryResult()
    data class MultipleMatches(val contacts: List<ContactInfo>) : ContactQueryResult()
    data class NoMatch(val searchName: String) : ContactQueryResult()
    data class PermissionDenied(val reason: String) : ContactQueryResult()
    data class Error(val message: String) : ContactQueryResult()
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val language: String? = null,
    val toolExecution: ToolExecutionResult? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isLiveStreaming: Boolean = false,
    val audioBase64: String? = null
)

data class ArushiUiState(
    val assistantState: AssistantState = AssistantState.IDLE,
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTED,
    val isMicActive: Boolean = false,
    val inputAmplitude: Float = 0f,
    val outputAmplitude: Float = 0f,
    val detectedLanguage: String = "Hinglish / Auto",
    val messages: List<ChatMessage> = emptyList(),
    val pendingContactDisambiguation: List<ContactInfo>? = null,
    val pendingActionNotice: String? = null,
    val userEmail: String? = null,
    val isUserSignedIn: Boolean = false,
    val errorMessage: String? = null,
    val isWakeWordEnabled: Boolean = true,
    val wakeWordStatus: String = "Listening for 'Hey Aarushi'",
    val lastDetectedWakeWord: String? = null
)
