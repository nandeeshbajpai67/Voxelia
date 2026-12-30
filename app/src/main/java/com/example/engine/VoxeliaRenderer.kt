package com.example.engine

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils as AndroidGLUtils
import android.opengl.Matrix
import com.example.voxel.AtmosphereMood
import com.example.voxel.BlockType
import com.example.voxel.Chunk
import com.example.voxel.ChunkMesher
import com.example.voxel.ParticleSystem
import com.example.voxel.RayHit
import com.example.voxel.Vec3f
import com.example.voxel.VoxelRaycaster
import com.example.voxel.VoxelWorld
import com.example.voxel.WorldGenerator
import com.example.voxel.WorldPreset
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

data class EngineTelemetry(
    val fps: Int = 60,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val hasTarget: Boolean = false,
    val targetName: String? = null,
    val isFlying: Boolean = false,
    val checkpointIndex: Int = 0,
    val parkourTimeSec: Float = 0f,
    val parkourFinished: Boolean = false,
)

data class GameEvent(
    val type: Type,
    val checkpoint: Int = 0,
    val timeSec: Float = 0f,
) {
    enum class Type {
        BREAK_SFX,
        PLACE_SFX,
        STEP_SFX,
        JUMP_SFX,
        CHECKPOINT_REACHED,
        PARKOUR_RESPAWN,
        PARKOUR_FINISH,
    }
}

/**
 * High-FPS OpenGL ES 2.0 voxel renderer with non-blocking SurfaceSync startup:
 * - Frame 1 initializes GL shaders, atlas, and immediately displays the sky dome + spawn chunk
 *   so Android SurfaceSyncGroup completes well under 1000ms.
 * - Surrounding chunk generation & meshing runs asynchronously on a dedicated worker thread;
 *   the GL thread only uploads ready VBOs (up to 3/frame, <1ms).
 * - Direct player block edits rebuild the single affected chunk (and border neighbor) immediately.
 */
