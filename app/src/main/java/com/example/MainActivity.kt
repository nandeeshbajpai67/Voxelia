package com.example

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.audio.ProceduralAudio
import com.example.data.WorldSaveStore
import com.example.engine.GameEvent
import com.example.engine.PlayerController
import com.example.engine.VoxeliaRenderer
import com.example.ui.VoxeliaGameScreen
import com.example.ui.VoxeliaHudState
import com.example.ui.theme.VoxeliaTheme
import com.example.voxel.AtmosphereMood
import com.example.voxel.BlockType
import com.example.voxel.TextureAtlas
import com.example.voxel.Vec3f
import com.example.voxel.VoxelWorld
import com.example.voxel.WorldPreset
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var glSurfaceView: GLSurfaceView
    private lateinit var saveStore: WorldSaveStore
    private lateinit var audio: ProceduralAudio
    private lateinit var world: VoxelWorld
    private lateinit var player: PlayerController
    private lateinit var renderer: VoxeliaRenderer

    private var hudState by mutableStateOf(VoxeliaHudState())
    private var pendingSave = false
    private var lastToastSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBarsSoftly()

        saveStore = WorldSaveStore(applicationContext)
        val saved = saveStore.loadSettings()
        val playerState = saveStore.loadPlayerState(saved.preset)
        val savedDeltas = saveStore.loadDeltas(saved.preset)

        audio = ProceduralAudio().apply {
            isMuted = saved.isMuted
            setRainActive(saved.mood.isRaining)
        }

        val atlasBitmap = TextureAtlas.generateAtlasBitmap()
        val blockIcons = TextureAtlas.generateBlockIcons(atlasBitmap)

        world = VoxelWorld(saved.preset, savedDeltas)
        player = PlayerController().apply {
            setSpawn(playerState.position)
            yaw = playerState.yaw
            pitch = playerState.pitch
            isFlying = playerState.isFlying
        }

        hudState = VoxeliaHudState(
            preset = saved.preset,
            mood = saved.mood,
            hotbar = saved.hotbar,
            activeSlot = saved.activeSlot,
            isFlying = playerState.isFlying,
            isMuted = saved.isMuted,
            renderRadius = saved.renderRadius,
            lookSensitivity = saved.lookSensitivity,
        )

        renderer = VoxeliaRenderer(
            atlasBitmap = atlasBitmap,
            world = world,
            player = player,
            initialMood = saved.mood,
            initialRenderRadius = saved.renderRadius,
            onTelemetry = { telemetry ->
                runOnUiThread {
                    hudState = hudState.copy(telemetry = telemetry)
                }
            },
            onEvent = { event ->
                handleGameEvent(event)
            },
            onSaveRequested = {
                pendingSave = true
            },
        )

        glSurfaceView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        setContent {
            VoxeliaTheme {
                // Auto-clear transient toast after 2.2s
                LaunchedEffect(hudState.toastSeq) {
                    if (hudState.toastMessage != null) {
                        val seq = hudState.toastSeq
                        delay(2200)
                        if (hudState.toastSeq == seq) {
                            hudState = hudState.copy(toastMessage = null)
                        }
                    }
                }

                // Flush debounced delta saves off the GL frame path
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(900)
                        if (pendingSave) {
                            pendingSave = false
                            persistCurrentState()
                        }
                    }
                }

                VoxeliaGameScreen(
                    glSurfaceView = glSurfaceView,
                    state = hudState,
                    blockIcons = blockIcons,
                    onMove = { fwd, strafe ->
                        player.moveForward = fwd
                        player.moveStrafe = strafe
                    },
                    onLookDelta = { dyaw, dpitch ->
                        player.applyLookDelta(dyaw, dpitch)
                    },
                    onBreak = { renderer.requestBreak() },
                    onPlace = {
                        val block = hudState.hotbar.getOrElse(hudState.activeSlot) { BlockType.GRASS }
                        renderer.requestPlace(block)
                    },
                    onJumpHeld = { held -> renderer.requestJumpOrAscend(held) },
                    onDescendHeld = { held -> player.descendHeld = held },
                    onSelectSlot = { idx ->
                        hudState = hudState.copy(activeSlot = idx)
                        persistSettings()
                    },
                    onPickPaletteBlock = { block ->
                        val updated = hudState.hotbar.toMutableList()
                        val targetSlot = hudState.activeSlot.coerceIn(0, updated.lastIndex)
                        updated[targetSlot] = block
                        hudState = hudState.copy(hotbar = updated)
                        persistSettings()
                    },
                    onToggleFly = {
                        val next = !hudState.isFlying
                        player.isFlying = next
                        player.descendHeld = false
                        hudState = hudState.copy(isFlying = next)
                        showToast(if (next) "Fly Mode enabled" else "Fly Mode off")
                        persistCurrentState()
                    },
                    onSelectMood = { mood -> applyMood(mood) },
                    onSelectPreset = { preset -> switchPreset(preset) },
                    onToggleMute = {
                        val muted = !hudState.isMuted
                        audio.isMuted = muted
                        hudState = hudState.copy(isMuted = muted)
                        persistSettings()
                    },
                    onRenderRadiusChange = { r ->
                        renderer.renderRadius = r
                        hudState = hudState.copy(renderRadius = r)
                        persistSettings()
                    },
                    onSensitivityChange = { s ->
                        hudState = hudState.copy(lookSensitivity = s)
                        persistSettings()
                    },
                    onRespawn = {
                        renderer.requestRespawn()
                        showToast("Returned to spawn")
                    },
                    onResetWorld = {
                        saveStore.clearDeltas(hudState.preset)
                        renderer.requestResetWorld()
                        showToast(getString(R.string.world_reset_toast))
                    },
                )
            }
        }
    }

    private fun applyMood(mood: AtmosphereMood) {
        renderer.targetMood = mood
        audio.setRainActive(mood.isRaining)
        hudState = hudState.copy(mood = mood)
        showToast(mood.title)
        persistSettings()
    }

    private fun switchPreset(preset: WorldPreset) {
        // Save outgoing preset first
        persistCurrentState()

        val nextDeltas = saveStore.loadDeltas(preset)
        val nextPlayer = saveStore.loadPlayerState(preset)
        val nextMood = preset.defaultMood
        renderer.targetMood = nextMood
        audio.setRainActive(nextMood.isRaining)
        player.yaw = nextPlayer.yaw
        player.pitch = nextPlayer.pitch
        player.isFlying = nextPlayer.isFlying
        renderer.requestSwitchWorld(preset, nextDeltas, nextPlayer.position)

        hudState = hudState.copy(
            preset = preset,
            mood = nextMood,
            isFlying = nextPlayer.isFlying,
        )
        showToast(preset.title)
        persistSettings()
    }

    private fun handleGameEvent(event: GameEvent) {
        when (event.type) {
            GameEvent.Type.BREAK_SFX -> audio.playBreak()
            GameEvent.Type.PLACE_SFX -> audio.playPlace()
            GameEvent.Type.STEP_SFX -> audio.playStep()
            GameEvent.Type.JUMP_SFX -> audio.playJump()
            GameEvent.Type.CHECKPOINT_REACHED -> {
                audio.playChime()
                runOnUiThread {
                    showToast(getString(R.string.parkour_checkpoint_toast, event.checkpoint))
                }
            }
            GameEvent.Type.PARKOUR_RESPAWN -> {
                runOnUiThread {
                    showToast(getString(R.string.parkour_respawn_toast, event.checkpoint))
                }
            }
            GameEvent.Type.PARKOUR_FINISH -> {
                audio.playChime()
                val formatted = String.format(Locale.US, "%d:%04.1f", (event.timeSec / 60f).toInt(), event.timeSec % 60f)
                runOnUiThread {
                    showToast(getString(R.string.parkour_finish_toast, formatted))
                }
            }
        }
    }

    private fun showToast(message: String) {
        lastToastSeq++
        hudState = hudState.copy(toastMessage = message, toastSeq = lastToastSeq)
    }

    private fun persistSettings() {
        saveStore.saveSettings(
            com.example.data.SavedSettings(
                preset = hudState.preset,
                mood = hudState.mood,
                renderRadius = hudState.renderRadius,
                lookSensitivity = hudState.lookSensitivity,
                isMuted = hudState.isMuted,
                activeSlot = hudState.activeSlot,
                hotbar = hudState.hotbar,
            )
        )
    }

    private fun persistCurrentState() {
        persistSettings()
        saveStore.savePlayerState(
            preset = world.preset,
            pos = Vec3f(player.x, player.y, player.z),
            yaw = player.yaw,
            pitch = player.pitch,
            isFlying = player.isFlying,
        )
        saveStore.saveDeltas(world.preset, world.getDeltasSnapshot())
    }

    private fun hideSystemBarsSoftly() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView.onResume()
        audio.setRainActive(hudState.mood.isRaining)
    }

    override fun onPause() {
        persistCurrentState()
        audio.setRainActive(false)
        glSurfaceView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        renderer.shutdown()
        audio.release()
        super.onDestroy()
    }
}
