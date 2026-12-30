package com.example.voxel

import kotlin.math.floor

/** Fast deterministic seeded value noise and fractional Brownian motion. */
class SeededNoise(private val seed: Int) {

    fun hash2D(x: Int, z: Int): Float {
        var h = x * 374761393 + z * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
    }

    fun hash3D(x: Int, y: Int, z: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
    }

    private fun fade(t: Float): Float = t * t * (3f - 2f * t)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun value2D(x: Float, z: Float): Float {
        val xi = floor(x).toInt()
        val zi = floor(z).toInt()
        val xf = fade(x - xi)
        val zf = fade(z - zi)

        val n00 = hash2D(xi, zi)
        val n10 = hash2D(xi + 1, zi)
        val n01 = hash2D(xi, zi + 1)
        val n11 = hash2D(xi + 1, zi + 1)

        val nx0 = lerp(n00, n10, xf)
        val nx1 = lerp(n01, n11, xf)
        return lerp(nx0, nx1, zf)
    }

    fun fbm2D(x: Float, z: Float, octaves: Int = 3): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += value2D(x * freq, z * freq) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.02f
        }
        return if (norm > 0f) sum / norm else 0f
    }

    fun value3D(x: Float, y: Float, z: Float): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val zi = floor(z).toInt()
        val xf = fade(x - xi)
        val yf = fade(y - yi)
        val zf = fade(z - zi)

        val n000 = hash3D(xi, yi, zi)
        val n100 = hash3D(xi + 1, yi, zi)
        val n010 = hash3D(xi, yi + 1, zi)
        val n110 = hash3D(xi + 1, yi + 1, zi)
        val n001 = hash3D(xi, yi, zi + 1)
        val n101 = hash3D(xi + 1, yi, zi + 1)
        val n011 = hash3D(xi, yi + 1, zi + 1)
        val n111 = hash3D(xi + 1, yi + 1, zi + 1)

        val nx00 = lerp(n000, n100, xf)
        val nx10 = lerp(n010, n110, xf)
        val nx01 = lerp(n001, n101, xf)
        val nx11 = lerp(n011, n111, xf)

        val nxy0 = lerp(nx00, nx10, yf)
        val nxy1 = lerp(nx01, nx11, yf)

        return lerp(nxy0, nxy1, zf)
    }
}
