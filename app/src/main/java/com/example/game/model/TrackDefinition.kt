package com.example.game.model

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class TunnelLightPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val intensity: Float,
    val falloff: Float
)

data class Vec2(val x: Float, val z: Float)

data class TrackClosestSample(
    val closestPoint: Vec2,
    val tangent: Vec2,
    val distanceFromCenter: Float,
    val progressAlongLoop: Float // 0..1
)

/**
 * Closed-loop nocturnal urban highway circuit matching the real volumetric 3D PBR meshes
 * generated in app/src/main/assets/nfs/highway/:
 *  - Asphalt width: +/-6.2m (12.4m wide, plenty of space for 3 racers + drifting)
 *  - Concrete Jersey barriers inner face: +/-6.85m -> BARRIER_HALF_WIDTH = 5.55m keeps car cleanly inside
 *  - Tunnel 1 (West straight): x = -48, z in [-19, +19]
 *  - Tunnel 2 (North straight): z = -36, x in [-22, +12]
 *  - Overpass bridges: (48, -14) and (4, 36)
 *  - Start/finish steel lattice gantry: (48, 0)
 */
object TrackDefinition {
    const val ROAD_HALF_WIDTH = 6.2f
    const val BARRIER_HALF_WIDTH = 5.55f
    const val TOTAL_LAPS = 3

    const val HALF_X = 48.0f
    const val HALF_Z = 36.0f
    const val CORNER_RADIUS = 18.0f

    const val START_X = HALF_X
    const val START_Z = 6.0f
    const val START_YAW_RAD = PI.toFloat() // Facing -Z (car forward is +Z)

    val highwayGlbPaths: List<String> = listOf(
        "nfs/highway/highway_ground.glb",
        "nfs/highway/highway_roadbed.glb",
        "nfs/highway/highway_guardrails.glb",
        "nfs/highway/highway_tunnels.glb",
        "nfs/highway/highway_bridges_gantry.glb",
        "nfs/highway/highway_street_lamps.glb",
        "nfs/highway/highway_city_blocks.glb"
    )

    /** Real Filament PointLights placed inside both vaulted tunnels & under the start gantry. */
    val circuitPointLights: List<TunnelLightPoint> = listOf(
        // West vaulted tunnel overhead white LED pools
        TunnelLightPoint(-48f, 5.8f, -13f, 0.90f, 0.96f, 1.0f, 210_000f, 20f),
        TunnelLightPoint(-48f, 5.8f, 0f, 0.92f, 0.97f, 1.0f, 210_000f, 20f),
        TunnelLightPoint(-48f, 5.8f, 13f, 0.90f, 0.96f, 1.0f, 210_000f, 20f),
        // North vaulted tunnel overhead white LED pools
        TunnelLightPoint(-15f, 5.8f, -36f, 0.90f, 0.96f, 1.0f, 210_000f, 20f),
        TunnelLightPoint(-5f, 5.8f, -36f, 0.92f, 0.97f, 1.0f, 210_000f, 20f),
        TunnelLightPoint(5f, 5.8f, -36f, 0.90f, 0.96f, 1.0f, 210_000f, 20f),
        // Start/finish gantry electric cyan pool + warm overpass accent
        TunnelLightPoint(48f, 6.8f, 0f, 0.15f, 0.90f, 1.0f, 230_000f, 22f),
        TunnelLightPoint(48f, 6.5f, -14f, 0.18f, 0.85f, 1.0f, 150_000f, 20f),
        TunnelLightPoint(4f, 6.7f, 36f, 1.0f, 0.84f, 0.56f, 160_000f, 22f)
    )

    val centerlinePoints: List<Vec2> by lazy { buildCenterline(128) }
    val totalLength: Float by lazy {
        var sum = 0f
        for (i in centerlinePoints.indices) {
            val a = centerlinePoints[i]
            val b = centerlinePoints[(i + 1) % centerlinePoints.size]
            sum += hypot(b.x - a.x, b.z - a.z)
        }
        sum
    }

