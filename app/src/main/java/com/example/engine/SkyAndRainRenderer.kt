package com.example.engine

import android.opengl.GLES20
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Renders the procedural gradient sky dome, sun/moon glow, twinkling stars, and falling 3D rain streaks. */
class SkyAndRainRenderer {

    private var skyProgram = 0
    private var uSkyMvp = 0
    private var uSkyTop = 0
    private var uSkyHorizon = 0
    private var uSkyBottom = 0
    private var uSunDir = 0
    private var uSunColor = 0
    private var aSkyPos = 0

    private var skyVertexBuffer: FloatBuffer
    private var skyVertexCount = 0

    // Stars
    private var starProgram = 0
    private var uStarMvp = 0
    private var uStarAlpha = 0
    private var uStarTime = 0
    private var aStarPos = 0
    private var aStarPhase = 0
    private var starBuffer: FloatBuffer
    private val starCount = 260

    // Rain
    private var rainProgram = 0
    private var uRainMvp = 0
    private var uRainColor = 0
    private var aRainPos = 0
    private val rainDrops = 160
    private val rainCoords = FloatArray(rainDrops * 3)
    private val rainSpeeds = FloatArray(rainDrops)
    private val rainLines = FloatArray(rainDrops * 6)
    private var rainBuffer: FloatBuffer

    init {
        skyVertexBuffer = buildSkyDomeBuffer()

        val rng = Random(404)
        val starData = FloatArray(starCount * 4)
        for (i in 0 until starCount) {
            val theta = rng.nextFloat() * 2f * PI.toFloat()
            val phi = (0.08f + rng.nextFloat() * 0.90f) * (PI.toFloat() * 0.5f)
            val r = 90f
            starData[i * 4] = r * cos(phi) * cos(theta)
            starData[i * 4 + 1] = r * sin(phi)
            starData[i * 4 + 2] = r * cos(phi) * sin(theta)
            starData[i * 4 + 3] = rng.nextFloat() * 6.28f
        }
        starBuffer = GlUtils.createFloatBuffer(starData)

        for (i in 0 until rainDrops) {
            rainCoords[i * 3] = (rng.nextFloat() - 0.5f) * 26f
            rainCoords[i * 3 + 1] = rng.nextFloat() * 18f
            rainCoords[i * 3 + 2] = (rng.nextFloat() - 0.5f) * 26f
            rainSpeeds[i] = 15f + rng.nextFloat() * 7f
        }
        rainBuffer = GlUtils.createFloatBuffer(rainLines)
    }

