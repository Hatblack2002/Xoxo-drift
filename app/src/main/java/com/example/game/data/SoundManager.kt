package com.example.game.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.R

/**
 * Plays verified CC0 audio clips (engine.ogg, impact.ogg, skid.ogg) via Android SoundPool
 * with dynamic RPM pitch modulation and optional haptic bump feedback.
 */
class SoundManager(context: Context) {
    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val engineId: Int
    private val impactId: Int
    private val skidId: Int

    private var engineStreamId: Int = 0
    private var skidStreamId: Int = 0
    private var sfxEnabled: Boolean = true
    private var engineVolume: Float = 0.65f
    private var hapticsEnabled: Boolean = true
    private var lastImpactMs: Long = 0L

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
        engineId = soundPool.load(appContext, R.raw.sfx_engine, 1)
        impactId = soundPool.load(appContext, R.raw.sfx_impact, 1)
        skidId = soundPool.load(appContext, R.raw.sfx_skid, 1)
    }

    fun updateSettings(sfx: Boolean, engineVol: Float, haptics: Boolean) {
        sfxEnabled = sfx
        engineVolume = engineVol.coerceIn(0f, 1f)
        hapticsEnabled = haptics
        if (!sfx) stopLoops()
    }

    fun startRaceLoops() {
        if (!sfxEnabled) return
        if (engineStreamId == 0) {
            engineStreamId = soundPool.play(engineId, engineVolume * 0.45f, engineVolume * 0.45f, 1, -1, 0.85f)
        }
        if (skidStreamId == 0) {
            skidStreamId = soundPool.play(skidId, 0f, 0f, 1, -1, 1.0f)
        }
    }

    fun updateRaceAudio(speedKmh: Int, isDrifting: Boolean, isBoosting: Boolean, impacted: Boolean) {
        if (!sfxEnabled) return
        val speedNorm = (speedKmh / 200f).coerceIn(0f, 1f)
        val targetRate = (0.75f + speedNorm * 1.15f + if (isBoosting) 0.25f else 0f).coerceIn(0.6f, 2.0f)
        val vol = (0.28f + speedNorm * 0.55f) * engineVolume
        if (engineStreamId != 0) {
            soundPool.setRate(engineStreamId, targetRate)
            soundPool.setVolume(engineStreamId, vol, vol)
        }
        if (skidStreamId != 0) {
            val skidVol = if (isDrifting) engineVolume * 0.45f else 0f
            soundPool.setVolume(skidStreamId, skidVol, skidVol)
        }
        if (impacted) {
            val now = System.currentTimeMillis()
            if (now - lastImpactMs > 220L) {
                lastImpactMs = now
                soundPool.play(impactId, engineVolume * 0.8f, engineVolume * 0.8f, 2, 0, 1f)
                triggerHaptic(35L)
            }
        }
    }

    fun stopLoops() {
        if (engineStreamId != 0) {
            soundPool.stop(engineStreamId)
            engineStreamId = 0
        }
        if (skidStreamId != 0) {
            soundPool.stop(skidStreamId)
            skidStreamId = 0
        }
    }

    private fun triggerHaptic(durationMs: Long) {
        if (!hapticsEnabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Safe ignore on devices/emulators without vibrator
        }
    }

    fun release() {
        stopLoops()
        soundPool.release()
    }
}
