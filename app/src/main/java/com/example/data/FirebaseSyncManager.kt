package com.example.data

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class FirebaseSyncManager(private val context: Context) {
    private val TAG = "FirebaseSyncManager"

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val credentialManager by lazy { CredentialManager.create(context) }

    private val _currentUserEmail = MutableStateFlow<String?>(null)
    val currentUserEmail = _currentUserEmail.asStateFlow()

    private val _isSignedIn = MutableStateFlow(false)
    val isSignedIn = _isSignedIn.asStateFlow()

    init {
        try {
            val user = auth.currentUser
            if (user != null) {
                _currentUserEmail.value = user.email ?: user.displayName ?: "User"
                _isSignedIn.value = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase initialization notice: ${e.message}")
        }
    }

    /**
     * Google Sign-In with Credential Manager & Firebase Auth
     */
    suspend fun signInWithGoogle(): Result<String> = withContext(Dispatchers.IO) {
        return@withContext try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId("205694422204-apps.googleusercontent.com")
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(
                request = request,
                context = context
            )

            val credential = result.credential
            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken
                val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = auth.signInWithCredential(authCredential).await()
                val user = authResult.user
                val email = user?.email ?: googleIdTokenCredential.displayName ?: "User"

                _currentUserEmail.value = email
                _isSignedIn.value = true
                Result.success(email)
            } else {
                Result.failure(Exception("Unknown credential type received"))
            }
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager error: ${e.message}")
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Sign in exception: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        try {
            auth.signOut()
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
            _currentUserEmail.value = null
            _isSignedIn.value = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Persist chat message to Firestore user history
     */
    suspend fun saveMessage(message: ChatMessage) = withContext(Dispatchers.IO) {
        try {
            val uid = auth.currentUser?.uid ?: "local_device"
            val docData = hashMapOf(
                "id" to message.id,
                "sender" to message.sender.name,
                "text" to message.text,
                "language" to (message.language ?: ""),
                "timestamp" to message.timestamp,
                "toolName" to (message.toolExecution?.toolName ?: ""),
                "toolSuccess" to (message.toolExecution?.isSuccess ?: false),
                "toolSummary" to (message.toolExecution?.summary ?: "")
            )

            firestore.collection("users")
                .document(uid)
                .collection("conversations")
                .document(message.id)
                .set(docData)
                .await()
        } catch (e: Exception) {
            Log.d(TAG, "Firestore write skipped/pending: ${e.message}")
        }
    }

    /**
     * Load recent conversation history from Firestore
     */
    suspend fun loadRecentMessages(): List<ChatMessage> = withContext(Dispatchers.IO) {
        return@withContext try {
            val uid = auth.currentUser?.uid ?: return@withContext emptyList()
            val snapshot = firestore.collection("users")
                .document(uid)
                .collection("conversations")
                .orderBy("timestamp", Query.Direction.ASCENDING)
                .limit(50)
                .get()
                .await()

            snapshot.documents.mapNotNull { doc ->
                val senderStr = doc.getString("sender") ?: "ARUSHI"
                val text = doc.getString("text") ?: ""
                val language = doc.getString("language")
                val timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                val toolName = doc.getString("toolName")
                val toolSummary = doc.getString("toolSummary")
                val toolSuccess = doc.getBoolean("toolSuccess") ?: false

                ChatMessage(
                    id = doc.id,
                    sender = try { MessageSender.valueOf(senderStr) } catch (e: Exception) { MessageSender.ARUSHI },
                    text = text,
                    language = language,
                    timestamp = timestamp,
                    toolExecution = if (!toolName.isNullOrBlank()) {
                        com.example.model.ToolExecutionResult(
                            toolName = toolName,
                            summary = toolSummary ?: "",
                            isSuccess = toolSuccess
                        )
                    } else null
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "Firestore load skipped: ${e.message}")
            emptyList()
        }
    }
}
