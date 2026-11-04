package com.tije.led.poc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tije.led.poc.ui.MainScreen
import com.tije.led.poc.ui.theme.LedDisplayPocTheme
import com.tije.led.poc.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as App

        setContent {
            LedDisplayPocTheme {
                val viewModel: MainViewModel = viewModel {
                    MainViewModel(app)
                }
                MainScreen(viewModel = viewModel)
            }
        }
    }
}