    fun initGl() {
        val skyVs = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            varying vec3 vDir;
            void main() {
                vDir = normalize(aPos);
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val skyFs = """
            precision mediump float;
            uniform vec3 uTop;
            uniform vec3 uHorizon;
            uniform vec3 uBottom;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            varying vec3 vDir;
            void main() {
                float h = vDir.y;
                vec3 col;
                if (h >= 0.0) {
                    float t = pow(clamp(h, 0.0, 1.0), 0.55);
                    col = mix(uHorizon, uTop, t);
                } else {
                    float t = clamp(-h * 2.2, 0.0, 1.0);
                    col = mix(uHorizon, uBottom, t);
                }
                float sunDot = max(dot(normalize(vDir), normalize(uSunDir)), 0.0);
                float halo = pow(sunDot, 10.0) * 0.30;
                float disc = smoothstep(0.994, 0.998, sunDot) * 0.85;
                col += uSunColor * (halo + disc);
                gl_FragColor = vec4(col, 1.0);
            }
        """.trimIndent()

        skyProgram = GlUtils.createProgram(skyVs, skyFs)
        uSkyMvp = GLES20.glGetUniformLocation(skyProgram, "uMvp")
        uSkyTop = GLES20.glGetUniformLocation(skyProgram, "uTop")
        uSkyHorizon = GLES20.glGetUniformLocation(skyProgram, "uHorizon")
        uSkyBottom = GLES20.glGetUniformLocation(skyProgram, "uBottom")
        uSunDir = GLES20.glGetUniformLocation(skyProgram, "uSunDir")
        uSunColor = GLES20.glGetUniformLocation(skyProgram, "uSunColor")
        aSkyPos = GLES20.glGetAttribLocation(skyProgram, "aPos")

        val starVs = """
            uniform mat4 uMvp;
            uniform float uTime;
            attribute vec3 aPos;
            attribute float aPhase;
            varying float vTwinkle;
            void main() {
                vTwinkle = 0.45 + 0.55 * sin(uTime * 2.4 + aPhase);
                gl_PointSize = 2.5 + 1.8 * vTwinkle;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val starFs = """
            precision mediump float;
            uniform float uAlpha;
            varying float vTwinkle;
            void main() {
                gl_FragColor = vec4(0.92, 0.95, 1.0, uAlpha * vTwinkle);
            }
        """.trimIndent()

        starProgram = GlUtils.createProgram(starVs, starFs)
        uStarMvp = GLES20.glGetUniformLocation(starProgram, "uMvp")
        uStarAlpha = GLES20.glGetUniformLocation(starProgram, "uAlpha")
        uStarTime = GLES20.glGetUniformLocation(starProgram, "uTime")
        aStarPos = GLES20.glGetAttribLocation(starProgram, "aPos")
        aStarPhase = GLES20.glGetAttribLocation(starProgram, "aPhase")

        val rainVs = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val rainFs = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """.trimIndent()

        rainProgram = GlUtils.createProgram(rainVs, rainFs)
        uRainMvp = GLES20.glGetUniformLocation(rainProgram, "uMvp")
        uRainColor = GLES20.glGetUniformLocation(rainProgram, "uColor")
        aRainPos = GLES20.glGetAttribLocation(rainProgram, "aPos")
    }

    fun drawSky(
        skyMvp: FloatArray,
        top: FloatArray,
        horizon: FloatArray,
        bottom: FloatArray,
        sunDir: FloatArray,
        sunTint: FloatArray,
        starAlpha: Float,
        timeSec: Float,
    ) {
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        GLES20.glUseProgram(skyProgram)
        GLES20.glUniformMatrix4fv(uSkyMvp, 1, false, skyMvp, 0)
        GLES20.glUniform3fv(uSkyTop, 1, top, 0)
        GLES20.glUniform3fv(uSkyHorizon, 1, horizon, 0)
        GLES20.glUniform3fv(uSkyBottom, 1, bottom, 0)
        GLES20.glUniform3fv(uSunDir, 1, sunDir, 0)
        GLES20.glUniform3fv(uSunColor, 1, sunTint, 0)

        skyVertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aSkyPos)
        GLES20.glVertexAttribPointer(aSkyPos, 3, GLES20.GL_FLOAT, false, 12, skyVertexBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, skyVertexCount)
        GLES20.glDisableVertexAttribArray(aSkyPos)

        if (starAlpha > 0.02f) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glUseProgram(starProgram)
            GLES20.glUniformMatrix4fv(uStarMvp, 1, false, skyMvp, 0)
            GLES20.glUniform1f(uStarAlpha, starAlpha)
            GLES20.glUniform1f(uStarTime, timeSec)
            starBuffer.position(0)
            GLES20.glEnableVertexAttribArray(aStarPos)
            GLES20.glVertexAttribPointer(aStarPos, 3, GLES20.GL_FLOAT, false, 16, starBuffer)
            starBuffer.position(3)
            GLES20.glEnableVertexAttribArray(aStarPhase)
            GLES20.glVertexAttribPointer(aStarPhase, 1, GLES20.GL_FLOAT, false, 16, starBuffer)
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, starCount)
            GLES20.glDisableVertexAttribArray(aStarPos)
            GLES20.glDisableVertexAttribArray(aStarPhase)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    fun drawRain(mvp: FloatArray, camX: Float, camY: Float, camZ: Float, dt: Float) {
        val half = 13f
        val span = half * 2f
        val heightSpan = 18f
        for (i in 0 until rainDrops) {
            val base = i * 3
            var rx = rainCoords[base]
            var ry = rainCoords[base + 1] - rainSpeeds[i] * dt
            var rz = rainCoords[base + 2]

            if (ry < -5f) ry += heightSpan
            // Keep streaks wrapped cleanly around camera
            while (rx - camX < -half) rx += span
            while (rx - camX > half) rx -= span
            while (rz - camZ < -half) rz += span
            while (rz - camZ > half) rz -= span

            rainCoords[base] = rx
            rainCoords[base + 1] = ry
            rainCoords[base + 2] = rz

            val wy = camY + ry - 5f
            val lo = i * 6
            rainLines[lo] = rx
            rainLines[lo + 1] = wy
            rainLines[lo + 2] = rz
            rainLines[lo + 3] = rx - 0.08f
            rainLines[lo + 4] = wy + 0.72f
            rainLines[lo + 5] = rz - 0.04f
        }
        rainBuffer.position(0)
        rainBuffer.put(rainLines)
        rainBuffer.position(0)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(rainProgram)
        GLES20.glUniformMatrix4fv(uRainMvp, 1, false, mvp, 0)
        GLES20.glUniform4f(uRainColor, 0.74f, 0.88f, 0.96f, 0.42f)
        GLES20.glLineWidth(1.6f)
        GLES20.glEnableVertexAttribArray(aRainPos)
        GLES20.glVertexAttribPointer(aRainPos, 3, GLES20.GL_FLOAT, false, 12, rainBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, rainDrops * 2)
        GLES20.glDisableVertexAttribArray(aRainPos)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun buildSkyDomeBuffer(): FloatBuffer {
        val stacks = 10
        val slices = 18
        val radius = 100f
        val list = FloatArray(stacks * slices * 6 * 3)
        var o = 0
        for (i in 0 until stacks) {
            val phi0 = -PI.toFloat() * 0.5f + PI.toFloat() * i / stacks
            val phi1 = -PI.toFloat() * 0.5f + PI.toFloat() * (i + 1) / stacks
            for (j in 0 until slices) {
                val theta0 = 2f * PI.toFloat() * j / slices
                val theta1 = 2f * PI.toFloat() * (j + 1) / slices

                fun vert(phi: Float, theta: Float) {
                    list[o++] = radius * cos(phi) * cos(theta)
                    list[o++] = radius * sin(phi)
                    list[o++] = radius * cos(phi) * sin(theta)
                }

                vert(phi0, theta0); vert(phi1, theta0); vert(phi1, theta1)
                vert(phi0, theta0); vert(phi1, theta1); vert(phi0, theta1)
            }
        }
        skyVertexCount = o / 3
        return GlUtils.createFloatBuffer(list)
    }
}
