package com.example.game.engine

import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Kotlin 4x4 column-major matrix math matching Filament / OpenGL / glTF convention.
 * Guarantees procedural rotations (wheel spin, front wheel steering, chassis pitch/roll)
 * are always applied on top of a restored base rest transform — NEVER accumulated frame over frame.
 */
object TransformMath {

    fun identity(out: FloatArray = FloatArray(16)): FloatArray {
        out.fill(0f)
        out[0] = 1f; out[5] = 1f; out[10] = 1f; out[15] = 1f
        return out
    }

    /** Multiplies column-major 4x4 matrices: out = a * b (out may not alias a or b). */
    fun multiply(a: FloatArray, b: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        for (col in 0..3) {
            val b0 = b[col * 4]
            val b1 = b[col * 4 + 1]
            val b2 = b[col * 4 + 2]
            val b3 = b[col * 4 + 3]
            out[col * 4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            out[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            out[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
        return out
    }

    fun translation(tx: Float, ty: Float, tz: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        out[12] = tx; out[13] = ty; out[14] = tz
        return out
    }

    fun scale(sx: Float, sy: Float, sz: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        out[0] = sx; out[5] = sy; out[10] = sz
        return out
    }

    fun rotationX(rad: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        val c = cos(rad); val s = sin(rad)
        out[5] = c; out[6] = s
        out[9] = -s; out[10] = c
        return out
    }

    fun rotationY(rad: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        val c = cos(rad); val s = sin(rad)
        out[0] = c; out[2] = -s
        out[8] = s; out[10] = c
        return out
    }

    fun rotationZ(rad: Float, out: FloatArray = FloatArray(16)): FloatArray {
        identity(out)
        val c = cos(rad); val s = sin(rad)
        out[0] = c; out[1] = s
        out[4] = -s; out[5] = c
        return out
    }

    /**
     * Composes world transform for a vehicle root: T(x,y,z) * Ry(yaw) * Rx(pitch) * Rz(roll) * S(scale).
     */
    fun composeVehicleRoot(
        x: Float, y: Float, z: Float,
        yawRad: Float, pitchRad: Float, rollRad: Float,
        uniformScale: Float,
        out: FloatArray = FloatArray(16)
    ): FloatArray {
        val t = translation(x, y, z)
        val ry = rotationY(yawRad)
        val rx = rotationX(pitchRad)
        val rz = rotationZ(rollRad)
        val sc = scale(uniformScale, uniformScale, uniformScale)
        val m1 = multiply(t, ry)
        val m2 = multiply(m1, rx)
        val m3 = multiply(m2, rz)
        return multiply(m3, sc, out)
    }

    /**
     * Composes prop transform with a local child offset that centers Kenney's exported mesh origin:
     * T(wx, wy, wz) * Ry(yaw) * S(scale) * T(localOffsetX, localOffsetY, localOffsetZ).
     */
    fun composePropTransform(
        wx: Float, wy: Float, wz: Float,
        yawRad: Float, uniformScale: Float,
        localOffsetX: Float, localOffsetY: Float, localOffsetZ: Float,
        out: FloatArray = FloatArray(16)
    ): FloatArray {
        val tw = translation(wx, wy, wz)
        val ry = rotationY(yawRad)
        val sc = scale(uniformScale, uniformScale, uniformScale)
        val tl = translation(localOffsetX, localOffsetY, localOffsetZ)
        val m1 = multiply(tw, ry)
        val m2 = multiply(m1, sc)
        return multiply(m2, tl, out)
    }

    /**
     * Applies procedural steering (yaw around local +Y) and wheel spin (pitch around local +X)
     * strictly on top of the immutable [restPose] matrix so rotation NEVER accumulates drift.
     *
     * Note: Kenney car wheels pivot at their own origin (0,0,0) and translate via [restPose].
     * So we compute: restPose * Ry(steerRad) * Rx(spinRad).
     */
    fun applyWheelPoseOverRest(
        restPose: FloatArray,
        steerRad: Float,
        spinRad: Float,
        out: FloatArray = FloatArray(16)
    ): FloatArray {
        val ry = rotationY(steerRad)
        val rx = rotationX(spinRad)
        val delta = multiply(ry, rx)
        return multiply(restPose, delta, out)
    }

    /**
     * Applies chassis suspension tilt (pitch/roll) strictly on top of the immutable [restPose].
     */
    fun applyBodyTiltOverRest(
        restPose: FloatArray,
        pitchRad: Float,
        rollRad: Float,
        out: FloatArray = FloatArray(16)
    ): FloatArray {
        val rx = rotationX(pitchRad)
        val rz = rotationZ(rollRad)
        val delta = multiply(rx, rz)
        return multiply(restPose, delta, out)
    }
}
