package com.example

import com.example.game.engine.ControlInput
import com.example.game.engine.RacePhysicsEngine
import com.example.game.engine.TransformMath
import com.example.game.model.CarCatalog
import com.example.game.model.CarUpgrades
import com.example.game.model.TrackDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

class AssetAndPhysicsTest {

    @Test
    fun wheelAndBodyTransformsNeverAccumulateDrift() {
        val restWheel = TransformMath.translation(0.3f, 0.3f, 0.66f)
        val out = FloatArray(16)
        var spin = 0f
        repeat(10_000) { i ->
            spin = (spin + 0.17f) % (2f * PI.toFloat())
            val steer = if (i % 2 == 0) 0.35f else -0.35f
            TransformMath.applyWheelPoseOverRest(restWheel, steer, spin, out)
            assertEquals(0.3f, out[12], 1e-5f)
            assertEquals(0.3f, out[13], 1e-5f)
            assertEquals(0.66f, out[14], 1e-5f)
            val c0 = hypot(out[0], hypot(out[1], out[2]))
            val c1 = hypot(out[4], hypot(out[5], out[6]))
            val c2 = hypot(out[8], hypot(out[9], out[10]))
            assertEquals(1.0f, c0, 1e-4f)
            assertEquals(1.0f, c1, 1e-4f)
            assertEquals(1.0f, c2, 1e-4f)
        }
    }

    @Test
    fun trackLoopIsClosedAndVolumetricModulesDefined() {
        val pts = TrackDefinition.centerlinePoints
        assertTrue("Track centerline must have many samples", pts.size >= 64)
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            val segLen = hypot(b.x - a.x, b.z - a.z)
            assertTrue("Track segment gap detected at $i: $segLen", segLen < 8.0f)
        }
        assertEquals(7, TrackDefinition.highwayGlbPaths.size)
        assertTrue(TrackDefinition.highwayGlbPaths.any { it.endsWith("highway_tunnels.glb") })
        assertTrue(TrackDefinition.highwayGlbPaths.any { it.endsWith("highway_bridges_gantry.glb") })
        assertTrue(TrackDefinition.highwayGlbPaths.any { it.endsWith("highway_guardrails.glb") })
        assertTrue(TrackDefinition.circuitPointLights.size >= 6)
        assertTrue("Car barrier width must keep body inside physical 6.85m Jersey wall", TrackDefinition.BARRIER_HALF_WIDTH < 6.2f)
    }

    @Test
    fun playerAcceleratesAlongStartStraightAfterCountdown() {
        val car = CarCatalog.cars.first()
        val rivals = CarCatalog.cars.drop(1).take(2)
        val engine = RacePhysicsEngine(car, CarUpgrades(), 0L, rivals)
        val startZ = engine.player.z

        repeat(210) {
            engine.step(0.016f, ControlInput(throttle = true), 60)
        }
        repeat(60) {
            engine.step(0.016f, ControlInput(throttle = true), 60)
        }
        assertTrue("Car must accelerate along -Z on East start straight", engine.player.z < startZ - 3.0f)
        assertTrue("Car speed must be positive", engine.player.speedMps > 5.0f)
        assertTrue("Body pitch & roll must stay finite and bounded", abs(engine.player.bodyPitchRad) < 0.2f)
    }

    @Test
    fun catalogDefinesFiveValidCarsAndEscalatingUpgrades() {
        assertEquals(5, CarCatalog.cars.size)
        assertEquals("nfs/cars/supercar_nfs_lod0.glb", CarCatalog.SUPERCAR_GLB)
        assertEquals("nfs/cars/supercar_nfs_lod1.glb", CarCatalog.SUPERCAR_LOD1_GLB)
        assertEquals("nfs/cars/supercar_nfs_lod2.glb", CarCatalog.SUPERCAR_LOD2_GLB)
        CarCatalog.cars.forEach { car ->
            assertTrue(car.glbAssetPath.endsWith(".glb"))
            assertTrue(car.modelScale > 0.5f)
        }
        assertTrue(CarUpgrades.upgradeCost(0) < CarUpgrades.upgradeCost(1))
        assertTrue(CarUpgrades.upgradeCost(1) < CarUpgrades.upgradeCost(4))
    }
}
