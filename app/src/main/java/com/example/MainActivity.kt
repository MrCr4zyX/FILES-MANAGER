package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.ui.FileManagerApp
import com.example.ui.theme.TepSachTheme
import com.example.viewmodel.FileManagerViewModel

class MainActivity : FragmentActivity() {

    private val fileRepository by lazy { FileRepository(applicationContext) }
    private val preferencesRepository by lazy { PreferencesRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.remove()
            }
        }
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.black)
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
