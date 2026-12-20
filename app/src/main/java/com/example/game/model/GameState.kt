package com.example.game.model

enum class AppScreen {
    SPLASH,
    LOBBY,
    RACE,
    SETTINGS
}

enum class GraphicsQuality(val label: String) {
    LOW("Baja"),
    MEDIUM("Media"),
    HIGH("Alta")
}

data class GameSettings(
    val sfxEnabled: Boolean = true,
    val engineVolume: Float = 0.65f,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val shadowsEnabled: Boolean = true,
    val showFps: Boolean = false,
    val hapticsEnabled: Boolean = true
)

data class PlayerProgress(
    val coins: Int = 600,
    val ownedCarIds: Set<String> = setOf("xoxo_carmine"),
    val selectedCarId: String = "xoxo_carmine",
    val upgrades: Map<String, CarUpgrades> = emptyMap(),
    val bestRaceTimeMs: Long = 0L,
    val totalRaces: Int = 0,
    val totalWins: Int = 0,
    val totalDriftScore: Int = 0
) {
    fun upgradesFor(carId: String): CarUpgrades = upgrades[carId] ?: CarUpgrades()
}

data class RaceResult(
    val position: Int,
    val totalRacers: Int,
    val raceTimeMs: Long,
    val isNewBest: Boolean,
    val driftScore: Int,
    val positionReward: Int,
    val driftReward: Int,
    val finishBonus: Int,
    val totalCoinsEarned: Int
)

data class RaceHudState(
    val countdownSec: Int = 3, // 3,2,1,0 (GO!)
    val speedKmh: Int = 0,
    val lap: Int = 1,
    val totalLaps: Int = 3,
    val position: Int = 1,
    val totalRacers: Int = 3,
    val raceTimeMs: Long = 0L,
    val nitroCharge: Float = 1f, // 0..1
    val isBoosting: Boolean = false,
    val isDrifting: Boolean = false,
    val driftCombo: Int = 0,
    val totalDriftScore: Int = 0,
    val wrongWay: Boolean = false,
    val isPaused: Boolean = false,
    val fps: Int = 0,
    val finishedResult: RaceResult? = null,
    val playerX: Float = TrackDefinition.START_X,
    val playerZ: Float = TrackDefinition.START_Z,
    val playerYawRad: Float = TrackDefinition.START_YAW_RAD,
    val rivalPositions: List<Pair<Float, Float>> = emptyList()
)

data class AssetManifestSummary(
    val totalAssets: Int = 12,
    val totalGlbModels: Int = 9,
    val totalAudioFiles: Int = 3,
    val totalOriginalKb: Int = 42168,
    val totalOptimizedKb: Int = 15135,
    val savingsPercent: Float = 64.1f
)

data class GameUiState(
    val currentScreen: AppScreen = AppScreen.SPLASH,
    val progress: PlayerProgress = PlayerProgress(),
    val settings: GameSettings = GameSettings(),
    val browsedCarIndex: Int = 0,
    val raceHud: RaceHudState = RaceHudState(),
    val manifestSummary: AssetManifestSummary = AssetManifestSummary(),
    val toastMessage: String? = null
) {
    val browsedCar: CarSpec
        get() = CarCatalog.cars[browsedCarIndex.coerceIn(0, CarCatalog.cars.lastIndex)]
}
