package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.service.WakeWordService
import com.example.ui.ArushiScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.ArushiViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ArushiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentForWakeWord(intent)
        setContent {
            MyApplicationTheme {
                ArushiScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentForWakeWord(intent)
    }

    private fun handleIntentForWakeWord(intent: Intent?) {
        if (intent == null) return
        val initialCommand = intent.getStringExtra(WakeWordService.EXTRA_INITIAL_COMMAND)
        if (!initialCommand.isNullOrBlank()) {
            viewModel.handleWakeWordTriggeredWithCommand(initialCommand)
            intent.removeExtra(WakeWordService.EXTRA_INITIAL_COMMAND)
        } else if (intent.hasExtra(WakeWordService.EXTRA_INITIAL_COMMAND)) {
            // Wake word detected without immediate trailing command -> start listening
            viewModel.handleWakeWordTriggeredWithoutCommand()
            intent.removeExtra(WakeWordService.EXTRA_INITIAL_COMMAND)
        }
    }

    override fun onPause() {
        super.onPause()
        // If foreground service is running, let wake word continue in background
        if (!viewModel.uiState.value.isWakeWordEnabled) {
            viewModel.interruptAndStop()
        }
    }
}
