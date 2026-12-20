package com.example.game.engine

import android.content.Context
import com.example.game.model.CarSpec
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import java.nio.ByteBuffer

/**
 * High-detail articulated PBR rig for Draco-compressed supercar_nfs_lod0/lod1/lod2.glb
 * (clearcoat paint, glass, rims, emissive lights, opening scissor doors & hood).
 *
 * Inside BodyUnderside (which has baked Z-up -> Y-up rotation r=[-0.7071,0,0,0.7071]):
 *   - Local +X = Left, Local -Y = Forward, Local +Z = Up
 *   - Wheel spin rotates around local +X
 *   - Front wheel steering rotates around local +Z
 * We always capture pure hub translations / immutable rest transforms so rotations NEVER drift!
 */
class FilamentCarRig(
    val spec: CarSpec,
    private val engine: Engine,
    private val rootEntity: Int,
    private val entities: IntArray,
    private val findNode: (String) -> Int,
    private val ownedAsset: FilamentAsset? = null
) {
    private val tm = engine.transformManager
    private val rm = engine.renderableManager
    private val rootInstance: Int = tm.getInstance(rootEntity)

    private val doorLRest = captureRest("BodyDoorLColor1")
    private val doorRRest = captureRest("BodyDoorRColor1")
    private val hoodRest = captureRest("BodyHood")

    // Capture pure translation hubs so front wheels align straight at steer=0 (no baked showroom twist)
    private val frontLeftHub = captureHubTranslation("WheelFrontL")
    private val frontRightHub = captureHubTranslation("WheelFrontR")
    private val backLeftHub = captureHubTranslation("WheelRearL")
    private val backRightHub = captureHubTranslation("WheelRearR")

    private val primaryPaintMats = mutableListOf<MaterialInstance>()
    private val secondaryPaintMats = mutableListOf<MaterialInstance>()
    private val caliperMats = mutableListOf<MaterialInstance>()
    private val rimMats = mutableListOf<MaterialInstance>()
    private val headlightMats = mutableListOf<MaterialInstance>()
    private val brakelightMats = mutableListOf<MaterialInstance>()

    private val tmpRoot = FloatArray(16)
    private val tmpMat = FloatArray(16)
    private var lastDoorOpen = -1f
    private var lastLightsOn: Boolean? = null
    private var lastBraking: Boolean? = null

    init {
        collectMaterials()
        applyPaintSpec(spec)
    }

    private data class NodeRest(val ti: Int, val restMatrix: FloatArray)
    private data class WheelHub(val ti: Int, val tx: Float, val ty: Float, val tz: Float)

    private fun captureRest(name: String): NodeRest? {
        val ent = findNode(name)
        if (ent == 0) return null
        val ti = tm.getInstance(ent)
        if (ti == 0) return null
        val m = FloatArray(16)
        tm.getTransform(ti, m)
        return NodeRest(ti, m)
    }

    private fun captureHubTranslation(name: String): WheelHub? {
        val ent = findNode(name)
        if (ent == 0) return null
        val ti = tm.getInstance(ent)
        if (ti == 0) return null
        val m = FloatArray(16)
        tm.getTransform(ti, m)
        return WheelHub(ti, m[12], m[13], m[14])
    }

    private fun collectMaterials() {
        val seen = HashSet<MaterialInstance>()
        for (ent in entities) {
            val ri = rm.getInstance(ent)
            if (ri == 0) continue
            val count = rm.getPrimitiveCount(ri)
            for (p in 0 until count) {
                val mi = rm.getMaterialInstanceAt(ri, p) ?: continue
                if (!seen.add(mi)) continue
                val nm = mi.name ?: ""
                when {
                    nm.startsWith("Paint 1") -> primaryPaintMats.add(mi)
                    nm.startsWith("Paint 2") -> secondaryPaintMats.add(mi)
                    nm.equals("Brake", ignoreCase = true) -> caliperMats.add(mi)
                    nm.startsWith("Rim") -> rimMats.add(mi)
                    nm.contains("Headlight", ignoreCase = true) || nm == "PaletteMaterial010" -> headlightMats.add(mi)
                    nm.contains("Brakelight", ignoreCase = true) || nm == "PaletteMaterial009" -> brakelightMats.add(mi)
                }
            }
        }
    }

    fun applyPaintSpec(newSpec: CarSpec) {
        primaryPaintMats.forEach { setColorSafe(it, newSpec.paintPrimaryRgba) }
        secondaryPaintMats.forEach { setColorSafe(it, newSpec.paintSecondaryRgba) }
        caliperMats.forEach { setColorSafe(it, newSpec.caliperRgba) }
        rimMats.forEach { setColorSafe(it, newSpec.rimRgba) }
    }

    fun overridePrimaryPaint(rgba: FloatArray) {
        primaryPaintMats.forEach { setColorSafe(it, rgba) }
    }

    private fun setColorSafe(mi: MaterialInstance, rgba: FloatArray) {
        try {
            mi.setParameter(
                "baseColorFactor",
                rgba[0], rgba[1], rgba[2], rgba[3]
            )
        } catch (_: Exception) {
            // Parameter might not exist on specialized shader variant
        }
    }

    private fun setEmissiveSafe(mi: MaterialInstance, r: Float, g: Float, b: Float) {
        try {
            mi.setParameter("emissiveFactor", r, g, b)
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    fun attachTo(scene: Scene) {
        scene.addEntities(entities)
    }

    fun detachAndDestroy(scene: Scene, assetLoader: AssetLoader) {
        scene.removeEntities(entities)
        ownedAsset?.let { assetLoader.destroyAsset(it) }
    }

    fun applyPose(
        x: Float,
        y: Float,
        z: Float,
        yawRad: Float,
        pitchRad: Float,
        rollRad: Float,
        steerRad: Float,
        wheelSpinRad: Float,
        scale: Float = spec.modelScale,
        doorsOpenAmount: Float = 0f,
        lightsOn: Boolean = true,
        isBraking: Boolean = false
    ) {
        if (rootInstance != 0) {
            TransformMath.composeVehicleRoot(
                x = x, y = y, z = z,
                yawRad = yawRad, pitchRad = pitchRad, rollRad = rollRad,
                uniformScale = scale,
                out = tmpRoot
            )
            tm.setTransform(rootInstance, tmpRoot)
        }

        // Wheels inside Z-up chassis: steer around local +Z, spin around local +X
        frontLeftHub?.let { applyZUpWheel(it, steerRad, wheelSpinRad) }
        frontRightHub?.let { applyZUpWheel(it, steerRad, wheelSpinRad) }
        backLeftHub?.let { applyZUpWheel(it, 0f, wheelSpinRad) }
        backRightHub?.let { applyZUpWheel(it, 0f, wheelSpinRad) }

        // Scissor doors & front hood animation (only write when changed)
        val clampedOpen = doorsOpenAmount.coerceIn(0f, 1f)
        if (kotlin.math.abs(clampedOpen - lastDoorOpen) > 0.002f) {
            lastDoorOpen = clampedOpen
            doorLRest?.let {
                val swing = TransformMath.multiply(
                    TransformMath.rotationX(clampedOpen * 0.75f),
                    TransformMath.rotationZ(-clampedOpen * 0.32f)
                )
                TransformMath.multiply(it.restMatrix, swing, tmpMat)
                tm.setTransform(it.ti, tmpMat)
            }
            doorRRest?.let {
                val swing = TransformMath.multiply(
                    TransformMath.rotationX(clampedOpen * 0.75f),
                    TransformMath.rotationZ(clampedOpen * 0.32f)
                )
                TransformMath.multiply(it.restMatrix, swing, tmpMat)
                tm.setTransform(it.ti, tmpMat)
            }
            hoodRest?.let {
                val swing = TransformMath.rotationX(-clampedOpen * 0.65f)
                TransformMath.multiply(it.restMatrix, swing, tmpMat)
                tm.setTransform(it.ti, tmpMat)
            }
        }

        if (lastLightsOn != lightsOn) {
            lastLightsOn = lightsOn
            val f = if (lightsOn) 4.2f else 0f
            headlightMats.forEach { setEmissiveSafe(it, f * 0.85f, f * 0.96f, f * 1.15f) }
        }
        if (lastBraking != isBraking || lastLightsOn != lightsOn) {
            lastBraking = isBraking
            val rBoost = when {
                isBraking -> 6.5f
                lightsOn -> 2.4f
                else -> 0f
            }
            brakelightMats.forEach { setEmissiveSafe(it, rBoost, rBoost * 0.05f, rBoost * 0.06f) }
        }
    }

    private fun applyZUpWheel(hub: WheelHub, steerZRad: Float, spinXRad: Float) {
        val t = TransformMath.translation(hub.tx, hub.ty, hub.tz)
        val rz = TransformMath.rotationZ(steerZRad)
        val rx = TransformMath.rotationX(spinXRad)
        val rot = TransformMath.multiply(rz, rx)
        TransformMath.multiply(t, rot, tmpMat)
        tm.setTransform(hub.ti, tmpMat)
    }

    companion object {
        fun loadSingle(
            context: Context,
            spec: CarSpec,
            engine: Engine,
            assetLoader: AssetLoader,
            resourceLoader: ResourceLoader
        ): FilamentCarRig? {
            val buffer = readAssetToDirectBuffer(context, spec.glbAssetPath) ?: return null
            val asset = assetLoader.createAsset(buffer) ?: return null
            resourceLoader.loadResources(asset)
            asset.releaseSourceData()
            return FilamentCarRig(
                spec = spec,
                engine = engine,
                rootEntity = asset.root,
                entities = asset.entities,
                findNode = { name -> asset.getFirstEntityByName(name) },
                ownedAsset = asset
            )
        }

        /**
         * Loads ONE shared supercar GPU asset and spawns multiple independently painted/posed rigs
         * to keep VRAM and load times lean on mobile.
         */
        fun loadInstancedFleet(
            context: Context,
            specs: List<CarSpec>,
            engine: Engine,
            assetLoader: AssetLoader,
            resourceLoader: ResourceLoader,
            glbAssetPathOverride: String? = null
        ): Pair<FilamentAsset, List<FilamentCarRig>>? {
            if (specs.isEmpty()) return null
            val path = glbAssetPathOverride ?: specs.first().glbAssetPath
            val buffer = readAssetToDirectBuffer(context, path) ?: return null
            val instances = Array<FilamentInstance?>(specs.size) { null }
            val asset = assetLoader.createInstancedAsset(buffer, instances) ?: return null
            resourceLoader.loadResources(asset)
            asset.releaseSourceData()
            val rigs = specs.mapIndexedNotNull { idx, sp ->
                val inst = instances[idx] ?: return@mapIndexedNotNull null
                FilamentCarRig(
                    spec = sp,
                    engine = engine,
                    rootEntity = inst.root,
                    entities = inst.entities,
                    findNode = { name -> inst.entities.firstOrNull { asset.getName(it) == name } ?: 0 },
                    ownedAsset = null
                )
            }
            return asset to rigs
        }

        fun readAssetToDirectBuffer(context: Context, assetPath: String): ByteBuffer? {
            return try {
                val bytes = context.assets.open(assetPath).use { it.readBytes() }
                ByteBuffer.allocateDirect(bytes.size).apply {
                    put(bytes)
                    flip()
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
