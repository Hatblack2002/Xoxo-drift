package com.example.game.engine

import com.example.game.model.CarSpec
import com.example.game.model.CarUpgrades
import com.example.game.model.RaceHudState
import com.example.game.model.RaceResult
import com.example.game.model.TrackDefinition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class ControlInput(
    val throttle: Boolean = false,
    val brake: Boolean = false,
    val steerLeft: Boolean = false,
    val steerRight: Boolean = false,
    val boost: Boolean = false
)

data class CarBodyState(
    var x: Float,
    var z: Float,
    var vx: Float = 0f,
    var vz: Float = 0f,
    var yawRad: Float = TrackDefinition.START_YAW_RAD,
    var steerVisualRad: Float = 0f,
    var wheelSpinRad: Float = 0f,
    var bodyPitchRad: Float = 0f,
    var bodyRollRad: Float = 0f,
    var progress: Float = 0f,
    var lastProgress: Float = 0f,
    var checkpointPassed: Boolean = false,
    var lap: Int = 1,
    var finished: Boolean = false,
    var finishTimeMs: Long = 0L,
    var isDrifting: Boolean = false,
    var speedMps: Float = 0f,
    var impactedThisFrame: Boolean = false
) {
    val totalRaceDistance: Float
        get() = (lap - 1) + progress
}

data class AiRivalState(
    val spec: CarSpec,
    val body: CarBodyState,
    val targetProgressSpeed: Float,
    val lateralOffset: Float
)

/**
 * Pure Kotlin arcade-drift physics simulation decoupled from Android / Filament so it can
 * be unit tested headlessly on the JVM and ticked smoothly at 60 Hz.
 */
