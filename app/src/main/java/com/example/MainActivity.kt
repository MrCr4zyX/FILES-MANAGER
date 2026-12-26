package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.service.AudioPlaybackService
import com.example.ui.FileManagerApp
import com.example.ui.theme.TepSachTheme
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    private val fileRepository by lazy { FileRepository(applicationContext) }
    private val preferencesRepository by lazy { PreferencesRepository(applicationContext) }
    private val openAudioPlayerNonce = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.remove()
            }
        }
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent)
        enableEdgeToEdge()

        setContent {
            val viewModel: FileManagerViewModel = viewModel(
                factory = FileManagerViewModel.Factory(
                    fileRepository = fileRepository,
                    preferencesRepository = preferencesRepository
                )
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val reopenNonce by openAudioPlayerNonce.collectAsStateWithLifecycle()

            LaunchedEffect(reopenNonce) {
                if (reopenNonce > 0) {
                    viewModel.reopenActiveAudioPlayer()
                }
            }

            TepSachTheme(themeMode = uiState.preferences.themeMode) {
                FileManagerApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AudioPlaybackService.EXTRA_OPEN_AUDIO_PLAYER, false) == true) {
            intent.removeExtra(AudioPlaybackService.EXTRA_OPEN_AUDIO_PLAYER)
            openAudioPlayerNonce.value += 1
        }
    }
}
