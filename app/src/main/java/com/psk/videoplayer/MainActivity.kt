package com.psk.videoplayer

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.core.designsystem.PskTheme
import com.psk.videoplayer.core.navigation.PskAppShell
import com.psk.videoplayer.feature.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)
            val snackbarHostState = remember { SnackbarHostState() }

            val intentSenderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                if (result.resultCode == RESULT_OK) {
                    viewModel.runScan(false)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.events.collectLatest { ev ->
                    when (ev) {
                        is MainUiEvent.LaunchIntentSender -> {
                            intentSenderLauncher.launch(IntentSenderRequest.Builder(ev.intentSender).build())
                        }
                        is MainUiEvent.ShowMessage -> {
                            snackbarHostState.showSnackbar(ev.message)
                        }
                    }
                }
            }

            PskTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                accentColorHex = prefs.accentColorHex
            ) {
                if (!prefs.onboardingCompleted) {
                    OnboardingScreen(
                        viewModel = viewModel,
                        onFinish = { viewModel.runScan(false) }
                    )
                } else {
                    PskAppShell(
                        viewModel = viewModel,
                        widthSizeClass = windowSizeClass.widthSizeClass,
                        snackbarHostState = snackbarHostState
                    )
                }
            }
        }
    }
}
