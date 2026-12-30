package com.example.voxel

import kotlin.random.Random

/** Lightweight 3D pixel debris burst system triggered on block break/place. */
class ParticleSystem(private val maxParticles: Int = 180) {
    private class Particle {
        var active = false
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vy = 0f; var vz = 0f
        var r = 1f; var g = 1f; var b = 1f
        var size = 0.14f
        var life = 0f
        var maxLife = 0.5f
    }

    private val pool = Array(maxParticles) { Particle() }
    private val rng = Random(42)

    // Pre-allocated vertex buffer: 6 floats/vertex (x, y, z, r, g, b), 6 verts/quad billboard or mini-box
    // Using 36 verts per mini cube -> 6 * 36 = 216 floats per particle max
    val vertexData = FloatArray(maxParticles * 36 * 6)
    var activeVertexCount = 0
        private set

    fun spawnBurst(bx: Int, by: Int, bz: Int, argb: Int, count: Int = 14) {
        val baseR = ((argb shr 16) and 0xFF) / 255f
        val baseG = ((argb shr 8) and 0xFF) / 255f
        val baseB = (argb and 0xFF) / 255f

        var spawned = 0
        for (p in pool) {
            if (p.active) continue
            p.active = true
            p.x = bx + 0.18f + rng.nextFloat() * 0.64f
            p.y = by + 0.18f + rng.nextFloat() * 0.64f
            p.z = bz + 0.18f + rng.nextFloat() * 0.64f
            p.vx = (rng.nextFloat() - 0.5f) * 4.4f
            p.vy = 1.6f + rng.nextFloat() * 3.4f
            p.vz = (rng.nextFloat() - 0.5f) * 4.4f
            val shade = 0.78f + rng.nextFloat() * 0.32f
            p.r = (baseR * shade).coerceIn(0f, 1f)
            p.g = (baseG * shade).coerceIn(0f, 1f)
            p.b = (baseB * shade).coerceIn(0f, 1f)
            p.size = 0.07f + rng.nextFloat() * 0.07f
            p.maxLife = 0.32f + rng.nextFloat() * 0.30f
            p.life = p.maxLife
            spawned++
            if (spawned >= count) break
        }
    }

    fun update(dt: Float) {
        var offset = 0
        for (p in pool) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.vy -= 14.5f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt

            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val s = p.size * (0.4f + 0.6f * t)
            offset = emitMiniCube(offset, p.x, p.y, p.z, s, p.r, p.g, p.b)
        }
        activeVertexCount = offset / 6
    }

    private fun emitMiniCube(
        startOffset: Int,
        cx: Float, cy: Float, cz: Float,
        s: Float,
        r: Float, g: Float, b: Float,
    ): Int {
        var o = startOffset
        val x0 = cx - s; val x1 = cx + s
        val y0 = cy - s; val y1 = cy + s
        val z0 = cz - s; val z1 = cz + s

        // 6 faces * 2 triangles * 3 verts
        fun tri(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, dx: Float, dy: Float, dz: Float, shade: Float) {
            val cr = r * shade; val cg = g * shade; val cb = b * shade
            vertexData[o++] = ax; vertexData[o++] = ay; vertexData[o++] = az; vertexData[o++] = cr; vertexData[o++] = cg; vertexData[o++] = cb
            vertexData[o++] = bx; vertexData[o++] = by; vertexData[o++] = bz; vertexData[o++] = cr; vertexData[o++] = cg; vertexData[o++] = cb
            vertexData[o++] = dx; vertexData[o++] = dy; vertexData[o++] = dz; vertexData[o++] = cr; vertexData[o++] = cg; vertexData[o++] = cb
        }

        // +Y
        tri(x0, y1, z1, x1, y1, z1, x1, y1, z0, 1.0f)
        tri(x0, y1, z1, x1, y1, z0, x0, y1, z0, 1.0f)
        // -Y
        tri(x0, y0, z0, x1, y0, z0, x1, y0, z1, 0.58f)
        tri(x0, y0, z0, x1, y0, z1, x0, y0, z1, 0.58f)
        // +X
        tri(x1, y0, z1, x1, y0, z0, x1, y1, z0, 0.86f)
        tri(x1, y0, z1, x1, y1, z0, x1, y1, z1, 0.86f)
        // -X
        tri(x0, y0, z0, x0, y0, z1, x0, y1, z1, 0.80f)
        tri(x0, y0, z0, x0, y1, z1, x0, y1, z0, 0.80f)
        // +Z
        tri(x0, y0, z1, x1, y0, z1, x1, y1, z1, 0.78f)
        tri(x0, y0, z1, x1, y1, z1, x0, y1, z1, 0.78f)
        // -Z
        tri(x1, y0, z0, x0, y0, z0, x0, y1, z0, 0.72f)
        tri(x1, y0, z0, x0, y1, z0, x1, y1, z0, 0.72f)
        return o
    }
}
