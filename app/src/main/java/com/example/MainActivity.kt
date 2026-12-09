package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RamLensApp
import com.example.ui.SystemMonitorViewModel
import com.example.ui.theme.RamLensTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: SystemMonitorViewModel = viewModel()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            RamLensTheme(themeMode = preferences.themeMode) {
                RamLensApp(viewModel = viewModel)
            }
        }
    }
}