class RacePhysicsEngine(
    private val playerCar: CarSpec,
    private val playerUpgrades: CarUpgrades,
    private val previousBestMs: Long,
    rivalCars: List<CarSpec>
) {
    val player = CarBodyState(
        x = TrackDefinition.START_X + 2.4f,
        z = TrackDefinition.START_Z,
        yawRad = TrackDefinition.START_YAW_RAD
    )

    val rivals: List<AiRivalState> = rivalCars.take(2).mapIndexed { idx, spec ->
        val lateral = if (idx == 0) -2.4f else 0.0f
        val zStart = if (idx == 0) TrackDefinition.START_Z else TrackDefinition.START_Z + 4.8f
        AiRivalState(
            spec = spec,
            body = CarBodyState(
                x = TrackDefinition.START_X + lateral,
                z = zStart,
                yawRad = TrackDefinition.START_YAW_RAD
            ),
            targetProgressSpeed = if (idx == 0) 0.072f else 0.066f,
            lateralOffset = if (idx == 0) -1.9f else 1.8f
        )
    }

    private var elapsedMs: Long = 0L
    private var countdownAccumSec: Float = 3.2f
    private var nitroCharge: Float = 1.0f
    private var driftCombo: Int = 0
    private var totalDriftScore: Int = 0
    private var driftDecayTimer: Float = 0f
    private var isPaused: Boolean = false
    private var finishedResult: RaceResult? = null
    private var wrongWay: Boolean = false
    private var isBoosting: Boolean = false

    val isRacingActive: Boolean
        get() = countdownAccumSec <= 0f && !isPaused && finishedResult == null

    fun setPaused(paused: Boolean) {
        if (finishedResult == null) isPaused = paused
    }

    fun step(dtRaw: Float, input: ControlInput, fps: Int): RaceHudState {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        player.impactedThisFrame = false

        if (isPaused || finishedResult != null) {
            return snapshotHud(fps)
        }

        if (countdownAccumSec > 0f) {
            countdownAccumSec = (countdownAccumSec - dt).coerceAtLeast(0f)
            return snapshotHud(fps)
        }

        elapsedMs += (dt * 1000f).toLong()
        stepPlayer(dt, input)
        stepRivals(dt)
        checkCarToCarContacts()
        checkFinish()
        return snapshotHud(fps)
    }

    private fun stepPlayer(dt: Float, input: ControlInput) {
        val maxSpeed = playerCar.maxSpeedMps(playerUpgrades)
        val accel = playerCar.accelMps2(playerUpgrades)
        val steerRate = playerCar.steerRateRad(playerUpgrades)
        val driftGrip = playerCar.driftGripFactor(playerUpgrades)

        val fwdX = sin(player.yawRad)
        val fwdZ = cos(player.yawRad)
        val rightX = cos(player.yawRad)
        val rightZ = -sin(player.yawRad)

        val forwardSpeed = player.vx * fwdX + player.vz * fwdZ
        val lateralSpeed = player.vx * rightX + player.vz * rightZ

        // Steer target & smooth wheel visual
        val steerDir = (if (input.steerLeft) 1f else 0f) - (if (input.steerRight) 1f else 0f)
        val targetWheelVisual = steerDir * 0.45f
        player.steerVisualRad += (targetWheelVisual - player.steerVisualRad) * (10f * dt).coerceAtMost(1f)

        // Turning scales with speed and flips in reverse
        val speedFactor = (abs(forwardSpeed) / 10f).coerceIn(0.25f, 1.0f)
        val dirSign = if (forwardSpeed >= -0.5f) 1f else -1f
        val yawDelta = steerDir * steerRate * speedFactor * dirSign * dt
        player.yawRad += yawDelta

        // Nitro boost
        val wantBoost = input.boost && nitroCharge > 0.05f && (input.throttle || forwardSpeed > 4f)
        isBoosting = wantBoost
        val boostMult = if (wantBoost) {
            nitroCharge = (nitroCharge - 0.34f * dt).coerceAtLeast(0f)
            1.30f
        } else {
            nitroCharge = (nitroCharge + 0.06f * dt).coerceAtMost(1f)
            1f
        }

        // Track surface check (off-road slows slightly)
        val sample = TrackDefinition.sampleClosest(player.x, player.z)
        val onOffRoad = sample.distanceFromCenter > TrackDefinition.ROAD_HALF_WIDTH
        val surfaceFactor = if (onOffRoad) 0.72f else 1.0f

        var newFwd = forwardSpeed
        if (input.throttle) {
            newFwd += accel * boostMult * surfaceFactor * dt
        }
        if (input.brake) {
            if (newFwd > 1.5f) {
                newFwd -= accel * 1.45f * dt
            } else {
                newFwd -= accel * 0.65f * dt
            }
        }
        // Natural rolling resistance
        newFwd *= (1f - (if (onOffRoad) 1.6f else 0.55f) * dt).coerceIn(0f, 1f)
        newFwd = newFwd.coerceIn(-12f, maxSpeed * boostMult * surfaceFactor)

        // Lateral friction — tuned for juicy controllable arcade drifting
        val lateralDamp = if (abs(steerDir) > 0f && abs(newFwd) > 12f) {
            2.6f + driftGrip * 1.4f
        } else {
            6.5f
        }
        val newLat = lateralSpeed * (1f - lateralDamp * dt).coerceIn(0f, 1f)

        // Reconstruct world velocity in updated heading frame
        val nfx = sin(player.yawRad)
        val nfz = cos(player.yawRad)
        val nrx = cos(player.yawRad)
        val nrz = -sin(player.yawRad)
        player.vx = nfx * newFwd + nrx * newLat
        player.vz = nfz * newFwd + nrz * newLat

        player.x += player.vx * dt
        player.z += player.vz * dt
        player.speedMps = hypot(player.vx, player.vz)

        // Wall containment relative to track barrier
        val postSample = TrackDefinition.sampleClosest(player.x, player.z)
        if (postSample.distanceFromCenter > TrackDefinition.BARRIER_HALF_WIDTH) {
            val nx = (player.x - postSample.closestPoint.x) / postSample.distanceFromCenter
            val nz = (player.z - postSample.closestPoint.z) / postSample.distanceFromCenter
            player.x = postSample.closestPoint.x + nx * TrackDefinition.BARRIER_HALF_WIDTH
            player.z = postSample.closestPoint.z + nz * TrackDefinition.BARRIER_HALF_WIDTH
            val vn = player.vx * nx + player.vz * nz
            if (vn > 0f) {
                player.vx -= 1.35f * vn * nx
                player.vz -= 1.35f * vn * nz
                player.vx *= 0.86f
                player.vz *= 0.86f
                if (vn > 3.5f) player.impactedThisFrame = true
            }
        }

        // Wrong way detection
        val dot = nfx * postSample.tangent.x + nfz * postSample.tangent.z
        wrongWay = dot < -0.35f && player.speedMps > 3f

        // Drift detection & nitro recharge
        val slip = abs(newLat)
        player.isDrifting = slip > 3.2f && player.speedMps > 11f && !onOffRoad
        if (player.isDrifting) {
            val gain = ((slip * dt * 22f).toInt()).coerceAtLeast(1)
            driftCombo += gain
            driftDecayTimer = 1.4f
            nitroCharge = (nitroCharge + 0.14f * dt).coerceAtMost(1f)
        } else if (driftCombo > 0) {
            driftDecayTimer -= dt
            if (driftDecayTimer <= 0f) {
                totalDriftScore += driftCombo
                driftCombo = 0
            }
        }

        // Wheel spin accumulation wrapped in [0, 2*PI) + non-accumulating pitch/roll targets
        val wheelRadius = 0.3f * playerCar.modelScale
        player.wheelSpinRad = (player.wheelSpinRad + (newFwd / wheelRadius) * dt) % (2f * PI.toFloat())
        val targetPitch = if (input.throttle) -0.045f else if (input.brake && newFwd > 2f) 0.055f else 0f
        val targetRoll = (-steerDir * (player.speedMps / 40f).coerceIn(0f, 1f)) * 0.065f
        player.bodyPitchRad += (targetPitch - player.bodyPitchRad) * (8f * dt).coerceAtMost(1f)
        player.bodyRollRad += (targetRoll - player.bodyRollRad) * (8f * dt).coerceAtMost(1f)

        updateLapProgress(player, postSample.progressAlongLoop)
    }

    private fun stepRivals(dt: Float) {
        rivals.forEach { rival ->
            val b = rival.body
            if (b.finished) return@forEach
            val nextP = (b.progress + rival.targetProgressSpeed * dt)
            val wrappedP = nextP % 1f
            val (centerPt, tangentYaw) = TrackDefinition.pointAndYawAtProgress(wrappedP)
            val rightX = cos(tangentYaw)
            val rightZ = -sin(tangentYaw)
            val tx = centerPt.x + rightX * rival.lateralOffset
            val tz = centerPt.z + rightZ * rival.lateralOffset
            val dx = tx - b.x
            val dz = tz - b.z
            val speed = hypot(dx, dz) / dt.coerceAtLeast(0.001f)
            b.x = tx
            b.z = tz
            b.vx = dx / dt.coerceAtLeast(0.001f)
            b.vz = dz / dt.coerceAtLeast(0.001f)
            b.yawRad = atan2(dx, dz)
            b.speedMps = speed
            val wheelRadius = 0.3f * rival.spec.modelScale
            b.wheelSpinRad = (b.wheelSpinRad + (speed / wheelRadius) * dt) % (2f * PI.toFloat())
            updateLapProgress(b, wrappedP)
        }
    }

    private fun checkCarToCarContacts() {
        val minDist = 2.65f
        rivals.forEach { rival ->
            val dx = player.x - rival.body.x
            val dz = player.z - rival.body.z
            val d = hypot(dx, dz)
            if (d in 0.01f..minDist) {
                val nx = dx / d
                val nz = dz / d
                val push = (minDist - d) * 0.7f
                player.x += nx * push
                player.z += nz * push
                player.vx += nx * 3.5f
                player.vz += nz * 3.5f
                player.impactedThisFrame = true
            }
        }
    }

    private fun updateLapProgress(body: CarBodyState, newProgress: Float) {
        body.lastProgress = body.progress
        body.progress = newProgress
        if (newProgress in 0.40f..0.70f) {
            body.checkpointPassed = true
        }
        // Crossed start/finish line forward after hitting mid-lap checkpoint
        if (body.checkpointPassed && body.lastProgress > 0.80f && newProgress < 0.20f) {
            body.checkpointPassed = false
            body.lap += 1
            if (body.lap > TrackDefinition.TOTAL_LAPS && !body.finished) {
                body.finished = true
                body.finishTimeMs = elapsedMs
                body.lap = TrackDefinition.TOTAL_LAPS
            }
        }
    }

    private fun checkFinish() {
        if (player.finished && finishedResult == null) {
            if (driftCombo > 0) {
                totalDriftScore += driftCombo
                driftCombo = 0
            }
            val pos = computePosition()
            val posReward = when (pos) {
                1 -> 420
                2 -> 250
                else -> 140
            }
            val driftReward = (totalDriftScore / 8).coerceAtMost(300)
            val finishBonus = 80
            val isNewBest = previousBestMs == 0L || elapsedMs < previousBestMs
            finishedResult = RaceResult(
                position = pos,
                totalRacers = 1 + rivals.size,
                raceTimeMs = elapsedMs,
                isNewBest = isNewBest,
                driftScore = totalDriftScore,
                positionReward = posReward,
                driftReward = driftReward,
                finishBonus = finishBonus,
                totalCoinsEarned = posReward + driftReward + finishBonus
            )
        }
    }

    private fun computePosition(): Int {
        val playerDist = player.totalRaceDistance
        val ahead = rivals.count { it.body.totalRaceDistance > playerDist }
        return 1 + ahead
    }

    private fun snapshotHud(fps: Int): RaceHudState {
        val cd = if (countdownAccumSec <= 0f) 0 else kotlin.math.ceil(countdownAccumSec).toInt()
        return RaceHudState(
            countdownSec = cd,
            speedKmh = (player.speedMps * 4.2f).toInt().coerceIn(0, 260),
            lap = player.lap.coerceIn(1, TrackDefinition.TOTAL_LAPS),
            totalLaps = TrackDefinition.TOTAL_LAPS,
            position = computePosition(),
            totalRacers = 1 + rivals.size,
            raceTimeMs = elapsedMs,
            nitroCharge = nitroCharge,
            isBoosting = isBoosting,
            isDrifting = player.isDrifting,
            driftCombo = driftCombo,
            totalDriftScore = totalDriftScore + driftCombo,
            wrongWay = wrongWay,
            isPaused = isPaused,
            fps = fps,
            finishedResult = finishedResult,
            playerX = player.x,
            playerZ = player.z,
            playerYawRad = player.yawRad,
            rivalPositions = rivals.map { it.body.x to it.body.z }
        )
    }
}
