package com.example

import com.example.viewmodel.handleCloudOAuthRedirect
import com.example.viewmodel.openCloudDriveTab
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cloud.CloudDriveRepository
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.service.AudioPlaybackService
import com.example.service.ViewOnPcServerController
import com.example.service.ViewOnPcServerService
import com.example.ui.FileManagerApp
import com.example.ui.theme.TepSachTheme
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    private val fileRepository by lazy { FileRepository(applicationContext) }
    private val preferencesRepository by lazy { PreferencesRepository(applicationContext) }
    private val cloudDriveRepository by lazy { CloudDriveRepository(applicationContext) }

    private val openAudioPlayerNonce = MutableStateFlow(0)
    private val openViewOnPcNonce = MutableStateFlow(0)
    private val pendingOAuthRedirectUri = MutableStateFlow<Uri?>(null)
    private var shouldCloseServerOnExit: Boolean = true

    /** App start time once per process, and UI frame times while diagnostics recording is on. */
    private fun trackPerformance() {
        if (Build.VERSION.SDK_INT < 24) return
        if (!startRecorded) {
            startRecorded = true
            window.decorView.post {
                com.example.util.PerfTrace.add(
                    "app_start",
                    android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime(),
                    slowMs = 1500L
                )
            }
        }
        window.addOnFrameMetricsAvailableListener({ _, metrics, _ ->
            if (com.example.util.MediaDeleteDiagnostics.enabled) {
                val ms = metrics.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000L
                com.example.util.PerfTrace.add("ui_frame_" + com.example.util.PerfTrace.screen, ms, slowMs = 32L)
            }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.remove()
            }
        }
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent)
        enableEdgeToEdge()
        trackPerformance()

        setContent {
            val viewModel: FileManagerViewModel = viewModel(
                factory = FileManagerViewModel.Factory(
                    appContext = applicationContext,
                    fileRepository = fileRepository,
                    preferencesRepository = preferencesRepository,
                    cloudDriveRepository = cloudDriveRepository
                )
            )
            val themeMode by viewModel.themeModeState.collectAsStateWithLifecycle()
            val closeViewOnPcOnExit by viewModel.closeViewOnPcOnExitState.collectAsStateWithLifecycle()
            val reopenNonce by openAudioPlayerNonce.collectAsStateWithLifecycle()
            val viewOnPcNonce by openViewOnPcNonce.collectAsStateWithLifecycle()
            val oauthUri by pendingOAuthRedirectUri.collectAsStateWithLifecycle()

            LaunchedEffect(closeViewOnPcOnExit) {
                shouldCloseServerOnExit = closeViewOnPcOnExit
            }

            LaunchedEffect(reopenNonce) {
                if (reopenNonce > 0) {
                    viewModel.reopenActiveAudioPlayer()
                }
            }

            LaunchedEffect(viewOnPcNonce) {
                if (viewOnPcNonce > 0) {
                    viewModel.openViewOnPcTab()
                }
            }

            LaunchedEffect(oauthUri) {
                val uri = oauthUri
                if (uri != null) {
                    pendingOAuthRedirectUri.value = null
                    viewModel.openCloudDriveTab()
                    viewModel.handleCloudOAuthRedirect(uri)
                }
            }

            TepSachTheme(themeMode = themeMode) {
                androidx.compose.runtime.LaunchedEffect(viewModel) {
                    viewModel.uiState.collect { com.example.util.PerfTrace.screen = it.activeTab.kind.name }
                }
                FileManagerApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onDestroy() {
        if (isFinishing && shouldCloseServerOnExit && ViewOnPcServerController.state.value.isRunning) {
            ViewOnPcServerController.stopServer(applicationContext)
        }
        super.onDestroy()
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AudioPlaybackService.EXTRA_OPEN_AUDIO_PLAYER, false) == true) {
            intent.removeExtra(AudioPlaybackService.EXTRA_OPEN_AUDIO_PLAYER)
            openAudioPlayerNonce.value += 1
        }
        if (intent?.getBooleanExtra(ViewOnPcServerService.EXTRA_OPEN_VIEW_ON_PC, false) == true) {
            intent.removeExtra(ViewOnPcServerService.EXTRA_OPEN_VIEW_ON_PC)
            openViewOnPcNonce.value += 1
        }
        val dataUri = intent?.data
        if (dataUri != null && dataUri.scheme == BuildConfig.APPLICATION_ID && dataUri.host == "oauth") {
            intent.data = null
            pendingOAuthRedirectUri.value = dataUri
        }
    }

    private companion object {
        var startRecorded = false
    }
}
