package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameViewModel
import com.example.game.model.AppScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.RaceScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.CarbonCardElevated
import com.example.ui.theme.XoxoCyan
import com.example.ui.theme.XoxoDriftTheme

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            XoxoDriftTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val raceSessionKey by viewModel.raceSessionKey.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(uiState.toastMessage) {
                    val msg = uiState.toastMessage
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                        viewModel.clearToast()
                    }
                }

                Scaffold(
                    containerColor = Color(0xFF0B0F17),
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = CarbonCardElevated,
                                contentColor = Color.White,
                                actionColor = XoxoCyan
                            )
                        }
                    }
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize().padding()) {
                        when (uiState.currentScreen) {
                            AppScreen.SPLASH -> SplashScreen(
                                onFinished = { viewModel.finishSplash() }
                            )
                            AppScreen.LOBBY -> LobbyScreen(
                                uiState = uiState,
                                onPrevCar = { viewModel.browseCarByDelta(-1) },
                                onNextCar = { viewModel.browseCarByDelta(1) },
                                onSelectCarIndex = { viewModel.selectBrowsedIndex(it) },
                                onBuyOrEquip = { viewModel.buyOrEquipBrowsedCar() },
                                onUpgrade = { viewModel.upgradeCarStat(it) },
                                onPlay = { viewModel.startRace() },
                                onOpenSettings = { viewModel.openSettings() }
                            )
                            AppScreen.RACE -> RaceScreen(
                                uiState = uiState,
                                raceSessionKey = raceSessionKey,
                                soundManager = viewModel.soundManager,
                                onHudUpdate = { viewModel.onRaceHudUpdate(it) },
                                onSetPaused = { viewModel.setRacePaused(it) },
                                onRetry = { viewModel.retryRace() },
                                onBackLobby = { viewModel.backToLobby() }
                            )
                            AppScreen.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onSelectQuality = { viewModel.setGraphicsQuality(it) },
                                onResetProgress = { viewModel.resetProgress() },
                                onBack = { viewModel.backToLobby() }
                            )
                        }
                    }
                }
            }
        }
    }
}
