package com.example.engine

import com.example.voxel.VoxelWorld
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * First-person player controller with independent X/Y/Z swept AABB collision,
 * responsive gravity, jump arc, walking head-bob, and Fly Mode.
 */
class PlayerController {
    var x = 0.5f
    var y = 16.0f
    var z = 0.5f
    var yaw = 0f       // degrees, 0 looks down -Z
    var pitch = -8f    // degrees, clamped [-88, 88]

    var vx = 0f
    var vy = 0f
    var vz = 0f

    var onGround = false
    var isFlying = false
    var bobPhase = 0f
    var bobAmount = 0f

    // Player AABB half-width and height (feet at y, eyes at y + EYE_HEIGHT)
    private val halfWidth = 0.28f
    private val height = 1.72f
    val eyeHeight = 1.56f

    // Input state updated from UI thread
    @Volatile var moveForward = 0f
    @Volatile var moveStrafe = 0f
    @Volatile var jumpHeld = false
    @Volatile var descendHeld = false

    private var stepAccum = 0f
    private var wasOnGround = false

    fun setSpawn(pos: com.example.voxel.Vec3f) {
        x = pos.x
        y = pos.y
        z = pos.z
        vx = 0f
        vy = 0f
        vz = 0f
        onGround = false
    }

    fun applyLookDelta(deltaYawDeg: Float, deltaPitchDeg: Float) {
        yaw = (yaw + deltaYawDeg) % 360f
        pitch = (pitch + deltaPitchDeg).coerceIn(-88f, 88f)
    }

    fun getEyePosition(): Triple<Float, Float, Float> {
        val bobY = sin(bobPhase) * 0.055f * bobAmount
        return Triple(x, y + eyeHeight + bobY, z)
    }

    fun getForwardVector(): Triple<Float, Float, Float> {
        val yawRad = Math.toRadians(yaw.toDouble())
        val pitchRad = Math.toRadians(pitch.toDouble())
        val cosP = cos(pitchRad).toFloat()
        val fx = (sin(yawRad) * cosP).toFloat()
        val fy = sin(pitchRad).toFloat()
        val fz = (-cos(yawRad) * cosP).toFloat()
        return Triple(fx, fy, fz)
    }

    fun overlapsBlock(bx: Int, by: Int, bz: Int): Boolean {
        val minX = x - halfWidth
        val maxX = x + halfWidth
        val minY = y
        val maxY = y + height
        val minZ = z - halfWidth
        val maxZ = z + halfWidth
        return maxX > bx && minX < bx + 1 &&
            maxY > by && minY < by + 1 &&
            maxZ > bz && minZ < bz + 1
    }

    /** Returns true if a footstep sound should be played on this tick. */
    fun update(dt: Float, world: VoxelWorld): Boolean {
        val yawRad = Math.toRadians(yaw.toDouble())
        val forwardX = sin(yawRad).toFloat()
        val forwardZ = -cos(yawRad).toFloat()
        val rightX = cos(yawRad).toFloat()
        val rightZ = sin(yawRad).toFloat()

        val speed = if (isFlying) 9.8f else 5.2f
        val moveX = forwardX * moveForward + rightX * moveStrafe
        val moveZ = forwardZ * moveForward + rightZ * moveStrafe
        val mag = kotlin.math.sqrt(moveX * moveX + moveZ * moveZ)
        val targetVx = if (mag > 0.001f) (moveX / maxOf(1f, mag)) * speed else 0f
        val targetVz = if (mag > 0.001f) (moveZ / maxOf(1f, mag)) * speed else 0f

        val accel = if (isFlying || onGround) 16f else 7.5f
        val blend = (accel * dt).coerceIn(0f, 1f)
        vx += (targetVx - vx) * blend
        vz += (targetVz - vz) * blend

        if (isFlying) {
            val targetVy = when {
                jumpHeld && !descendHeld -> 7.0f
                descendHeld && !jumpHeld -> -7.0f
                else -> 0f
            }
            vy += (targetVy - vy) * (12f * dt).coerceIn(0f, 1f)
            onGround = false
        } else {
            // Check if submerged in water for gentle buoyancy
            val inWater = world.getBlock(floor(x).toInt(), floor(y + 0.5f).toInt(), floor(z).toInt()).isWater
            if (inWater) {
                vy -= 8.0f * dt
                vy = vy.coerceAtLeast(-2.6f)
                if (jumpHeld) {
                    vy = 4.2f
                }
            } else {
                if (jumpHeld && onGround) {
                    vy = 8.4f
                    onGround = false
                }
                vy -= 23.0f * dt
                vy = vy.coerceAtLeast(-28f)
            }
        }

        // Independent axis sweeps prevent corner snagging
        moveAxisX(world, vx * dt)
        moveAxisZ(world, vz * dt)
        val prevOnGround = onGround
        moveAxisY(world, vy * dt)
        wasOnGround = prevOnGround

        // Head-bob & footstep rhythm
        val horizSpeed = kotlin.math.sqrt(vx * vx + vz * vz)
        val shouldBob = onGround && !isFlying && horizSpeed > 0.45f
        val targetBob = if (shouldBob) (horizSpeed / 5.2f).coerceIn(0f, 1f) else 0f
        bobAmount += (targetBob - bobAmount) * (10f * dt).coerceIn(0f, 1f)
        var triggerStep = false
        if (shouldBob) {
            bobPhase += dt * (6.2f + horizSpeed * 0.9f)
            stepAccum += dt * horizSpeed
            if (stepAccum >= 2.25f) {
                stepAccum = 0f
                triggerStep = true
            }
        } else if (abs(bobAmount) < 0.02f) {
            bobPhase = 0f
            stepAccum = 1.6f
        }

        return triggerStep
    }

    private fun moveAxisX(world: VoxelWorld, delta: Float) {
        if (delta == 0f) return
        val nx = x + delta
        if (!collides(world, nx, y, z)) {
            x = nx
        } else {
            vx = 0f
        }
    }

    private fun moveAxisZ(world: VoxelWorld, delta: Float) {
        if (delta == 0f) return
        val nz = z + delta
        if (!collides(world, x, y, nz)) {
            z = nz
        } else {
            vz = 0f
        }
    }

    private fun moveAxisY(world: VoxelWorld, delta: Float) {
        if (delta == 0f) return
        val ny = y + delta
        if (!collides(world, x, ny, z)) {
            y = ny
            onGround = false
        } else {
            if (delta < 0f) {
                // Snap feet cleanly to top of block underneath
                y = floor(y - 0.001f) + 0.0005f
                if (collides(world, x, y, z)) {
                    y = floor(y) + 1.0005f
                }
                onGround = true
            } else {
                y = floor(y + height + delta) - height - 0.001f
            }
            vy = 0f
        }
    }

    private fun collides(world: VoxelWorld, px: Float, py: Float, pz: Float): Boolean {
        val minX = floor(px - halfWidth).toInt()
        val maxX = floor(px + halfWidth).toInt()
        val minY = floor(py).toInt()
        val maxY = floor(py + height).toInt()
        val minZ = floor(pz - halfWidth).toInt()
        val maxZ = floor(pz + halfWidth).toInt()

        for (bx in minX..maxX) {
            for (by in minY..maxY) {
                for (bz in minZ..maxZ) {
                    if (world.getBlock(bx, by, bz).isSolid) {
                        return true
                    }
                }
            }
        }
        return false
    }
}
