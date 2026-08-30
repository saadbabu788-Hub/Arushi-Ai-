package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.ArushiScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.ArushiViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ArushiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                ArushiScreen(viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Gracefully pause speaking audio if app backgrounded
        viewModel.interruptAndStop()
    }
}
