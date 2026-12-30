package com.example.voxel

import kotlin.math.abs
import kotlin.math.floor

data class RayHit(
    val blockX: Int,
    val blockY: Int,
    val blockZ: Int,
    val normalX: Int,
    val normalY: Int,
    val normalZ: Int,
    val block: BlockType,
)

/**
 * Exact 3D DDA voxel traversal (Amanatides & Woo) from the camera crosshair.
 * Returns the first solid (or non-water interactable) block and hit face normal.
 */
object VoxelRaycaster {
    fun raycast(
        world: VoxelWorld,
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float = 6.0f,
    ): RayHit? {
        var x = floor(ox).toInt()
        var y = floor(oy).toInt()
        var z = floor(oz).toInt()

        val stepX = if (dx > 0f) 1 else if (dx < 0f) -1 else 0
        val stepY = if (dy > 0f) 1 else if (dy < 0f) -1 else 0
        val stepZ = if (dz > 0f) 1 else if (dz < 0f) -1 else 0

        val tDeltaX = if (stepX != 0) abs(1f / dx) else Float.MAX_VALUE
        val tDeltaY = if (stepY != 0) abs(1f / dy) else Float.MAX_VALUE
        val tDeltaZ = if (stepZ != 0) abs(1f / dz) else Float.MAX_VALUE

        var tMaxX = when {
            stepX > 0 -> (x + 1 - ox) * tDeltaX
            stepX < 0 -> (ox - x) * tDeltaX
            else -> Float.MAX_VALUE
        }
        var tMaxY = when {
            stepY > 0 -> (y + 1 - oy) * tDeltaY
            stepY < 0 -> (oy - y) * tDeltaY
            else -> Float.MAX_VALUE
        }
        var tMaxZ = when {
            stepZ > 0 -> (z + 1 - oz) * tDeltaZ
            stepZ < 0 -> (oz - z) * tDeltaZ
            else -> Float.MAX_VALUE
        }

        var nx = 0
        var ny = 0
        var nz = 0
        var dist = 0f

        var steps = 0
        while (dist <= maxDist && steps < 64) {
            steps++
            val block = world.getBlock(x, y, z)
            if (block != BlockType.AIR && !block.isWater) {
                return RayHit(x, y, z, nx, ny, nz, block)
            }

            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    x += stepX
                    dist = tMaxX
                    tMaxX += tDeltaX
                    nx = -stepX; ny = 0; nz = 0
                } else {
                    z += stepZ
                    dist = tMaxZ
                    tMaxZ += tDeltaZ
                    nx = 0; ny = 0; nz = -stepZ
                }
            } else {
                if (tMaxY < tMaxZ) {
                    y += stepY
                    dist = tMaxY
                    tMaxY += tDeltaY
                    nx = 0; ny = -stepY; nz = 0
                } else {
                    z += stepZ
                    dist = tMaxZ
                    tMaxZ += tDeltaZ
                    nx = 0; ny = 0; nz = -stepZ
                }
            }
        }
        return null
    }
}
