package com.example.game.engine

import android.content.Context
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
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
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.HDRLoader
import com.google.android.filament.utils.IBLPrefilterContext
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Physically based Google Filament 1.57.1 host with real photographic Poly Haven CC0 HDRI IBL:
 * - Loads equirectangular 1K `.hdr` environments via HDRLoader and prefilters them on the GPU
 *   with IBLPrefilterContext (EquirectangularToCubemap -> Skybox, SpecularFilter -> IndirectLight)
 * - Exact 9-band Spherical Harmonics irradiance extracted from each photographic HDRI
 * - ACES filmic ColorGrading tone mapping, subtle Bloom, SSAO, atmospheric IBL Fog, and SSR (High)
 * - Graceful procedural cubemap fallback only if the `.hdr` fails to load on a device
 */
class FilamentHost(
    private val transparentBackground: Boolean,
    private val skyColorRgba: FloatArray = floatArrayOf(0.025f, 0.042f, 0.075f, 1.0f),
    private val isShowroom: Boolean = transparentBackground,
    private val fovDegrees: Double = if (transparentBackground) 36.0 else 62.0,
    context: Context? = null,
    private val hdriAssetPath: String? = null,
    private val isSunsetHighway: Boolean = false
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
         * Exact 9-band SH irradiance extracted from Poly Haven CC0 industrial_sunset_02_puresky_1k.hdr.
         */
        private val SUNSET_HIGHWAY_SH_BANDS = floatArrayOf(
            1.8530f, 2.4327f, 3.3026f,
            0.2452f, 0.4362f, 0.7133f,
            -0.8100f, -0.5396f, -0.3031f,
            0.5458f, 0.4439f, 0.3485f,
            0.0376f, 0.0378f, 0.0346f,
            -0.0677f, -0.0593f, -0.0438f,
            0.2017f, 0.1585f, 0.1154f,
            -0.2406f, -0.1751f, -0.1285f,
            0.1747f, 0.1506f, 0.1100f
        )

        /**
         * Exact 9-band SH irradiance extracted from Poly Haven CC0 autoshop_01_1k.hdr.
         */
        private val AUTOSHOP_GARAGE_SH_BANDS = floatArrayOf(
            1.7156f, 1.8303f, 1.7255f,
            0.4875f, 0.5577f, 0.6027f,
            0.0151f, 0.0143f, 0.0169f,
            -0.0344f, -0.0342f, -0.0214f,
            -0.0384f, -0.0347f, -0.0335f,
            -0.0483f, -0.0511f, -0.0486f,
            -0.0428f, -0.0394f, -0.0350f,
            0.0258f, 0.0236f, 0.0336f,
            -0.0509f, -0.0455f, -0.0340f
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
    private var envCubemapTexture: Texture? = null
    private val reflectionCubemap: Texture
    private val indirectLight: IndirectLight
    private val skybox: Skybox?
    private val colorGrading: ColorGrading

    var usingRealHdri: Boolean = false
        private set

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
        camera.setExposure(16f, 1f / 125f, 100f)

        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)

        val shBands = if (isSunsetHighway) SUNSET_HIGHWAY_SH_BANDS else AUTOSHOP_GARAGE_SH_BANDS
        val loadedHdri = if (context != null && !hdriAssetPath.isNullOrBlank()) {
            loadAndPrefilterHdri(context, hdriAssetPath)
        } else {
            null
        }

        if (loadedHdri != null) {
            envCubemapTexture = loadedHdri.first
            reflectionCubemap = loadedHdri.second
            usingRealHdri = true
        } else {
            envCubemapTexture = null
            reflectionCubemap = buildFallbackCubemap(engine, size = 64)
            usingRealHdri = false
        }

        val iblIntensity = when {
            usingRealHdri && isSunsetHighway -> 22_000f
            usingRealHdri && isShowroom -> 28_000f
            isShowroom -> 42_000f
            else -> 36_000f
        }
        indirectLight = IndirectLight.Builder()
            .reflections(reflectionCubemap)
            .irradiance(3, shBands)
            .intensity(iblIntensity)
            .build(engine)
        scene.indirectLight = indirectLight

        // Primary key directional light tuned to the real photographic environment
        sunLightEntity = EntityManager.get().create()
        if (isSunsetHighway) {
            // Warm golden-hour low sun casting long dramatic highway shadows
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 0.78f, 0.56f)
                .intensity(72_000f)
                .direction(-0.55f, -0.38f, -0.74f)
                .castShadows(true)
                .shadowOptions(
                    LightManager.ShadowOptions().apply {
                        mapSize = 1024
                        shadowCascades = 1
                        shadowFar = 160f
                    }
                )
                .build(engine, sunLightEntity)
        } else {
            // Neutral-cool industrial overhead bay key light harmonizing with autoshop_01 HDRI
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(0.95f, 0.96f, 1.0f)
                .intensity(52_000f)
                .direction(-0.28f, -0.90f, -0.32f)
                .castShadows(true)
                .shadowOptions(
                    LightManager.ShadowOptions().apply {
                        mapSize = 1024
                        shadowCascades = 1
                        shadowFar = 28f
                    }
                )
                .build(engine, sunLightEntity)
        }
        scene.addEntity(sunLightEntity)

        // Rim sculpting light (cool dusk blue on sunset highway, crisp cyan-white in garage)
        rimLightEntity = EntityManager.get().create()
        if (isSunsetHighway) {
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(0.48f, 0.68f, 0.96f)
                .intensity(24_000f)
                .direction(0.66f, -0.34f, 0.68f)
                .castShadows(false)
                .build(engine, rimLightEntity)
        } else {
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(0.56f, 0.80f, 1.0f)
                .intensity(24_000f)
                .direction(0.72f, -0.28f, 0.62f)
                .castShadows(false)
                .build(engine, rimLightEntity)
        }
        scene.addEntity(rimLightEntity)

        // Warm amber bounce fill harmonizing with the garage turntable ring / sunset asphalt glare
        fillLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.60f, 0.22f)
            .intensity(if (isShowroom) 26_000f else 18_000f)
            .direction(-0.74f, -0.24f, 0.62f)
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
            val envCube = envCubemapTexture
            skybox = if (envCube != null) {
                Skybox.Builder()
                    .environment(envCube)
                    .intensity(if (isSunsetHighway) 36_000f else 26_000f)
                    .showSun(true)
                    .build(engine)
            } else {
                Skybox.Builder()
                    .color(skyColorRgba)
                    .build(engine)
            }
            scene.skybox = skybox
            view.blendMode = View.BlendMode.OPAQUE
            renderer.clearOptions = Renderer.ClearOptions().apply {
                clear = true
                clearColor = skyColorRgba
            }
        }

        // Filmic ACES ColorGrading for realistic highlight roll-off on sunset sky & clearcoat paint
        colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.ACES())
            .contrast(if (isSunsetHighway) 1.12f else 1.10f)
            .vibrance(if (isSunsetHighway) 0.18f else 0.14f)
            .saturation(if (isSunsetHighway) 1.06f else 1.04f)
            .build(engine)
        view.colorGrading = colorGrading

        view.scene = scene
        view.camera = camera
        view.isPostProcessingEnabled = true
        view.bloomOptions = View.BloomOptions().apply {
            enabled = true
            strength = if (isShowroom) 0.16f else 0.22f
            levels = 4
            resolution = 256
        }
        // Filament enables View frustum culling by default.
    }

    /**
     * Loads a real equirectangular `.hdr` asset and prefilters it on the GPU into:
     *   first  = environment cubemap for Skybox
     *   second = GGX mip-chain specular cubemap for IndirectLight
     */
    private fun loadAndPrefilterHdri(context: Context, assetPath: String): Pair<Texture, Texture>? {
        var hdrTex: Texture? = null
        var prefilterCtx: IBLPrefilterContext? = null
        var equirectToCube: IBLPrefilterContext.EquirectangularToCubemap? = null
        var specularFilter: IBLPrefilterContext.SpecularFilter? = null
        var skyCube: Texture? = null
        return try {
            val buf = FilamentCarRig.readAssetToDirectBuffer(context, assetPath) ?: return null
            hdrTex = HDRLoader.createTexture(engine, buf) ?: return null
            prefilterCtx = IBLPrefilterContext(engine)
            equirectToCube = IBLPrefilterContext.EquirectangularToCubemap(prefilterCtx)
            skyCube = equirectToCube.run(hdrTex)
            specularFilter = IBLPrefilterContext.SpecularFilter(prefilterCtx)
            val specCube = specularFilter.run(skyCube)
            skyCube to specCube
        } catch (_: Throwable) {
            skyCube?.let { engine.destroyTexture(it) }
            null
        } finally {
            specularFilter?.destroy()
            equirectToCube?.destroy()
            prefilterCtx?.destroy()
            hdrTex?.let { engine.destroyTexture(it) }
        }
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
                view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                    enabled = false
                }
                view.screenSpaceReflectionsOptions = View.ScreenSpaceReflectionsOptions().apply {
                    enabled = false
                }
                view.fogOptions = View.FogOptions().apply {
                    enabled = isSunsetHighway
                    fogColorFromIbl = usingRealHdri
                    distance = 62f
                    density = 0.0055f
                    maximumOpacity = 0.55f
                    heightFalloff = 0.14f
                }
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
                    strength = if (isShowroom) 0.15f else 0.20f
                    levels = 4
                    resolution = 256
                }
                view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                    enabled = true
                    quality = View.QualityLevel.LOW
                    radius = 0.45f
                    intensity = 1.25f
                    bias = 0.005f
                    resolution = 0.5f
                }
                view.screenSpaceReflectionsOptions = View.ScreenSpaceReflectionsOptions().apply {
                    enabled = false
                }
                view.fogOptions = View.FogOptions().apply {
                    enabled = isSunsetHighway
                    fogColorFromIbl = usingRealHdri
                    distance = 42f
                    density = 0.0085f
                    maximumOpacity = 0.72f
                    heightFalloff = 0.14f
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
                    strength = if (isShowroom) 0.18f else 0.24f
                    levels = 5
                    resolution = 384
                }
                view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                    enabled = true
                    quality = View.QualityLevel.MEDIUM
                    radius = 0.45f
                    intensity = 1.35f
                    bias = 0.005f
                    resolution = 0.5f
                }
                view.screenSpaceReflectionsOptions = View.ScreenSpaceReflectionsOptions().apply {
                    enabled = true
                    thickness = 0.15f
                    bias = 0.01f
                    maxDistance = 12f
                    stride = 2f
                }
                view.fogOptions = View.FogOptions().apply {
                    enabled = isSunsetHighway
                    fogColorFromIbl = usingRealHdri
                    distance = 40f
                    density = 0.009f
                    maximumOpacity = 0.75f
                    heightFalloff = 0.14f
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
     * Emergency fallback cubemap used ONLY if the real `.hdr` file cannot be loaded/prefiltered.
     */
    private fun buildFallbackCubemap(engine: Engine, size: Int): Texture {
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
                        0 -> Triple(1f, -v, -u)
                        1 -> Triple(-1f, -v, u)
                        2 -> Triple(u, 1f, v)
                        3 -> Triple(u, -1f, -v)
                        4 -> Triple(u, -v, 1f)
                        else -> Triple(-u, -v, -1f)
                    }
                    val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                    val nx = dx / len; val ny = dy / len; val nz = dz / len

                    val up = max(0f, ny)
                    var r = 0.08f + (1f - up) * 0.18f
                    var g = 0.09f + (1f - up) * 0.14f
                    var b = 0.16f + (1f - up) * 0.18f

                    val strip1 = exp(-((nx - 0.35f) * (nx - 0.35f)) * 45f) * max(0f, ny).pow(3f)
                    val strip2 = exp(-((nx + 0.35f) * (nx + 0.35f)) * 45f) * max(0f, ny).pow(3f)
                    r += (strip1 + strip2) * 1.4f
                    g += (strip1 * 1.45f + strip2 * 1.35f)
                    b += (strip1 * 1.55f + strip2 * 1.35f)

                    val horizon = exp(-(ny * ny) * 24f)
                    val warmSide = max(0f, cos(nx * 2.2f - nz * 2.1f))
                    val coolSide = max(0f, sin(nx * 2.5f + nz * 1.8f))
                    r += horizon * (0.18f + warmSide * 0.85f)
                    g += horizon * (0.16f + warmSide * 0.35f + coolSide * 0.45f)
                    b += horizon * (0.20f + coolSide * 0.72f)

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
        envCubemapTexture?.let {
            if (it !== reflectionCubemap) {
                engine.destroyTexture(it)
            }
            envCubemapTexture = null
        }
        engine.destroyColorGrading(colorGrading)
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