class VoxeliaRenderer(
    private val atlasBitmap: Bitmap,
    val world: VoxelWorld,
    val player: PlayerController,
    initialMood: AtmosphereMood,
    initialRenderRadius: Int,
    private val onTelemetry: (EngineTelemetry) -> Unit,
    private val onEvent: (GameEvent) -> Unit,
    private val onSaveRequested: () -> Unit,
) : GLSurfaceView.Renderer {

    private class ChunkGpuBuffer(
        var opaqueVbo: Int = 0,
        var opaqueCount: Int = 0,
        var translucentVbo: Int = 0,
        var translucentCount: Int = 0,
    )

    private val chunkBuffers = HashMap<Long, ChunkGpuBuffer>()
    private val pendingActions = ConcurrentLinkedQueue<() -> Unit>()
    private val readyMeshes = ConcurrentLinkedQueue<ChunkMesher.ChunkMeshData>()
    private val inFlightChunks = ConcurrentHashMap.newKeySet<Long>()
    private val meshExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "VoxeliaChunkWorker").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }
    private val worldEpoch = AtomicInteger(0)

    private val skyRain = SkyAndRainRenderer()
    private val particles = ParticleSystem()

    // Shader programs
    private var voxelProgram = 0
    private var uVoxelMvp = 0
    private var uVoxelTex = 0
    private var uVoxelFogColor = 0
    private var uVoxelFogDensity = 0
    private var uVoxelAmbient = 0
    private var uVoxelSunTint = 0
    private var uVoxelEmissiveBoost = 0
    private var aVoxelPos = 0
    private var aVoxelUv = 0
    private var aVoxelCol = 0
    private var aVoxelEmissive = 0

    private var colorProgram = 0
    private var uColorMvp = 0
    private var aColorPos = 0
    private var aColorCol = 0

    private var wireProgram = 0
    private var uWireMvp = 0
    private var uWireColor = 0
    private var aWirePos = 0

    private var atlasTexId = 0
    private var wireCubeBuffer: FloatBuffer = buildWireCubeBuffer()
    private var particleFloatBuffer: FloatBuffer = GlUtils.createFloatBuffer(particles.vertexData)

    // Pre-allocated matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val skyViewMatrix = FloatArray(16)
    private val skyVpMatrix = FloatArray(16)
    private val wireModelMatrix = FloatArray(16)
    private val wireMvpMatrix = FloatArray(16)

    // Smooth atmosphere interpolation state
    @Volatile var targetMood: AtmosphereMood = initialMood
    @Volatile var renderRadius: Int = initialRenderRadius.coerceIn(1, 3)

    private val curSkyTop = initialMood.skyTop.copyOf()
    private val curSkyHorizon = initialMood.skyHorizon.copyOf()
    private val curSkyBottom = initialMood.skyBottom.copyOf()
    private val curFogColor = initialMood.fogColor.copyOf()
    private val curSunTint = initialMood.sunTint.copyOf()
    private val curSunDir = initialMood.sunDir.copyOf()
    private var curAmbient = initialMood.ambientLight
    private var curFogDensity = initialMood.fogDensity
    private var curStarAlpha = initialMood.starAlpha
    private var curEmissiveBoost = initialMood.emissiveBoost

    // Timing & telemetry
    private var lastFrameNs = 0L
    private var totalTimeSec = 0f
    private var fpsFrames = 0
    private var fpsAccum = 0f
    private var currentFps = 60
    private var telemetryAccum = 0f
    private var saveAccum = 0f
    private var streamAccum = 0f
    private var currentHit: RayHit? = null

    // Sky Parkour progress
    private var checkpointIndex = 0
    private var parkourTimeSec = 0f
    private var parkourStarted = false
    private var parkourFinished = false

    fun shutdown() {
        meshExecutor.shutdownNow()
    }

    fun requestBreak() {
        pendingActions.add {
            val hit = currentHit ?: return@add
            if (world.setBlock(hit.blockX, hit.blockY, hit.blockZ, BlockType.AIR)) {
                particles.spawnBurst(hit.blockX, hit.blockY, hit.blockZ, hit.block.debrisColorRgb, 16)
                rebuildEditedChunksNow()
                onEvent(GameEvent(GameEvent.Type.BREAK_SFX))
                onSaveRequested()
            }
        }
    }

    fun requestPlace(block: BlockType) {
        pendingActions.add {
            val hit = currentHit ?: return@add
            val px = hit.blockX + hit.normalX
            val py = hit.blockY + hit.normalY
            val pz = hit.blockZ + hit.normalZ
            if (py !in 0 until Chunk.SIZE_Y) return@add
            if (block.isSolid && player.overlapsBlock(px, py, pz)) return@add
            val existing = world.getBlock(px, py, pz)
            if (existing != BlockType.AIR && !existing.isWater) return@add
            if (world.setBlock(px, py, pz, block)) {
                particles.spawnBurst(px, py, pz, block.debrisColorRgb, 6)
                rebuildEditedChunksNow()
                onEvent(GameEvent(GameEvent.Type.PLACE_SFX))
                onSaveRequested()
            }
        }
    }

    fun requestJumpOrAscend(held: Boolean) {
        if (held && !player.isFlying && player.onGround) {
            onEvent(GameEvent(GameEvent.Type.JUMP_SFX))
        }
        player.jumpHeld = held
    }

    fun requestSwitchWorld(preset: WorldPreset, deltas: Map<Long, Byte>, spawnPos: Vec3f) {
        pendingActions.add {
            val nextEpoch = worldEpoch.incrementAndGet()
            inFlightChunks.clear()
            readyMeshes.clear()
            releaseAllChunkBuffers()
            world.resetPreset(preset, deltas)
            player.setSpawn(spawnPos)
            checkpointIndex = 0
            parkourTimeSec = 0f
            parkourStarted = false
            parkourFinished = false
            // Build only the spawn chunk immediately for instant transition; stream the rest async
            buildImmediateChunk(player.x, player.z, nextEpoch)
            scheduleAsyncStreaming()
        }
    }

    fun requestResetWorld() {
        pendingActions.add {
            val nextEpoch = worldEpoch.incrementAndGet()
            inFlightChunks.clear()
            readyMeshes.clear()
            releaseAllChunkBuffers()
            world.clearDeltas()
            player.setSpawn(WorldGenerator.defaultSpawn(world.preset))
            checkpointIndex = 0
            parkourTimeSec = 0f
            parkourStarted = false
            parkourFinished = false
            buildImmediateChunk(player.x, player.z, nextEpoch)
            scheduleAsyncStreaming()
            onSaveRequested()
        }
    }

    fun requestRespawn() {
        pendingActions.add {
            val spawn = if (world.preset == WorldPreset.SKY_PARKOUR && checkpointIndex > 0) {
                val cp = WorldGenerator.PARKOUR_CHECKPOINTS[checkpointIndex]
                Vec3f(cp.x + 0.5f, cp.y + 2.0f, cp.z + 0.5f)
            } else {
                WorldGenerator.defaultSpawn(world.preset)
            }
            player.setSpawn(spawn)
            onSaveRequested()
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glClearColor(curFogColor[0], curFogColor[1], curFogColor[2], 1f)

        initShaders()
        skyRain.initGl()
        uploadAtlasTexture()

        // Keep frame 1 ultra-fast (<25ms) so SurfaceSyncGroup never times out:
        // Build ONLY the spawn chunk synchronously, and stream the rest asynchronously.
        val epoch = worldEpoch.incrementAndGet()
        inFlightChunks.clear()
        readyMeshes.clear()
        chunkBuffers.clear()
        buildImmediateChunk(player.x, player.z, epoch)
        scheduleAsyncStreaming()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 68f, aspect, 0.1f, 160f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = if (lastFrameNs == 0L) 1f / 60f else (now - lastFrameNs) / 1_000_000_000f
        lastFrameNs = now
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        totalTimeSec += dt

        while (true) {
            val action = pendingActions.poll() ?: break
            action()
        }

        lerpAtmosphere(dt)

        // Only advance player physics once the chunk underneath the player is loaded
        val pcx = floor(player.x / Chunk.SIZE_X).toInt()
        val pcz = floor(player.z / Chunk.SIZE_Z).toInt()
        if (world.getLoadedChunk(pcx, pcz) != null) {
            val stepTriggered = player.update(dt, world)
            if (stepTriggered) {
                onEvent(GameEvent(GameEvent.Type.STEP_SFX))
            }
        }

        if (world.preset == WorldPreset.SKY_PARKOUR) {
            updateParkourState(dt)
        }

        // Upload ready async-built chunk meshes (up to 3 per frame for silky 60/120Hz pacing)
        uploadReadyMeshes(maxPerFrame = 3)

        // Schedule background chunk streaming periodically as player moves
        streamAccum += dt
        if (streamAccum >= 0.40f) {
            streamAccum = 0f
            scheduleAsyncStreaming()
        }

        particles.update(dt)

        val (eyeX, eyeY, eyeZ) = player.getEyePosition()
        val (fx, fy, fz) = player.getForwardVector()
        Matrix.setLookAtM(
            viewMatrix, 0,
            eyeX, eyeY, eyeZ,
            eyeX + fx, eyeY + fy, eyeZ + fz,
            0f, 1f, 0f,
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        Matrix.setLookAtM(skyViewMatrix, 0, 0f, 0f, 0f, fx, fy, fz, 0f, 1f, 0f)
        Matrix.multiplyMM(skyVpMatrix, 0, projMatrix, 0, skyViewMatrix, 0)

        currentHit = VoxelRaycaster.raycast(world, eyeX, eyeY, eyeZ, fx, fy, fz, 6.0f)

        // 1. Sky Dome
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        skyRain.drawSky(
            skyVpMatrix,
            curSkyTop, curSkyHorizon, curSkyBottom,
            curSunDir, curSunTint,
            curStarAlpha, totalTimeSec,
        )

        // 2. Opaque Voxel Chunks
        GLES20.glUseProgram(voxelProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTexId)
        GLES20.glUniform1i(uVoxelTex, 0)
        GLES20.glUniformMatrix4fv(uVoxelMvp, 1, false, vpMatrix, 0)
        GLES20.glUniform3fv(uVoxelFogColor, 1, curFogColor, 0)
        GLES20.glUniform1f(uVoxelFogDensity, curFogDensity)
        GLES20.glUniform1f(uVoxelAmbient, curAmbient)
        GLES20.glUniform3fv(uVoxelSunTint, 1, curSunTint, 0)
        GLES20.glUniform1f(uVoxelEmissiveBoost, curEmissiveBoost)

        GLES20.glEnableVertexAttribArray(aVoxelPos)
        GLES20.glEnableVertexAttribArray(aVoxelUv)
        GLES20.glEnableVertexAttribArray(aVoxelCol)
        GLES20.glEnableVertexAttribArray(aVoxelEmissive)

        val stride = ChunkMesher.FLOATS_PER_VERTEX * 4
        for (gpu in chunkBuffers.values) {
            if (gpu.opaqueVbo != 0 && gpu.opaqueCount > 0) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gpu.opaqueVbo)
                GLES20.glVertexAttribPointer(aVoxelPos, 3, GLES20.GL_FLOAT, false, stride, 0)
                GLES20.glVertexAttribPointer(aVoxelUv, 2, GLES20.GL_FLOAT, false, stride, 12)
                GLES20.glVertexAttribPointer(aVoxelCol, 3, GLES20.GL_FLOAT, false, stride, 20)
                GLES20.glVertexAttribPointer(aVoxelEmissive, 1, GLES20.GL_FLOAT, false, stride, 32)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, gpu.opaqueCount)
            }
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        // 3. Target Wireframe Highlight Box
        currentHit?.let { drawWireframeHighlight(it) }

        // 4. Translucent Voxel Chunks (Water, Glass, Leaves)
        GLES20.glUseProgram(voxelProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        for (gpu in chunkBuffers.values) {
            if (gpu.translucentVbo != 0 && gpu.translucentCount > 0) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gpu.translucentVbo)
                GLES20.glVertexAttribPointer(aVoxelPos, 3, GLES20.GL_FLOAT, false, stride, 0)
                GLES20.glVertexAttribPointer(aVoxelUv, 2, GLES20.GL_FLOAT, false, stride, 12)
                GLES20.glVertexAttribPointer(aVoxelCol, 3, GLES20.GL_FLOAT, false, stride, 20)
                GLES20.glVertexAttribPointer(aVoxelEmissive, 1, GLES20.GL_FLOAT, false, stride, 32)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, gpu.translucentCount)
            }
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glDisableVertexAttribArray(aVoxelPos)
        GLES20.glDisableVertexAttribArray(aVoxelUv)
        GLES20.glDisableVertexAttribArray(aVoxelCol)
        GLES20.glDisableVertexAttribArray(aVoxelEmissive)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)

        // 5. Debris Particles
        if (particles.activeVertexCount > 0) {
            drawParticles()
        }

        // 6. Rain Streaks
        if (targetMood.isRaining) {
            skyRain.drawRain(vpMatrix, eyeX, eyeY, eyeZ, dt)
        }

        // Telemetry & periodic auto-save
        fpsFrames++
        fpsAccum += rawDt
        if (fpsAccum >= 0.45f) {
            currentFps = (fpsFrames / fpsAccum).toInt().coerceIn(1, 240)
            fpsFrames = 0
            fpsAccum = 0f
        }
        telemetryAccum += dt
        if (telemetryAccum >= 0.1f) {
            telemetryAccum = 0f
            val hit = currentHit
            onTelemetry(
                EngineTelemetry(
                    fps = currentFps,
                    x = player.x,
                    y = player.y,
                    z = player.z,
                    hasTarget = hit != null,
                    targetName = hit?.block?.displayName,
                    isFlying = player.isFlying,
                    checkpointIndex = checkpointIndex,
                    parkourTimeSec = parkourTimeSec,
                    parkourFinished = parkourFinished,
                )
            )
        }
        saveAccum += dt
        if (saveAccum >= 5.0f) {
            saveAccum = 0f
            onSaveRequested()
        }
    }

    private fun buildImmediateChunk(px: Float, pz: Float, epoch: Int) {
        val cx = floor(px / Chunk.SIZE_X).toInt()
        val cz = floor(pz / Chunk.SIZE_Z).toInt()
        val chunk = world.getOrCreateChunk(cx, cz)
        val mesh = ChunkMesher.buildMesh(chunk, world, epoch)
        chunk.isDirty = false
        val gpu = chunkBuffers.getOrPut(mesh.key) { ChunkGpuBuffer() }
        gpu.opaqueVbo = uploadVbo(gpu.opaqueVbo, mesh.opaqueVertices)
        gpu.opaqueCount = mesh.opaqueVertexCount
        gpu.translucentVbo = uploadVbo(gpu.translucentVbo, mesh.translucentVertices)
        gpu.translucentCount = mesh.translucentVertexCount
    }

    private fun rebuildEditedChunksNow() {
        val epoch = worldEpoch.get()
        for (chunk in world.getAllLoadedChunks()) {
            if (!chunk.isDirty) continue
            val mesh = ChunkMesher.buildMesh(chunk, world, epoch)
            chunk.isDirty = false
            val gpu = chunkBuffers.getOrPut(mesh.key) { ChunkGpuBuffer() }
            gpu.opaqueVbo = uploadVbo(gpu.opaqueVbo, mesh.opaqueVertices)
            gpu.opaqueCount = mesh.opaqueVertexCount
            gpu.translucentVbo = uploadVbo(gpu.translucentVbo, mesh.translucentVertices)
            gpu.translucentCount = mesh.translucentVertexCount
        }
    }

    private fun scheduleAsyncStreaming() {
        val epoch = worldEpoch.get()
        val radius = renderRadius
        val pcx = floor(player.x / Chunk.SIZE_X).toInt()
        val pcz = floor(player.z / Chunk.SIZE_Z).toInt()

        // Unload far chunks promptly on GL thread
        val iter = chunkBuffers.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val key = entry.key
            val cx = (key shr 32).toInt()
            val cz = (key and 0xFFFFFFFFL).toInt()
            if (kotlin.math.abs(cx - pcx) > radius + 1 || kotlin.math.abs(cz - pcz) > radius + 1) {
                val gpu = entry.value
                if (gpu.opaqueVbo != 0) GLES20.glDeleteBuffers(1, intArrayOf(gpu.opaqueVbo), 0)
                if (gpu.translucentVbo != 0) GLES20.glDeleteBuffers(1, intArrayOf(gpu.translucentVbo), 0)
                iter.remove()
            }
        }

        // Order missing/dirty chunks nearest-first around the player
        val coords = mutableListOf<Triple<Int, Int, Int>>()
        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                val cx = pcx + dx
                val cz = pcz + dz
                val key = Chunk.key(cx, cz)
                val existing = world.getLoadedChunk(cx, cz)
                if ((existing == null || existing.isDirty) && !inFlightChunks.contains(key)) {
                    coords.add(Triple(cx, cz, dx * dx + dz * dz))
                }
            }
        }
        coords.sortBy { it.third }

        for ((cx, cz, _) in coords) {
            val key = Chunk.key(cx, cz)
            if (!inFlightChunks.add(key)) continue
            if (meshExecutor.isShutdown) return
            meshExecutor.execute {
                try {
                    if (worldEpoch.get() != epoch) return@execute
                    val chunk = world.getOrCreateChunk(cx, cz)
                    val mesh = ChunkMesher.buildMesh(chunk, world, epoch)
                    chunk.isDirty = false
                    if (worldEpoch.get() == epoch) {
                        readyMeshes.add(mesh)
                    }
                } finally {
                    inFlightChunks.remove(key)
                }
            }
        }
    }

    private fun uploadReadyMeshes(maxPerFrame: Int) {
        val epoch = worldEpoch.get()
        var uploaded = 0
        while (uploaded < maxPerFrame) {
            val mesh = readyMeshes.poll() ?: break
            if (mesh.epoch != epoch) continue
            val gpu = chunkBuffers.getOrPut(mesh.key) { ChunkGpuBuffer() }
            gpu.opaqueVbo = uploadVbo(gpu.opaqueVbo, mesh.opaqueVertices)
            gpu.opaqueCount = mesh.opaqueVertexCount
            gpu.translucentVbo = uploadVbo(gpu.translucentVbo, mesh.translucentVertices)
            gpu.translucentCount = mesh.translucentVertexCount
            uploaded++
        }
    }

    private fun updateParkourState(dt: Float) {
        if (!parkourFinished && (kotlin.math.abs(player.vx) > 0.25f || kotlin.math.abs(player.vz) > 0.25f || parkourStarted)) {
            parkourStarted = true
            parkourTimeSec += dt
        }
        val checkpoints = WorldGenerator.PARKOUR_CHECKPOINTS
        for (idx in (checkpointIndex + 1) until checkpoints.size) {
            val cp = checkpoints[idx]
            val dist = hypot((player.x - (cp.x + 0.5f)).toDouble(), (player.z - (cp.z + 0.5f)).toDouble())
            if (dist < 3.4 && player.y >= cp.y - 0.5f && player.y <= cp.y + 5.5f) {
                checkpointIndex = idx
                if (idx == checkpoints.lastIndex) {
                    parkourFinished = true
                    onEvent(GameEvent(GameEvent.Type.PARKOUR_FINISH, idx, parkourTimeSec))
                } else {
                    onEvent(GameEvent(GameEvent.Type.CHECKPOINT_REACHED, idx))
                }
                break
            }
        }
        if (player.y < -4.0f) {
            val cp = checkpoints[checkpointIndex]
            player.setSpawn(Vec3f(cp.x + 0.5f, cp.y + 2.0f, cp.z + 0.5f))
            onEvent(GameEvent(GameEvent.Type.PARKOUR_RESPAWN, checkpointIndex))
        }
    }

    private fun lerpAtmosphere(dt: Float) {
        val k = (dt * 2.8f).coerceIn(0f, 1f)
        val m = targetMood
        for (i in 0..2) {
            curSkyTop[i] += (m.skyTop[i] - curSkyTop[i]) * k
            curSkyHorizon[i] += (m.skyHorizon[i] - curSkyHorizon[i]) * k
            curSkyBottom[i] += (m.skyBottom[i] - curSkyBottom[i]) * k
            curFogColor[i] += (m.fogColor[i] - curFogColor[i]) * k
            curSunTint[i] += (m.sunTint[i] - curSunTint[i]) * k
            curSunDir[i] += (m.sunDir[i] - curSunDir[i]) * k
        }
        curAmbient += (m.ambientLight - curAmbient) * k
        curFogDensity += (m.fogDensity - curFogDensity) * k
        curStarAlpha += (m.starAlpha - curStarAlpha) * k
        curEmissiveBoost += (m.emissiveBoost - curEmissiveBoost) * k
    }

    private fun uploadVbo(existingId: Int, data: FloatArray): Int {
        if (data.isEmpty()) {
            if (existingId != 0) {
                GLES20.glDeleteBuffers(1, intArrayOf(existingId), 0)
            }
            return 0
        }
        val id = if (existingId != 0) {
            existingId
        } else {
            val arr = IntArray(1)
            GLES20.glGenBuffers(1, arr, 0)
            arr[0]
        }
        val fb = GlUtils.createFloatBuffer(data)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return id
    }

    private fun releaseAllChunkBuffers() {
        for (gpu in chunkBuffers.values) {
            if (gpu.opaqueVbo != 0) GLES20.glDeleteBuffers(1, intArrayOf(gpu.opaqueVbo), 0)
            if (gpu.translucentVbo != 0) GLES20.glDeleteBuffers(1, intArrayOf(gpu.translucentVbo), 0)
        }
        chunkBuffers.clear()
    }

    private fun drawWireframeHighlight(hit: RayHit) {
        Matrix.setIdentityM(wireModelMatrix, 0)
        Matrix.translateM(wireModelMatrix, 0, hit.blockX.toFloat(), hit.blockY.toFloat(), hit.blockZ.toFloat())
        Matrix.multiplyMM(wireMvpMatrix, 0, vpMatrix, 0, wireModelMatrix, 0)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(wireProgram)
        GLES20.glUniformMatrix4fv(uWireMvp, 1, false, wireMvpMatrix, 0)
        val pulse = 0.72f + 0.28f * sin(totalTimeSec * 4.5f)
        GLES20.glUniform4f(uWireColor, 0.35f, 0.94f, 1.0f, pulse)
        GLES20.glLineWidth(3.0f)
        wireCubeBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aWirePos)
        GLES20.glVertexAttribPointer(aWirePos, 3, GLES20.GL_FLOAT, false, 12, wireCubeBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 24)
        GLES20.glDisableVertexAttribArray(aWirePos)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawParticles() {
        val floats = particles.activeVertexCount * 6
        particleFloatBuffer.position(0)
        particleFloatBuffer.put(particles.vertexData, 0, floats)
        particleFloatBuffer.position(0)

        GLES20.glUseProgram(colorProgram)
        GLES20.glUniformMatrix4fv(uColorMvp, 1, false, vpMatrix, 0)
        GLES20.glEnableVertexAttribArray(aColorPos)
        GLES20.glEnableVertexAttribArray(aColorCol)
        GLES20.glVertexAttribPointer(aColorPos, 3, GLES20.GL_FLOAT, false, 24, particleFloatBuffer)
        particleFloatBuffer.position(3)
        GLES20.glVertexAttribPointer(aColorCol, 3, GLES20.GL_FLOAT, false, 24, particleFloatBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, particles.activeVertexCount)
        GLES20.glDisableVertexAttribArray(aColorPos)
        GLES20.glDisableVertexAttribArray(aColorCol)
    }

    private fun initShaders() {
        val voxelVs = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            attribute vec2 aUv;
            attribute vec3 aCol;
            attribute float aEmissive;
            varying vec2 vUv;
            varying vec3 vCol;
            varying float vEmissive;
            varying float vDist;
            void main() {
                vUv = aUv;
                vCol = aCol;
                vEmissive = aEmissive;
                vec4 clip = uMvp * vec4(aPos, 1.0);
                vDist = length(clip.xyz);
                gl_Position = clip;
            }
        """.trimIndent()

        val voxelFs = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uAmbient;
            uniform vec3 uSunTint;
            uniform float uEmissiveBoost;
            varying vec2 vUv;
            varying vec3 vCol;
            varying float vEmissive;
            varying float vDist;
            void main() {
                vec4 tex = texture2D(uTex, vUv);
                if (tex.a < 0.08) discard;
                vec3 lit = vCol * mix(vec3(uAmbient), uSunTint * 1.15, clamp(vCol.r * 0.85, 0.0, 1.0));
                vec3 color = tex.rgb * mix(lit, vec3(uEmissiveBoost), vEmissive);
                float fogFactor = 1.0 - exp(-pow(vDist * uFogDensity, 1.8));
                fogFactor = clamp(fogFactor, 0.0, 1.0);
                vec3 finalCol = mix(color, uFogColor, fogFactor * (1.0 - vEmissive * 0.35));
                gl_FragColor = vec4(finalCol, tex.a);
            }
        """.trimIndent()

        voxelProgram = GlUtils.createProgram(voxelVs, voxelFs)
        uVoxelMvp = GLES20.glGetUniformLocation(voxelProgram, "uMvp")
        uVoxelTex = GLES20.glGetUniformLocation(voxelProgram, "uTex")
        uVoxelFogColor = GLES20.glGetUniformLocation(voxelProgram, "uFogColor")
        uVoxelFogDensity = GLES20.glGetUniformLocation(voxelProgram, "uFogDensity")
        uVoxelAmbient = GLES20.glGetUniformLocation(voxelProgram, "uAmbient")
        uVoxelSunTint = GLES20.glGetUniformLocation(voxelProgram, "uSunTint")
        uVoxelEmissiveBoost = GLES20.glGetUniformLocation(voxelProgram, "uEmissiveBoost")
        aVoxelPos = GLES20.glGetAttribLocation(voxelProgram, "aPos")
        aVoxelUv = GLES20.glGetAttribLocation(voxelProgram, "aUv")
        aVoxelCol = GLES20.glGetAttribLocation(voxelProgram, "aCol")
        aVoxelEmissive = GLES20.glGetAttribLocation(voxelProgram, "aEmissive")

        val colorVs = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            attribute vec3 aCol;
            varying vec3 vCol;
            void main() {
                vCol = aCol;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()
        val colorFs = """
            precision mediump float;
            varying vec3 vCol;
            void main() {
                gl_FragColor = vec4(vCol, 1.0);
            }
        """.trimIndent()
        colorProgram = GlUtils.createProgram(colorVs, colorFs)
        uColorMvp = GLES20.glGetUniformLocation(colorProgram, "uMvp")
        aColorPos = GLES20.glGetAttribLocation(colorProgram, "aPos")
        aColorCol = GLES20.glGetAttribLocation(colorProgram, "aCol")

        val wireVs = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()
        val wireFs = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """.trimIndent()
        wireProgram = GlUtils.createProgram(wireVs, wireFs)
        uWireMvp = GLES20.glGetUniformLocation(wireProgram, "uMvp")
        uWireColor = GLES20.glGetUniformLocation(wireProgram, "uColor")
        aWirePos = GLES20.glGetAttribLocation(wireProgram, "aPos")
    }

    private fun uploadAtlasTexture() {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        atlasTexId = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        AndroidGLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, atlasBitmap, 0)
    }

    private fun buildWireCubeBuffer(): FloatBuffer {
        val lo = -0.008f
        val hi = 1.008f
        val lines = floatArrayOf(
            lo, lo, lo, hi, lo, lo,
            hi, lo, lo, hi, lo, hi,
            hi, lo, hi, lo, lo, hi,
            lo, lo, hi, lo, lo, lo,
            lo, hi, lo, hi, hi, lo,
            hi, hi, lo, hi, hi, hi,
            hi, hi, hi, lo, hi, hi,
            lo, hi, hi, lo, hi, lo,
            lo, lo, lo, lo, hi, lo,
            hi, lo, lo, hi, hi, lo,
            hi, lo, hi, hi, hi, hi,
            lo, lo, hi, lo, hi, hi,
        )
        return GlUtils.createFloatBuffer(lines)
    }
}
