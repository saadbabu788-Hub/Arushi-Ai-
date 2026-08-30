package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.model.AssistantState
import com.example.ui.theme.ArushiAccent
import com.example.ui.theme.ArushiPrimary
import com.example.ui.theme.ArushiSecondary
import com.example.ui.theme.ArushiTertiary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.viewmodel.ArushiViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArushiScreen(
    viewModel: ArushiViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showAuthDialog by remember { mutableStateOf(false) }

    // Multi-permission request launcher
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Permissions updated
    }

    LaunchedEffect(Unit) {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val needed = permissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    // Auto-scroll when new messages appear
    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.size - 1)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground),
        containerColor = DarkBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header Bar
            ArushiTopHeader(
                userEmail = uiState.userEmail,
                detectedLanguage = uiState.detectedLanguage,
                onProfileClick = { showAuthDialog = true },
                onClearClick = { viewModel.clearHistory() }
            )

            // Wake-Word Background Service Card
            WakeWordStatusCard(
                isEnabled = uiState.isWakeWordEnabled,
                statusText = uiState.wakeWordStatus,
                lastDetectedWakeWord = uiState.lastDetectedWakeWord,
                onToggle = { enable ->
                    viewModel.toggleWakeWordService(enable)
                }
            )

            // Center Animated Voice Orb & Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArushiVoiceOrb(
                        assistantState = uiState.assistantState,
                        inputAmplitude = uiState.inputAmplitude,
                        outputAmplitude = uiState.outputAmplitude,
                        onClick = {
                            if (uiState.isMicActive) {
                                viewModel.stopListeningAndProcess()
                            } else if (uiState.assistantState == AssistantState.SPEAKING) {
                                viewModel.interruptAndStop()
                            } else {
                                viewModel.startListening()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Assistant Live Status Label
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val (statusText, statusColor) = when (uiState.assistantState) {
                            AssistantState.LISTENING -> Pair("Listening... Speak now", ArushiSecondary)
                            AssistantState.THINKING -> Pair("Thinking & Processing...", ArushiTertiary)
                            AssistantState.SPEAKING -> Pair("Arushi speaking (${uiState.detectedLanguage})", ArushiAccent)
                            AssistantState.EXECUTING_ACTION -> Pair("Executing Action...", ArushiSecondary)
                            AssistantState.IDLE -> Pair("Tap orb or mic to speak with Arushi", Color.White.copy(alpha = 0.7f))
                            AssistantState.ERROR -> Pair("Ready", Color.White.copy(alpha = 0.7f))
                        }

                        Text(
                            text = statusText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = statusColor,
                            modifier = Modifier.testTag("assistant_status_label")
                        )
                    }
                }
            }

            // Quick Prompt Chips
            QuickActionChips(
                onPromptSelected = { prompt ->
                    viewModel.sendTextMessage(prompt)
                }
            )

            // Message Timeline List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(uiState.messages, key = { it.id }) { msg ->
                    MessageBubble(
                        message = msg,
                        onContactSelected = { chosen ->
                            viewModel.selectContactForCall(chosen)
                        }
                    )
                }
            }

            // Bottom Input & Voice Control Bar
            BottomVoiceControlBar(
                inputText = inputText,
                isMicActive = uiState.isMicActive,
                assistantState = uiState.assistantState,
                onInputTextChange = { inputText = it },
                onSendText = {
                    if (inputText.isNotBlank()) {
                        viewModel.sendTextMessage(inputText)
                        inputText = ""
                    }
                },
                onMicToggle = {
                    if (uiState.isMicActive) {
                        viewModel.stopListeningAndProcess()
                    } else {
                        viewModel.startListening()
                    }
                },
                onInterrupt = {
                    viewModel.interruptAndStop()
                }
            )
        }
    }

    // Error Snackbar / Alert
    if (uiState.errorMessage != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            title = { Text("Notice", color = Color.White) },
            text = { Text(uiState.errorMessage ?: "", color = Color.White.copy(alpha = 0.8f)) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) {
                    Text("OK", color = ArushiSecondary)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Firebase Auth / Profile Dialog
    if (showAuthDialog) {
        AlertDialog(
            onDismissRequest = { showAuthDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountCircle, contentDescription = null, tint = ArushiSecondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isUserSignedIn) "User Account" else "Sign In with Google",
                        color = Color.White,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column {
                    if (uiState.isUserSignedIn) {
                        Text(
                            text = "Signed in as: ${uiState.userEmail}",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Your conversation history is securely backed up with Firestore.",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    } else {
                        Text(
                            text = "Sign in with your Google Account to sync conversations across devices with Firebase.",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 14.sp
                        )
                    }
                }
            },
            confirmButton = {
                if (uiState.isUserSignedIn) {
                    TextButton(onClick = {
                        viewModel.signOut()
                        showAuthDialog = false
                    }) {
                        Text("Sign Out", color = ArushiAccent)
                    }
                } else {
                    TextButton(onClick = {
                        viewModel.signInWithGoogle()
                        showAuthDialog = false
                    }) {
                        Text("Sign In with Google", color = ArushiSecondary, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAuthDialog = false }) {
                    Text("Close", color = Color.White.copy(alpha = 0.6f))
                }
            },
            containerColor = DarkSurface
        )
    }
}

@Composable
fun ArushiTopHeader(
    userEmail: String?,
    detectedLanguage: String,
    onProfileClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        Brush.linearGradient(listOf(ArushiPrimary, ArushiSecondary)),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Arushi AI",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White
                )
                Text(
                    text = "Multi-Language Voice & Android Bridge",
                    fontSize = 11.sp,
                    color = ArushiSecondary
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Language tag
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF22243D),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = ArushiSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = detectedLanguage,
                        fontSize = 11.sp,
                        color = Color.White
                    )
                }
            }

            // Clear history button
            IconButton(
                onClick = onClearClick,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("clear_history_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Clear History",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Google Profile button
            IconButton(
                onClick = onProfileClick,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("auth_profile_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = "Account",
                    tint = if (userEmail != null) ArushiSecondary else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun QuickActionChips(
    onPromptSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val prompts = listOf(
        "WhatsApp kholo",
        "Open YouTube",
        "Call Mummy",
        "Call 9876543210",
        "Open Settings",
        "Open Instagram",
        "Hindi mein baat karo",
        "Hinglish mein bolo"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        prompts.forEach { prompt ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1E2138),
                border = androidx.compose.foundation.BorderStroke(1.dp, ArushiPrimary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onPromptSelected(prompt) }
                    .testTag("quick_chip_$prompt")
            ) {
                Text(
                    text = prompt,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ArushiSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun BottomVoiceControlBar(
    inputText: String,
    isMicActive: Boolean,
    assistantState: AssistantState,
    onInputTextChange: (String) -> Unit,
    onSendText: () -> Unit,
    onMicToggle: () -> Unit,
    onInterrupt: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF16182B),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF282B49))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Text input field
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputTextChange,
                placeholder = {
                    Text(
                        text = if (isMicActive) "Listening to voice..." else "Type command or speak...",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("text_command_input"),
                shape = RoundedCornerShape(18.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArushiSecondary.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF20233B),
                    unfocusedContainerColor = Color(0xFF20233B)
                )
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Send text button (if text present)
            if (inputText.isNotBlank()) {
                IconButton(
                    onClick = onSendText,
                    modifier = Modifier
                        .size(42.dp)
                        .background(ArushiPrimary, CircleShape)
                        .testTag("send_text_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                // If Speaking or Listening, show Interrupt button
                if (assistantState == AssistantState.SPEAKING || assistantState == AssistantState.LISTENING) {
                    IconButton(
                        onClick = onInterrupt,
                        modifier = Modifier
                            .size(42.dp)
                            .background(ArushiAccent, CircleShape)
                            .padding(end = 4.dp)
                            .testTag("interrupt_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Interrupt",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                // Primary Mic Button
                IconButton(
                    onClick = onMicToggle,
                    modifier = Modifier
                        .size(46.dp)
                        .background(
                            if (isMicActive) ArushiAccent else ArushiSecondary,
                            CircleShape
                        )
                        .testTag("mic_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isMicActive) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isMicActive) "Stop Listening" else "Start Listening",
                        tint = Color(0xFF0D0E1A),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
