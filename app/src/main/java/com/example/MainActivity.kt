package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.ui.FileManagerApp
import com.example.ui.theme.TepSachTheme
import com.example.viewmodel.FileManagerViewModel

class MainActivity : ComponentActivity() {

    private val fileRepository by lazy { FileRepository(applicationContext) }
    private val preferencesRepository by lazy { PreferencesRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val viewModel: FileManagerViewModel = viewModel(
                factory = FileManagerViewModel.Factory(
                    fileRepository = fileRepository,
                    preferencesRepository = preferencesRepository
                )
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            TepSachTheme(themeMode = uiState.preferences.themeMode) {
                FileManagerApp(viewModel = viewModel)
            }
        }
    }
}
