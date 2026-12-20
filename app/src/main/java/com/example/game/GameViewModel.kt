package com.example.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.data.GameRepository
import com.example.game.data.SoundManager
import com.example.game.model.AppScreen
import com.example.game.model.CarCatalog
import com.example.game.model.CarUpgrades
import com.example.game.model.GameSettings
import com.example.game.model.GameUiState
import com.example.game.model.GraphicsQuality
import com.example.game.model.RaceHudState
import com.example.game.model.RaceResult
import com.example.game.model.UpgradeStat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GameRepository(application)
    val soundManager = SoundManager(application)

    private val _uiState = MutableStateFlow(
        GameUiState(manifestSummary = repository.readManifestSummary())
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var raceSessionCounter = 0
    private val _raceSessionKey = MutableStateFlow(0)
    val raceSessionKey: StateFlow<Int> = _raceSessionKey.asStateFlow()

    private var rewardedSessionKey = -1

    init {
        viewModelScope.launch {
            repository.progressFlow.collect { progress ->
                val selectedIdx = CarCatalog.cars.indexOfFirst { it.id == progress.selectedCarId }.coerceAtLeast(0)
                _uiState.update { state ->
                    state.copy(
                        progress = progress,
                        browsedCarIndex = if (state.currentScreen == AppScreen.SPLASH) selectedIdx else state.browsedCarIndex
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                soundManager.updateSettings(
                    sfx = settings.sfxEnabled,
                    engineVol = settings.engineVolume,
                    haptics = settings.hapticsEnabled
                )
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun finishSplash() {
        _uiState.update { it.copy(currentScreen = AppScreen.LOBBY) }
    }

    fun openSettings() {
        soundManager.stopLoops()
        _uiState.update { it.copy(currentScreen = AppScreen.SETTINGS) }
    }

    fun backToLobby() {
        soundManager.stopLoops()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.LOBBY,
                raceHud = RaceHudState()
            )
        }
    }

    fun startRace() {
        val state = _uiState.value
        val browsed = state.browsedCar
        if (browsed.id !in state.progress.ownedCarIds) {
            emitToast("Compra o equipa un auto antes de jugar")
            return
        }
        raceSessionCounter++
        _raceSessionKey.value = raceSessionCounter
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.RACE,
                raceHud = RaceHudState()
            )
        }
    }

    fun retryRace() {
        raceSessionCounter++
        _raceSessionKey.value = raceSessionCounter
        _uiState.update { it.copy(raceHud = RaceHudState()) }
    }

    fun setRacePaused(paused: Boolean) {
        _uiState.update { it.copy(raceHud = it.raceHud.copy(isPaused = paused)) }
    }

    fun browseCarByDelta(delta: Int) {
        val count = CarCatalog.cars.size
        _uiState.update { state ->
            val next = (state.browsedCarIndex + delta + count) % count
            state.copy(browsedCarIndex = next)
        }
    }

    fun selectBrowsedIndex(index: Int) {
        if (index in CarCatalog.cars.indices) {
            _uiState.update { it.copy(browsedCarIndex = index) }
        }
    }

    fun buyOrEquipBrowsedCar() {
        val state = _uiState.value
        val car = state.browsedCar
        val progress = state.progress

        if (car.id in progress.ownedCarIds) {
            val updated = progress.copy(selectedCarId = car.id)
            _uiState.update { it.copy(progress = updated) }
            viewModelScope.launch { repository.saveProgress(updated) }
            emitToast("${car.name} equipado")
        } else {
            if (progress.coins < car.price) {
                emitToast("Te faltan ${car.price - progress.coins} monedas")
                return
            }
            val updated = progress.copy(
                coins = progress.coins - car.price,
                ownedCarIds = progress.ownedCarIds + car.id,
                selectedCarId = car.id
            )
            _uiState.update { it.copy(progress = updated) }
            viewModelScope.launch { repository.saveProgress(updated) }
            emitToast("¡${car.name} desbloqueado!")
        }
    }

    fun upgradeCarStat(stat: UpgradeStat) {
        val state = _uiState.value
        val car = state.browsedCar
        val progress = state.progress
        if (car.id !in progress.ownedCarIds) {
            emitToast("Primero compra este auto")
            return
        }
        val current = progress.upgradesFor(car.id)
        val level = when (stat) {
            UpgradeStat.SPEED -> current.speedLevel
            UpgradeStat.ACCEL -> current.accelLevel
            UpgradeStat.HANDLING -> current.handlingLevel
            UpgradeStat.DRIFT -> current.driftLevel
        }
        if (level >= CarUpgrades.MAX_LEVEL) return
        val cost = CarUpgrades.upgradeCost(level)
        if (progress.coins < cost) {
            emitToast("Necesitas $cost monedas")
            return
        }
        val nextUpgrades = when (stat) {
            UpgradeStat.SPEED -> current.copy(speedLevel = level + 1)
            UpgradeStat.ACCEL -> current.copy(accelLevel = level + 1)
            UpgradeStat.HANDLING -> current.copy(handlingLevel = level + 1)
            UpgradeStat.DRIFT -> current.copy(driftLevel = level + 1)
        }
        val updated = progress.copy(
            coins = progress.coins - cost,
            upgrades = progress.upgrades + (car.id to nextUpgrades)
        )
        _uiState.update { it.copy(progress = updated) }
        viewModelScope.launch { repository.saveProgress(updated) }
        emitToast("${stat.label} nivel ${level + 1}")
    }

    fun onRaceHudUpdate(hud: RaceHudState) {
        _uiState.update { it.copy(raceHud = hud) }
        val res = hud.finishedResult
        if (res != null && rewardedSessionKey != _raceSessionKey.value) {
            rewardedSessionKey = _raceSessionKey.value
            applyRaceResult(res)
        }
    }

    private fun applyRaceResult(result: RaceResult) {
        val p = _uiState.value.progress
        val updated = p.copy(
            coins = p.coins + result.totalCoinsEarned,
            bestRaceTimeMs = if (result.isNewBest) result.raceTimeMs else p.bestRaceTimeMs,
            totalRaces = p.totalRaces + 1,
            totalWins = p.totalWins + if (result.position == 1) 1 else 0,
            totalDriftScore = p.totalDriftScore + result.driftScore
        )
        _uiState.update { it.copy(progress = updated) }
        viewModelScope.launch { repository.saveProgress(updated) }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val next = transform(_uiState.value.settings)
        soundManager.updateSettings(next.sfxEnabled, next.engineVolume, next.hapticsEnabled)
        _uiState.update { it.copy(settings = next) }
        viewModelScope.launch { repository.saveSettings(next) }
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        updateSettings { it.copy(graphicsQuality = quality) }
    }

    fun resetProgress() {
        viewModelScope.launch { repository.resetProgress() }
        _uiState.update { it.copy(browsedCarIndex = 0) }
        emitToast("Progreso reiniciado")
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun emitToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    override fun onCleared() {
        super.onCleared()
        soundManager.release()
    }
}
