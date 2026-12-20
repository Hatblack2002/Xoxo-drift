package com.example.game.engine

import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.SwapChainFlags
import com.google.android.filament.Texture
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Nocturnal Need-for-Speed PBR Filament host:
 * - Real 9-band Spherical Harmonics extracted from Poly Haven's CC0 dresden_station_night 1K HDRI
 * - Glossy procedural night-city reflection cubemap (neon cyan/coral/amber street light bands)
 * - Bloom post-processing for emissive headlights, taillights, and track neon rails
 * - Dynamic resolution scaling & configurable PCF shadow map for mobile performance
 */
class FilamentHost(
    private val transparentBackground: Boolean,
    private val skyColorRgba: FloatArray = floatArrayOf(0.025f, 0.042f, 0.075f, 1.0f),
    private val isShowroom: Boolean = transparentBackground,
    private val fovDegrees: Double = if (transparentBackground) 36.0 else 62.0
) {
    companion object {
        @Volatile
        private var utilsInitialized = false

        fun ensureInitialized() {
            if (!utilsInitialized) {
                synchronized(this) {
                    if (!utilsInitialized) {
                        Utils.init()
                        utilsInitialized = true
                    }
                }
            }
        }

        /**
         * Exact 9-band SH irradiance projected from Poly Haven CC0 dresden_station_night_1k.hdr.
         */
        private val NIGHT_HDRI_SH_BANDS = floatArrayOf(
            0.7684f, 0.6773f, 0.5300f,
            0.1535f, 0.1525f, 0.1748f,
            0.1615f, 0.1389f, 0.1224f,
            0.0454f, 0.0352f, 0.0259f,
            0.0644f, 0.0524f, 0.0489f,
            0.1369f, 0.1205f, 0.1278f,
            -0.1327f, -0.1249f, -0.1069f,
            0.0379f, 0.0263f, 0.0096f,
            -0.0241f, -0.0145f, -0.0102f
        )
    }

    val engine: Engine
    val renderer: Renderer
    val scene: Scene
    val view: View
    val camera: Camera
    val materialProvider: MaterialProvider
    val assetLoader: AssetLoader
    val resourceLoader: ResourceLoader

    private val cameraEntity: Int
    private val sunLightEntity: Int
    private val rimLightEntity: Int
    private val fillLightEntity: Int
    private val reflectionCubemap: Texture
    private val indirectLight: IndirectLight
    private val skybox: Skybox?

    var swapChain: SwapChain? = null
        private set

    init {
        ensureInitialized()
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()

        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)

        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)

        // Build glossy midnight city reflection cubemap so clearcoat car paint & wet asphalt gleam!
        reflectionCubemap = buildNightCityCubemap(engine, size = 64)
        indirectLight = IndirectLight.Builder()
            .reflections(reflectionCubemap)
            .irradiance(3, NIGHT_HDRI_SH_BANDS)
            .intensity(if (isShowroom) 46_000f else 38_000f)
            .build(engine)
        scene.indirectLight = indirectLight

        // Moonlight / cool overhead street key directional light
        sunLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.76f, 0.86f, 1.0f)
            .intensity(if (isShowroom) 68_000f else 56_000f)
            .direction(-0.38f, -0.82f, -0.42f)
            .castShadows(true)
            .shadowOptions(
                LightManager.ShadowOptions().apply {
                    mapSize = 1024
                    shadowCascades = 1
                    shadowFar = 140f
                }
            )
            .build(engine, sunLightEntity)
        scene.addEntity(sunLightEntity)

        // Neon cyan rim accent light (sculpts supercar silhouette curves!)
        rimLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.05f, 0.85f, 1.0f)
            .intensity(if (isShowroom) 52_000f else 28_000f)
            .direction(0.72f, -0.28f, 0.62f)
            .castShadows(false)
            .build(engine, rimLightEntity)
        scene.addEntity(rimLightEntity)

        // Warm coral/amber garage or street bounce fill light
        fillLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.34f, 0.38f)
            .intensity(if (isShowroom) 36_000f else 18_000f)
            .direction(-0.78f, -0.22f, 0.58f)
            .castShadows(false)
            .build(engine, fillLightEntity)
        scene.addEntity(fillLightEntity)

        if (transparentBackground) {
            skybox = null
            view.blendMode = View.BlendMode.TRANSLUCENT
            renderer.clearOptions = Renderer.ClearOptions().apply {
                clear = true
                discard = true
                clearColor = floatArrayOf(0f, 0f, 0f, 0f)
            }
        } else {
            skybox = Skybox.Builder()
                .color(skyColorRgba)
                .build(engine)
            scene.skybox = skybox
            view.blendMode = View.BlendMode.OPAQUE
            renderer.clearOptions = Renderer.ClearOptions().apply {
                clear = true
                clearColor = skyColorRgba
            }
        }

        view.scene = scene
        view.camera = camera
        view.isPostProcessingEnabled = true
        view.bloomOptions = View.BloomOptions().apply {
            enabled = true
            strength = if (isShowroom) 0.16f else 0.24f
            levels = 4
            resolution = 256
        }
        // Filament enables View frustum culling by default.
    }

    fun applySettings(settings: GameSettings) {
        val lm = engine.lightManager
        val li = lm.getInstance(sunLightEntity)
        val allowShadows = settings.shadowsEnabled && settings.graphicsQuality != GraphicsQuality.LOW
        if (li != 0) {
            lm.setShadowCaster(li, allowShadows)
        }
        view.setShadowingEnabled(allowShadows)

        when (settings.graphicsQuality) {
            GraphicsQuality.LOW -> {
                view.antiAliasing = View.AntiAliasing.NONE
                view.bloomOptions = View.BloomOptions().apply { enabled = false }
                view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
                    enabled = true
                    minScale = 0.65f
                    maxScale = 0.85f
                    quality = View.QualityLevel.LOW
                }
            }
            GraphicsQuality.MEDIUM -> {
                view.antiAliasing = View.AntiAliasing.FXAA
                view.bloomOptions = View.BloomOptions().apply {
                    enabled = true
                    strength = if (isShowroom) 0.15f else 0.22f
                    levels = 4
                    resolution = 256
                }
                view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
                    enabled = true
                    minScale = 0.78f
                    maxScale = 1.0f
                    quality = View.QualityLevel.MEDIUM
                }
            }
            GraphicsQuality.HIGH -> {
                view.antiAliasing = View.AntiAliasing.FXAA
                view.bloomOptions = View.BloomOptions().apply {
                    enabled = true
                    strength = if (isShowroom) 0.20f else 0.30f
                    levels = 5
                    resolution = 384
                }
                view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
                    enabled = false
                    minScale = 1.0f
                    maxScale = 1.0f
                    quality = View.QualityLevel.HIGH
                }
            }
        }
    }

    /**
     * Generates a sleek midnight neon studio/city cubemap texture for specular clearcoat reflections.
     */
    private fun buildNightCityCubemap(engine: Engine, size: Int): Texture {
        val tex = Texture.Builder()
            .width(size)
            .height(size)
            .levels(1)
            .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
            .format(Texture.InternalFormat.RGBA8)
            .build(engine)

        val faceSizeBytes = size * size * 4
        val buf = ByteBuffer.allocateDirect(faceSizeBytes * 6)
        for (face in 0 until 6) {
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val u = (x + 0.5f) / size * 2f - 1f
                    val v = (y + 0.5f) / size * 2f - 1f
                    val (dx, dy, dz) = when (face) {
                        0 -> Triple(1f, -v, -u)   // +X
                        1 -> Triple(-1f, -v, u)   // -X
                        2 -> Triple(u, 1f, v)     // +Y
                        3 -> Triple(u, -1f, -v)   // -Y
                        4 -> Triple(u, -v, 1f)    // +Z
                        else -> Triple(-u, -v, -1f) // -Z
                    }
                    val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                    val nx = dx / len; val ny = dy / len; val nz = dz / len

                    // Base midnight sky gradient
                    val up = max(0f, ny)
                    var r = 0.04f + (1f - up) * 0.08f
                    var g = 0.07f + (1f - up) * 0.11f
                    var b = 0.14f + (1f - up) * 0.18f

                    // Overhead crisp white/cyan linear garage light strips (high specular highlight!)
                    val strip1 = exp(-((nx - 0.35f) * (nx - 0.35f)) * 45f) * max(0f, ny).pow(3f)
                    val strip2 = exp(-((nx + 0.35f) * (nx + 0.35f)) * 45f) * max(0f, ny).pow(3f)
                    r += (strip1 + strip2) * 1.4f
                    g += (strip1 * 1.7f + strip2 * 1.45f)
                    b += (strip1 * 2.0f + strip2 * 1.55f)

                    // Horizon neon cyan & coral city light bands
                    val horizon = exp(-(ny * ny) * 28f)
                    val cyanSide = max(0f, sin(nx * 2.5f + nz * 1.8f))
                    val coralSide = max(0f, cos(nx * 2.2f - nz * 2.1f))
                    r += horizon * (0.12f + coralSide * 0.85f)
                    g += horizon * (0.18f + cyanSide * 0.72f + coralSide * 0.22f)
                    b += horizon * (0.28f + cyanSide * 0.95f + coralSide * 0.25f)

                    buf.put((r.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buf.put((g.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buf.put((b.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buf.put(255.toByte())
                }
            }
        }
        buf.flip()
        val offsets = IntArray(6) { it * faceSizeBytes }
        tex.setImage(
            engine,
            0,
            Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.UBYTE),
            offsets
        )
        return tex
    }

    fun attachSurface(surface: Any, width: Int, height: Int) {
        detachSurface()
        if (width <= 0 || height <= 0) return
        val flags = if (transparentBackground) SwapChainFlags.CONFIG_TRANSPARENT else 0L
        swapChain = engine.createSwapChain(surface, flags)
        resize(width, height)
    }

    fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        view.viewport = Viewport(0, 0, width, height)
        val aspect = width.toDouble() / height.toDouble()
        camera.setProjection(fovDegrees, aspect, 0.25, 280.0, Camera.Fov.VERTICAL)
    }

    fun detachSurface() {
        swapChain?.let {
            engine.destroySwapChain(it)
            swapChain = null
        }
    }

    fun renderFrame(frameTimeNanos: Long): Boolean {
        val sc = swapChain ?: return false
        return if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
            true
        } else {
            false
        }
    }

    fun destroy() {
        detachSurface()
        listOf(sunLightEntity, rimLightEntity, fillLightEntity).forEach { ent ->
            scene.removeEntity(ent)
            engine.destroyEntity(ent)
            EntityManager.get().destroy(ent)
        }
        skybox?.let { engine.destroySkybox(it) }
        engine.destroyIndirectLight(indirectLight)
        engine.destroyTexture(reflectionCubemap)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)

        resourceLoader.evictResourceData()
        resourceLoader.destroy()
        assetLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()

        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyRenderer(renderer)
        engine.destroy()
    }
}
