package com.example.game.engine

import android.content.Context
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.game.data.SoundManager
import com.example.game.model.CarCatalog
import com.example.game.model.CarSpec
import com.example.game.model.CarUpgrades
import com.example.game.model.GameSettings
import com.example.game.model.RaceHudState
import com.example.game.model.TrackDefinition
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.sin

/**
 * Full Need-for-Speed-style nocturnal volumetric 3D highway rendered with Google Filament:
 * - 7 real solid volumetric PBR GLBs: wet asphalt roadbed + curbs + cat's-eye studs, extruded
 *   concrete Jersey barriers + steel W-beam rails, 2 vaulted concrete tunnels, 2 overpass bridges
 *   + steel lattice start gantry, sculpted streetlamps, 16 solid urban towers, continuous ground.
 * - Real Filament PointLights inside both tunnels & under bridges/gantry for rhythmic clearcoat
 *   paint reflections as cars blast through.
 * - Moving player headlight SpotLight cone + shared GPU-instanced fleet of 3 supercar_nfs.glb cars.
 */
@Composable
fun Race3DView(
    playerCar: CarSpec,
    playerUpgrades: CarUpgrades,
    previousBestMs: Long,
    settings: GameSettings,
    controlInput: ControlInput,
    isPaused: Boolean,
    raceSessionKey: Int,
    soundManager: SoundManager,
    onHudUpdate: (RaceHudState) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentInput by rememberUpdatedState(controlInput)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnHud by rememberUpdatedState(onHudUpdate)

    var initError by remember { mutableStateOf<String?>(null) }

    val holder = remember(raceSessionKey) {
        val rivals = CarCatalog.cars.filter { it.id != playerCar.id }.take(2)
        RaceSessionHolder(
            playerCar = playerCar,
            rivals = rivals,
            physics = RacePhysicsEngine(playerCar, playerUpgrades, previousBestMs, rivals),
            soundManager = soundManager
        )
    }

    LaunchedEffect(isPaused) {
        holder.physics.setPaused(isPaused)
        if (isPaused) soundManager.stopLoops() else soundManager.startRaceLoops()
    }

    LaunchedEffect(settings) {
        holder.host?.applySettings(settings)
    }

    if (initError != null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No se pudo iniciar la vista 3D: $initError",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    this.holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(sh: SurfaceHolder) {
                            try {
                                val host = FilamentHost(
                                    transparentBackground = false,
                                    skyColorRgba = floatArrayOf(0.018f, 0.032f, 0.068f, 1.0f),
                                    isShowroom = false,
                                    fovDegrees = 60.0
                                )
                                host.applySettings(currentSettings)
                                holder.host = host
                                holder.buildScene(ctx, host)
                                val frame = sh.surfaceFrame
                                host.attachSurface(sh.surface, frame.width(), frame.height())
                                soundManager.startRaceLoops()
                            } catch (t: Throwable) {
                                initError = t.message ?: "Filament race init failed"
                            }
                        }

                        override fun surfaceChanged(sh: SurfaceHolder, format: Int, w: Int, h: Int) {
                            holder.host?.let { hst ->
                                if (hst.swapChain == null) {
                                    hst.attachSurface(sh.surface, w, h)
                                } else {
                                    hst.resize(w, h)
                                }
                            }
                        }

                        override fun surfaceDestroyed(sh: SurfaceHolder) {
                            holder.dispose()
                        }
                    })
                }
            }
        )

        DisposableEffect(raceSessionKey) {
            val cb = object : Choreographer.FrameCallback {
                var lastNanos = 0L
                var fpsAccumTime = 0f
                var fpsFrames = 0
                var displayedFps = 0
                var lastHudPostMs = 0L

                override fun doFrame(frameTimeNanos: Long) {
                    val dt = if (lastNanos == 0L) 0.016f else ((frameTimeNanos - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
                    lastNanos = frameTimeNanos

                    fpsAccumTime += dt
                    fpsFrames++
                    if (fpsAccumTime >= 0.5f) {
                        displayedFps = (fpsFrames / fpsAccumTime).toInt()
                        fpsFrames = 0
                        fpsAccumTime = 0f
                    }

                    val hud = holder.stepAndRender(dt, currentInput, displayedFps, frameTimeNanos)
                    val nowMs = frameTimeNanos / 1_000_000L
                    if (hud != null && (nowMs - lastHudPostMs >= 33L || hud.finishedResult != null)) {
                        lastHudPostMs = nowMs
                        currentOnHud(hud)
                    }
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }
            Choreographer.getInstance().postFrameCallback(cb)
            onDispose {
                Choreographer.getInstance().removeFrameCallback(cb)
                soundManager.stopLoops()
                holder.dispose()
            }
        }
    }
}

private class RaceSessionHolder(
    private val playerCar: CarSpec,
    private val rivals: List<CarSpec>,
    val physics: RacePhysicsEngine,
    private val soundManager: SoundManager
) {
    var host: FilamentHost? = null
    private var fleetAsset: FilamentAsset? = null
    private var playerRig: FilamentCarRig? = null
    private val rivalRigs = mutableListOf<FilamentCarRig>()
    private val trackAssets = mutableListOf<FilamentAsset>()
    private val circuitLights = mutableListOf<Int>()
    private var headlightEntity: Int = 0

    private var camX = TrackDefinition.START_X + 1.8f
    private var camY = 2.95f
    private var camZ = TrackDefinition.START_Z + 8.0f
    private var sceneReady = false

    fun buildScene(context: Context, h: FilamentHost) {
        if (sceneReady) return

        // 1. Load all 7 real volumetric 3D PBR highway architecture GLBs
        TrackDefinition.highwayGlbPaths.forEach { path ->
            val buf = FilamentCarRig.readAssetToDirectBuffer(context, path) ?: return@forEach
            val asset = h.assetLoader.createAsset(buf) ?: return@forEach
            h.resourceLoader.loadResources(asset)
            asset.releaseSourceData()
            h.scene.addEntities(asset.entities)
            trackAssets.add(asset)
        }

        // 2. Real Filament PointLights inside both vaulted tunnels & under bridges/start gantry
        TrackDefinition.circuitPointLights.forEach { lp ->
            val ent = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.POINT)
                .position(lp.x, lp.y, lp.z)
                .color(lp.r, lp.g, lp.b)
                .intensity(lp.intensity)
                .falloff(lp.falloff)
                .castShadows(false)
                .build(h.engine, ent)
            h.scene.addEntity(ent)
            circuitLights.add(ent)
        }

        // 3. Moving headlight SpotLight cone ahead of the player supercar
        headlightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SPOT)
            .color(0.88f, 0.95f, 1.0f)
            .intensity(460_000f)
            .falloff(42f)
            .spotLightCone(0.32f, 0.64f)
            .castShadows(false)
            .build(h.engine, headlightEntity)
        h.scene.addEntity(headlightEntity)

        // 4. Shared GPU-instanced fleet of 3 high-detail supercar_nfs.glb racers
        val allSpecs = listOf(playerCar) + rivals
        val fleet = FilamentCarRig.loadInstancedFleet(context, allSpecs, h.engine, h.assetLoader, h.resourceLoader)
        if (fleet != null) {
            fleetAsset = fleet.first
            val rigs = fleet.second
            playerRig = rigs.firstOrNull()?.also { it.attachTo(h.scene) }
            rigs.drop(1).forEach { rig ->
                rig.attachTo(h.scene)
                rivalRigs.add(rig)
            }
        }

        sceneReady = true
    }

    fun stepAndRender(
        dt: Float,
        input: ControlInput,
        fps: Int,
        frameTimeNanos: Long
    ): RaceHudState? {
        val h = host ?: return null
        if (!sceneReady) return null

        val hud = physics.step(dt, input, fps)
        val p = physics.player

        playerRig?.applyPose(
            x = p.x, y = 0f, z = p.z,
            yawRad = p.yawRad,
            pitchRad = p.bodyPitchRad,
            rollRad = p.bodyRollRad,
            steerRad = p.steerVisualRad,
            wheelSpinRad = p.wheelSpinRad,
            doorsOpenAmount = 0f,
            lightsOn = true,
            isBraking = input.brake
        )

        rivalRigs.forEachIndexed { idx, rig ->
            val rb = physics.rivals.getOrNull(idx)?.body ?: return@forEachIndexed
            rig.applyPose(
                x = rb.x, y = 0f, z = rb.z,
                yawRad = rb.yawRad,
                pitchRad = 0f,
                rollRad = 0f,
                steerRad = 0f,
                wheelSpinRad = rb.wheelSpinRad,
                doorsOpenAmount = 0f,
                lightsOn = true,
                isBraking = false
            )
        }

        val fwdX = sin(p.yawRad)
        val fwdZ = kotlin.math.cos(p.yawRad)

        if (headlightEntity != 0) {
            val lm = h.engine.lightManager
            val li = lm.getInstance(headlightEntity)
            if (li != 0) {
                lm.setPosition(li, p.x + fwdX * 1.9f, 1.15f, p.z + fwdZ * 1.9f)
                lm.setDirection(li, fwdX, -0.18f, fwdZ)
            }
        }

        // Low aggressive NFS chase camera staying safely below 6.37m tunnel LEDs & 7.4m bridges
        val boostPull = if (hud.isBoosting) 1.55f else 0f
        val targetCamX = p.x - fwdX * (7.5f + boostPull)
        val targetCamY = 2.55f + (hud.speedKmh / 260f) * 0.55f
        val targetCamZ = p.z - fwdZ * (7.5f + boostPull)
        val smooth = (8.0f * dt).coerceAtMost(1f)
        camX += (targetCamX - camX) * smooth
        camY += (targetCamY - camY) * smooth
        camZ += (targetCamZ - camZ) * smooth

        h.camera.lookAt(
            camX.toDouble(), camY.toDouble(), camZ.toDouble(),
            (p.x + fwdX * 8.5f).toDouble(), 0.78, (p.z + fwdZ * 8.5f).toDouble(),
            0.0, 1.0, 0.0
        )

        if (!hud.isPaused && hud.finishedResult == null) {
            soundManager.updateRaceAudio(
                speedKmh = hud.speedKmh,
                isDrifting = hud.isDrifting,
                isBoosting = hud.isBoosting,
                impacted = p.impactedThisFrame
            )
        } else {
            soundManager.stopLoops()
        }

        h.renderFrame(frameTimeNanos)
        return hud
    }

    fun dispose() {
        val h = host ?: return
        if (headlightEntity != 0) {
            h.scene.removeEntity(headlightEntity)
            h.engine.destroyEntity(headlightEntity)
            EntityManager.get().destroy(headlightEntity)
            headlightEntity = 0
        }
        circuitLights.forEach { ent ->
            h.scene.removeEntity(ent)
            h.engine.destroyEntity(ent)
            EntityManager.get().destroy(ent)
        }
        circuitLights.clear()
        playerRig?.detachAndDestroy(h.scene, h.assetLoader)
        playerRig = null
        rivalRigs.forEach { it.detachAndDestroy(h.scene, h.assetLoader) }
        rivalRigs.clear()
        fleetAsset?.let {
            h.assetLoader.destroyAsset(it)
            fleetAsset = null
        }
        trackAssets.forEach {
            h.scene.removeEntities(it.entities)
            h.assetLoader.destroyAsset(it)
        }
        trackAssets.clear()
        h.destroy()
        host = null
        sceneReady = false
    }
}
