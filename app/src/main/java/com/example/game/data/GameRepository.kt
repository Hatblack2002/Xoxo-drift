package com.example.game.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.model.AssetManifestSummary
import com.example.game.model.CarUpgrades
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.example.game.model.PlayerProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.xoxoDataStore: DataStore<Preferences> by preferencesDataStore(name = "xoxo_drift_prefs")

class GameRepository(private val context: Context) {

    private object Keys {
        val COINS = intPreferencesKey("coins")
        val OWNED_CARS = stringSetPreferencesKey("owned_cars")
        val SELECTED_CAR = stringPreferencesKey("selected_car")
        val UPGRADES_JSON = stringPreferencesKey("upgrades_json")
        val BEST_RACE_MS = longPreferencesKey("best_race_ms")
        val TOTAL_RACES = intPreferencesKey("total_races")
        val TOTAL_WINS = intPreferencesKey("total_wins")
        val TOTAL_DRIFT = intPreferencesKey("total_drift")

        val SFX_ENABLED = booleanPreferencesKey("sfx_enabled")
        val ENGINE_VOLUME = floatPreferencesKey("engine_volume")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val SHADOWS_ENABLED = booleanPreferencesKey("shadows_enabled")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    }

    val progressFlow: Flow<PlayerProgress> = context.xoxoDataStore.data.map { prefs ->
        val rawOwned = prefs[Keys.OWNED_CARS] ?: setOf("xoxo_carmine")
        val validIds = com.example.game.model.CarCatalog.cars.map { it.id }.toSet()
        val owned = rawOwned.filter { it in validIds }.toSet().ifEmpty { setOf("xoxo_carmine") }
        val rawSelected = prefs[Keys.SELECTED_CAR] ?: "xoxo_carmine"
        val selected = if (rawSelected in owned) rawSelected else owned.first()
        PlayerProgress(
            coins = prefs[Keys.COINS] ?: 600,
            ownedCarIds = owned,
            selectedCarId = selected,
            upgrades = decodeUpgrades(prefs[Keys.UPGRADES_JSON]),
            bestRaceTimeMs = prefs[Keys.BEST_RACE_MS] ?: 0L,
            totalRaces = prefs[Keys.TOTAL_RACES] ?: 0,
            totalWins = prefs[Keys.TOTAL_WINS] ?: 0,
            totalDriftScore = prefs[Keys.TOTAL_DRIFT] ?: 0
        )
    }

    val settingsFlow: Flow<GameSettings> = context.xoxoDataStore.data.map { prefs ->
        val qName = prefs[Keys.GRAPHICS_QUALITY] ?: GraphicsQuality.MEDIUM.name
        val quality = GraphicsQuality.entries.firstOrNull { it.name == qName } ?: GraphicsQuality.MEDIUM
        GameSettings(
            sfxEnabled = prefs[Keys.SFX_ENABLED] ?: true,
            engineVolume = prefs[Keys.ENGINE_VOLUME] ?: 0.65f,
            graphicsQuality = quality,
            shadowsEnabled = prefs[Keys.SHADOWS_ENABLED] ?: true,
            showFps = prefs[Keys.SHOW_FPS] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true
        )
    }

    suspend fun saveProgress(progress: PlayerProgress) {
        context.xoxoDataStore.edit { prefs ->
            prefs[Keys.COINS] = progress.coins
            prefs[Keys.OWNED_CARS] = progress.ownedCarIds
            prefs[Keys.SELECTED_CAR] = progress.selectedCarId
            prefs[Keys.UPGRADES_JSON] = encodeUpgrades(progress.upgrades)
            prefs[Keys.BEST_RACE_MS] = progress.bestRaceTimeMs
            prefs[Keys.TOTAL_RACES] = progress.totalRaces
            prefs[Keys.TOTAL_WINS] = progress.totalWins
            prefs[Keys.TOTAL_DRIFT] = progress.totalDriftScore
        }
    }

    suspend fun saveSettings(settings: GameSettings) {
        context.xoxoDataStore.edit { prefs ->
            prefs[Keys.SFX_ENABLED] = settings.sfxEnabled
            prefs[Keys.ENGINE_VOLUME] = settings.engineVolume
            prefs[Keys.GRAPHICS_QUALITY] = settings.graphicsQuality.name
            prefs[Keys.SHADOWS_ENABLED] = settings.shadowsEnabled
            prefs[Keys.SHOW_FPS] = settings.showFps
            prefs[Keys.HAPTICS_ENABLED] = settings.hapticsEnabled
        }
    }

    suspend fun resetProgress() {
        saveProgress(PlayerProgress())
    }

    fun readManifestSummary(): AssetManifestSummary {
        return try {
            val raw = context.assets.open("MANIFEST.json").bufferedReader().use { it.readText() }
            val sum = JSONObject(raw).getJSONObject("summary")
            AssetManifestSummary(
                totalAssets = sum.optInt("total_assets", 12),
                totalGlbModels = sum.optInt("total_glb_models", 9),
                totalAudioFiles = sum.optInt("total_audio_files", 3),
                totalOriginalKb = (sum.optLong("total_original_bytes", 0L) / 1024L).toInt(),
                totalOptimizedKb = (sum.optLong("total_optimized_bytes", 0L) / 1024L).toInt(),
                savingsPercent = sum.optDouble("savings_percent", 0.0).toFloat()
            )
        } catch (_: Exception) {
            AssetManifestSummary()
        }
    }

    private fun encodeUpgrades(map: Map<String, CarUpgrades>): String {
        val root = JSONObject()
        map.forEach { (carId, u) ->
            val obj = JSONObject()
                .put("speed", u.speedLevel)
                .put("accel", u.accelLevel)
                .put("handling", u.handlingLevel)
                .put("drift", u.driftLevel)
            root.put(carId, obj)
        }
        return root.toString()
    }

    private fun decodeUpgrades(json: String?): Map<String, CarUpgrades> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(json)
            val result = mutableMapOf<String, CarUpgrades>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.getJSONObject(id)
                result[id] = CarUpgrades(
                    speedLevel = obj.optInt("speed", 0),
                    accelLevel = obj.optInt("accel", 0),
                    handlingLevel = obj.optInt("handling", 0),
                    driftLevel = obj.optInt("drift", 0)
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