    private fun buildCenterline(samplesPerArc: Int): List<Vec2> {
        val pts = mutableListOf<Vec2>()
        val r = CORNER_RADIUS
        val straightZMax = HALF_Z - r // 18
        val straightXMax = HALF_X - r // 30

        val stepsZ = 16
        for (i in 0 until stepsZ) {
            val t = i.toFloat() / stepsZ
            pts.add(Vec2(HALF_X, straightZMax + (-straightZMax - straightZMax) * t))
        }
        addArc(pts, straightXMax, -straightZMax, r, 0f, (-PI / 2).toFloat(), samplesPerArc / 8)
        val stepsX = 20
        for (i in 0 until stepsX) {
            val t = i.toFloat() / stepsX
            pts.add(Vec2(straightXMax + (-straightXMax - straightXMax) * t, -HALF_Z))
        }
        addArc(pts, -straightXMax, -straightZMax, r, (-PI / 2).toFloat(), (-PI).toFloat(), samplesPerArc / 8)
        for (i in 0 until stepsZ) {
            val t = i.toFloat() / stepsZ
            pts.add(Vec2(-HALF_X, -straightZMax + (straightZMax + straightZMax) * t))
        }
        addArc(pts, -straightXMax, straightZMax, r, PI.toFloat(), (PI / 2).toFloat(), samplesPerArc / 8)
        for (i in 0 until stepsX) {
            val t = i.toFloat() / stepsX
            pts.add(Vec2(-straightXMax + (straightXMax + straightXMax) * t, HALF_Z))
        }
        addArc(pts, straightXMax, straightZMax, r, (PI / 2).toFloat(), 0f, samplesPerArc / 8)
        return pts
    }

    private fun addArc(
        out: MutableList<Vec2>,
        cx: Float,
        cz: Float,
        r: Float,
        startRad: Float,
        endRad: Float,
        steps: Int
    ) {
        for (i in 0 until steps) {
            val a = startRad + (endRad - startRad) * (i.toFloat() / steps)
            out.add(Vec2(cx + cos(a) * r, cz + sin(a) * r))
        }
    }

    fun sampleClosest(x: Float, z: Float): TrackClosestSample {
        val pts = centerlinePoints
        var bestDist = Float.MAX_VALUE
        var bestIdx = 0
        var bestX = pts[0].x
        var bestZ = pts[0].z
        var bestTx = 0f
        var bestTz = -1f
        var bestSegT = 0f

        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            val abx = b.x - a.x
            val abz = b.z - a.z
            val abLenSq = abx * abx + abz * abz
            if (abLenSq < 1e-6f) continue
            val t = (((x - a.x) * abx + (z - a.z) * abz) / abLenSq).coerceIn(0f, 1f)
            val px = a.x + abx * t
            val pz = a.z + abz * t
            val d = hypot(x - px, z - pz)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
                bestX = px
                bestZ = pz
                val invLen = 1f / hypot(abx, abz)
                bestTx = abx * invLen
                bestTz = abz * invLen
                bestSegT = t
            }
        }
        val progress = ((bestIdx + bestSegT) / pts.size).coerceIn(0f, 1f)
        return TrackClosestSample(
            closestPoint = Vec2(bestX, bestZ),
            tangent = Vec2(bestTx, bestTz),
            distanceFromCenter = bestDist,
            progressAlongLoop = progress
        )
    }

    fun pointAndYawAtProgress(progress: Float): Pair<Vec2, Float> {
        val p = ((progress % 1f) + 1f) % 1f
        val pts = centerlinePoints
        val f = p * pts.size
        val idx = f.toInt() % pts.size
        val nextIdx = (idx + 1) % pts.size
        val frac = f - idx
        val a = pts[idx]
        val b = pts[nextIdx]
        val x = a.x + (b.x - a.x) * frac
        val z = a.z + (b.z - a.z) * frac
        val yaw = atan2(b.x - a.x, b.z - a.z)
        return Vec2(x, z) to yaw
    }
}
