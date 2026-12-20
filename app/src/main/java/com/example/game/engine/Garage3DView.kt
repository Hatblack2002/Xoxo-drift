package com.example.game.engine

import android.content.Context
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.game.model.CarSpec
import com.example.game.model.GameSettings
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real enclosed 3D PBR garage bay showroom (`nfs/highway/garage_bay_3d.glb`) housing the
 * articulated Draco-compressed clearcoat `supercar_nfs_lod0.glb` lit by Poly Haven CC0
 * `autoshop_garage_1k.hdr` IBL + balanced overhead warm/cool Filament PointLights.
 * Orbit angle is clamped to [-112°, +112°] so the camera glides cleanly inside the bay without
 * ever clipping behind the rear concrete wall.
 */
@Composable
fun Garage3DView(
    carSpec: CarSpec,
    settings: GameSettings,
    doorsOpen: Boolean,
    lightsOn: Boolean,
    overridePaintRgba: FloatArray? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentCar by rememberUpdatedState(carSpec)
    val currentSettings by rememberUpdatedState(settings)
    val currentDoorsOpen by rememberUpdatedState(doorsOpen)
    val currentLightsOn by rememberUpdatedState(lightsOn)

    var orbitAngleDeg by remember { mutableFloatStateOf(36f) }
    var isDragging by remember { mutableStateOf(false) }
    var initError by remember { mutableStateOf<String?>(null) }

    val holder = remember { GarageSessionHolder() }

    LaunchedEffect(carSpec.id, overridePaintRgba) {
        holder.pendingSpec = carSpec
        holder.pendingPaintOverride = overridePaintRgba
    }

    LaunchedEffect(settings) {
        holder.host?.applySettings(settings)
    }

    if (initError != null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Motor 3D no disponible en este dispositivo",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { _, dragAmount ->
                        orbitAngleDeg = (orbitAngleDeg - dragAmount * 0.35f).coerceIn(-112f, 112f)
                    }
                )
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    this.holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(sh: SurfaceHolder) {
                            try {
                                val host = FilamentHost(
                                    transparentBackground = false,
                                    skyColorRgba = floatArrayOf(0.02f, 0.03f, 0.055f, 1.0f),
                                    isShowroom = true,
                                    fovDegrees = 42.0,
                                    context = ctx,
                                    hdriAssetPath = "nfs/hdri/autoshop_garage_1k.hdr",
                                    isSunsetHighway = false
                                )
                                host.applySettings(currentSettings)
                                holder.host = host
                                holder.pendingSpec = currentCar
                                holder.ensureLoaded(ctx, currentCar)
                                val frame = sh.surfaceFrame
                                host.attachSurface(sh.surface, frame.width(), frame.height())
                            } catch (t: Throwable) {
                                initError = t.message ?: "Filament garage init failed"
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

        DisposableEffect(Unit) {
            val frameCallback = object : Choreographer.FrameCallback {
                var lastNanos = 0L
                var timeSec = 0f
                var doorAnim = 0f
                var autoDir = 1f
                override fun doFrame(frameTimeNanos: Long) {
                    val dt = if (lastNanos == 0L) 0.016f else ((frameTimeNanos - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
                    lastNanos = frameTimeNanos
                    timeSec += dt
                    if (!isDragging) {
                        var next = orbitAngleDeg + dt * 11f * autoDir
                        if (next >= 54f) {
                            next = 54f
                            autoDir = -1f
                        } else if (next <= -54f) {
                            next = -54f
                            autoDir = 1f
                        }
                        orbitAngleDeg = next
                    }
                    val targetDoor = if (currentDoorsOpen) 1f else 0f
                    doorAnim += (targetDoor - doorAnim) * (5.5f * dt).coerceAtMost(1f)

                    holder.updateFrame(
                        orbitDeg = orbitAngleDeg,
                        steerDemoRad = sin(timeSec * 0.9f) * 0.22f,
                        doorsOpenAmount = doorAnim,
                        lightsOn = currentLightsOn,
                        frameTimeNanos = frameTimeNanos,
                        context = context
                    )
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }
            Choreographer.getInstance().postFrameCallback(frameCallback)
            onDispose {
                Choreographer.getInstance().removeFrameCallback(frameCallback)
                holder.dispose()
            }
        }
    }
}

private class GarageSessionHolder {
    var host: FilamentHost? = null
    private var garageAsset: FilamentAsset? = null
    private var carRig: FilamentCarRig? = null
    private val pointLights = mutableListOf<Int>()
    var pendingSpec: CarSpec? = null
    var pendingPaintOverride: FloatArray? = null
    private var appliedSpecId: String? = null
    private var appliedPaintRef: FloatArray? = null

    fun ensureLoaded(context: Context, spec: CarSpec) {
        val h = host ?: return
        if (garageAsset == null) {
            val buf = FilamentCarRig.readAssetToDirectBuffer(context, "nfs/highway/garage_bay_3d.glb")
            if (buf != null) {
                val asset = h.assetLoader.createAsset(buf)
                if (asset != null) {
                    h.resourceLoader.loadResources(asset)
                    asset.releaseSourceData()
                    h.scene.addEntities(asset.entities)
                    garageAsset = asset
                }
            }
            // Balanced studio LEDs + warm amber turntable accent harmonizing with autoshop_01 HDRI
            addPointLight(h, -2.8f, 5.15f, 0.2f, 1.0f, 0.96f, 0.92f, 120_000f, 16f)
            addPointLight(h, 2.8f, 5.15f, 0.2f, 1.0f, 0.96f, 0.92f, 120_000f, 16f)
            addPointLight(h, 0.0f, 1.45f, -3.4f, 1.0f, 0.56f, 0.08f, 95_000f, 14f)
            addPointLight(h, 0.0f, 4.9f, -2.5f, 0.85f, 0.92f, 1.0f, 95_000f, 16f)
        }
        if (carRig == null) {
            carRig = FilamentCarRig.loadSingle(context, spec, h.engine, h.assetLoader, h.resourceLoader)?.also {
                it.attachTo(h.scene)
            }
            appliedSpecId = spec.id
            pendingPaintOverride?.let { carRig?.overridePrimaryPaint(it) }
            appliedPaintRef = pendingPaintOverride
        } else if (appliedSpecId != spec.id || appliedPaintRef !== pendingPaintOverride) {
            carRig?.applyPaintSpec(spec)
            pendingPaintOverride?.let { carRig?.overridePrimaryPaint(it) }
            appliedSpecId = spec.id
            appliedPaintRef = pendingPaintOverride
        }
    }

    private fun addPointLight(
        h: FilamentHost,
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float,
        intensity: Float,
        falloff: Float
    ) {
        val ent = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.POINT)
            .position(x, y, z)
            .color(r, g, b)
            .intensity(intensity)
            .falloff(falloff)
            .castShadows(false)
            .build(h.engine, ent)
        h.scene.addEntity(ent)
        pointLights.add(ent)
    }

    fun updateFrame(
        orbitDeg: Float,
        steerDemoRad: Float,
        doorsOpenAmount: Float,
        lightsOn: Boolean,
        frameTimeNanos: Long,
        context: Context
    ) {
        val h = host ?: return
        pendingSpec?.let { ensureLoaded(context, it) }

        val rad = Math.toRadians(orbitDeg.toDouble())
        val camDist = 5.45
        val camX = sin(rad) * camDist
        val camZ = cos(rad) * camDist
        // Dramatic low 3/4 showroom angle safely inside garage_bay_3d.glb walls
        h.camera.lookAt(
            camX, 1.56, camZ,
            0.0, 0.62, -0.15,
            0.0, 1.0, 0.0
        )

        carRig?.applyPose(
            x = 0f, y = 0.0f, z = 0f,
            yawRad = 0f, pitchRad = 0f, rollRad = 0f,
            steerRad = steerDemoRad, wheelSpinRad = 0f,
            scale = 1.0f,
            doorsOpenAmount = doorsOpenAmount,
            lightsOn = lightsOn,
            isBraking = lightsOn
        )

        h.renderFrame(frameTimeNanos)
    }

    fun dispose() {
        val h = host ?: return
        pointLights.forEach { ent ->
            h.scene.removeEntity(ent)
            h.engine.destroyEntity(ent)
            EntityManager.get().destroy(ent)
        }
        pointLights.clear()
        carRig?.detachAndDestroy(h.scene, h.assetLoader)
        carRig = null
        garageAsset?.let {
            h.scene.removeEntities(it.entities)
            h.assetLoader.destroyAsset(it)
            garageAsset = null
        }
        appliedSpecId = null
        h.destroy()
        host = null
    }
}
