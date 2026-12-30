package com.example.ui

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.engine.EngineTelemetry
import com.example.ui.theme.AmberWarm
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldFps
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voxel.AtmosphereMood
import com.example.voxel.BlockType
import com.example.voxel.WorldGenerator
import com.example.voxel.WorldPreset
import kotlinx.coroutines.delay
import java.util.Locale

data class VoxeliaHudState(
    val preset: WorldPreset = WorldPreset.MEADOW_VALLEY,
    val mood: AtmosphereMood = AtmosphereMood.GOLDEN_DAY,
    val hotbar: List<BlockType> = BlockType.DEFAULT_HOTBAR,
    val activeSlot: Int = 0,
    val isFlying: Boolean = false,
    val isMuted: Boolean = false,
    val renderRadius: Int = 2,
    val lookSensitivity: Float = 0.24f,
    val telemetry: EngineTelemetry = EngineTelemetry(),
    val toastMessage: String? = null,
    val toastSeq: Int = 0,
)

@Composable
fun VoxeliaGameScreen(
    glSurfaceView: GLSurfaceView,
    state: VoxeliaHudState,
    blockIcons: Map<BlockType, ImageBitmap>,
    onMove: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onBreak: () -> Unit,
    onPlace: () -> Unit,
    onJumpHeld: (Boolean) -> Unit,
    onDescendHeld: (Boolean) -> Unit,
    onSelectSlot: (Int) -> Unit,
    onPickPaletteBlock: (BlockType) -> Unit,
    onToggleFly: () -> Unit,
    onSelectMood: (AtmosphereMood) -> Unit,
    onSelectPreset: (WorldPreset) -> Unit,
    onToggleMute: () -> Unit,
    onRenderRadiusChange: (Int) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onRespawn: () -> Unit,
    onResetWorld: () -> Unit,
) {
    var activeModal by remember { mutableStateOf(HudModal.NONE) }
    var showSlotName by remember { mutableStateOf(false) }

    // Transient active block name badge whenever the hotbar selection changes
    LaunchedEffect(state.activeSlot, state.hotbar) {
        showSlotName = true
        delay(1700)
        showSlotName = false
    }

    // Back button closes any active dark-glass modal before leaving the app
    BackHandler(enabled = activeModal != HudModal.NONE) {
        activeModal = HudModal.NONE
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wideLayout = maxWidth >= 620.dp
        val hotbarCount = if (wideLayout) 9 else 7

        // 1. Live full-bleed 3D OpenGL ES 2.0 voxel world
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Smooth multi-touch camera look drag layer (covers whole playfield behind HUD buttons)
        if (activeModal == HudModal.NONE) {
            CameraLookSurface(
                sensitivity = state.lookSensitivity,
                onLookDelta = onLookDelta,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 3. Minimal Center Crosshair (+)
        CrosshairOverlay(
            hasTarget = state.telemetry.hasTarget,
            modifier = Modifier.align(Alignment.Center),
        )

        // 4. Floating HUD Layer respecting safe areas / notches / gesture bars
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // Top-Left: FPS badge + Coordinates + World Preset (+ Parkour timer when active)
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassPanel(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("hud_telemetry_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // FPS pill dot
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.telemetry.fps >= 45) EmeraldFps else AmberWarm
                                )
                        )
                        Text(
                            text = "${state.telemetry.fps} FPS",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.telemetry.fps >= 45) EmeraldFps else AmberWarm,
                        )
                        Text(
                            text = "${state.telemetry.x.toInt()} / ${state.telemetry.y.toInt()} / ${state.telemetry.z.toInt()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPanel(shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = state.preset.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(state.preset.accentColorHex),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }

                    if (state.preset == WorldPreset.SKY_PARKOUR) {
                        GlassPanel(shape = RoundedCornerShape(10.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = AmberWarm,
                                    modifier = Modifier.size(12.dp),
                                )
                                val formatted = formatRunTime(state.telemetry.parkourTimeSec)
                                val cpTotal = WorldGenerator.PARKOUR_CHECKPOINTS.size - 1
                                Text(
                                    text = "$formatted · CP ${state.telemetry.checkpointIndex}/$cpTotal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarm,
                                )
                            }
                        }
                    }
                }
            }

            // Top-Right: Quick-access Glass Icon Pills
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (wideLayout) {
                    QuickBarButtons(state, onToggleFly, onToggleMute) { activeModal = it }
                } else {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            GlassIconPill(
                                icon = Icons.Rounded.Flight,
                                contentDescription = stringResource(R.string.action_fly),
                                testTag = "btn_toggle_fly",
                                isActive = state.isFlying,
                                onClick = onToggleFly,
                            )
                            GlassIconPill(
                                icon = Icons.Rounded.WbSunny,
                                contentDescription = stringResource(R.string.action_mood),
                                testTag = "btn_open_moods",
                                isActive = activeModal == HudModal.MOODS,
                                accentColor = Color(state.mood.accentColorHex),
                                onClick = { activeModal = HudModal.MOODS },
                            )
                            GlassIconPill(
                                icon = Icons.Rounded.Public,
                                contentDescription = stringResource(R.string.action_world),
                                testTag = "btn_open_worlds",
                                isActive = activeModal == HudModal.WORLDS,
                                accentColor = Color(state.preset.accentColorHex),
                                onClick = { activeModal = HudModal.WORLDS },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            GlassIconPill(
                                icon = Icons.Rounded.GridView,
                                contentDescription = stringResource(R.string.action_palette),
                                testTag = "btn_open_palette",
                                isActive = activeModal == HudModal.PALETTE,
                                onClick = { activeModal = HudModal.PALETTE },
                            )
                            GlassIconPill(
                                icon = if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.action_sound),
                                testTag = "btn_toggle_sound",
                                isActive = !state.isMuted,
                                onClick = onToggleMute,
                            )
                            GlassIconPill(
                                icon = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.action_settings),
                                testTag = "btn_open_settings",
                                isActive = activeModal == HudModal.SETTINGS,
                                onClick = { activeModal = HudModal.SETTINGS },
                            )
                        }
                    }
                }
            }

            // Transient Toast pill near top center
            AnimatedVisibility(
                visible = state.toastMessage != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp),
            ) {
                state.toastMessage?.let { msg ->
                    GlassPanel(shape = RoundedCornerShape(20.dp), borderColor = CyanAccent.copy(alpha = 0.65f)) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // Bottom Controls: Joystick (left), Action Cluster (right), Hotbar (bottom center)
            if (wideLayout) {
                VirtualJoystick(
                    onMove = onMove,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 10.dp),
                )
                BlockHotbar(
                    slots = state.hotbar,
                    visibleCount = hotbarCount,
                    activeIndex = state.activeSlot,
                    blockIcons = blockIcons,
                    showBlockLabel = showSlotName,
                    onSelectSlot = onSelectSlot,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp),
                )
                ActionCluster(
                    isFlying = state.isFlying,
                    onBreak = onBreak,
                    onPlace = onPlace,
                    onJumpHeld = onJumpHeld,
                    onDescendHeld = onDescendHeld,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 10.dp),
                )
            } else {
                // Compact portrait layout keeps joystick and buttons cleanly above the hotbar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        VirtualJoystick(
                            onMove = onMove,
                            size = 110.dp,
                            thumbSize = 44.dp,
                        )
                        ActionCluster(
                            isFlying = state.isFlying,
                            onBreak = onBreak,
                            onPlace = onPlace,
                            onJumpHeld = onJumpHeld,
                            onDescendHeld = onDescendHeld,
                        )
                    }

                    BlockHotbar(
                        slots = state.hotbar,
                        visibleCount = hotbarCount,
                        activeIndex = state.activeSlot,
                        blockIcons = blockIcons,
                        showBlockLabel = showSlotName,
                        onSelectSlot = onSelectSlot,
                    )
                }
            }
        }

        // 5. Dark Glass Modals
        when (activeModal) {
            HudModal.PALETTE -> PaletteModal(
                selectedBlock = state.hotbar.getOrElse(state.activeSlot) { BlockType.GRASS },
                blockIcons = blockIcons,
                onPickBlock = { block ->
                    onPickPaletteBlock(block)
                    activeModal = HudModal.NONE
                },
                onDismiss = { activeModal = HudModal.NONE },
            )
            HudModal.WORLDS -> WorldPresetModal(
                currentPreset = state.preset,
                onSelectPreset = { preset ->
                    onSelectPreset(preset)
                    activeModal = HudModal.NONE
                },
                onDismiss = { activeModal = HudModal.NONE },
            )
            HudModal.MOODS -> MoodModal(
                currentMood = state.mood,
                onSelectMood = { mood ->
                    onSelectMood(mood)
                    activeModal = HudModal.NONE
                },
                onDismiss = { activeModal = HudModal.NONE },
            )
            HudModal.SETTINGS -> SettingsModal(
                renderRadius = state.renderRadius,
                lookSensitivity = state.lookSensitivity,
                onRenderRadiusChange = onRenderRadiusChange,
                onSensitivityChange = onSensitivityChange,
                onRespawn = {
                    onRespawn()
                    activeModal = HudModal.NONE
                },
                onResetWorld = {
                    onResetWorld()
                    activeModal = HudModal.NONE
                },
                onDismiss = { activeModal = HudModal.NONE },
            )
            HudModal.NONE -> Unit
        }
    }
}

@Composable
private fun QuickBarButtons(
    state: VoxeliaHudState,
    onToggleFly: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenModal: (HudModal) -> Unit,
) {
    GlassIconPill(
        icon = Icons.Rounded.Flight,
        contentDescription = stringResource(R.string.action_fly),
        testTag = "btn_toggle_fly",
        isActive = state.isFlying,
        onClick = onToggleFly,
    )
    GlassIconPill(
        icon = Icons.Rounded.WbSunny,
        contentDescription = stringResource(R.string.action_mood),
        testTag = "btn_open_moods",
        accentColor = Color(state.mood.accentColorHex),
        onClick = { onOpenModal(HudModal.MOODS) },
    )
    GlassIconPill(
        icon = Icons.Rounded.Public,
        contentDescription = stringResource(R.string.action_world),
        testTag = "btn_open_worlds",
        accentColor = Color(state.preset.accentColorHex),
        onClick = { onOpenModal(HudModal.WORLDS) },
    )
    GlassIconPill(
        icon = Icons.Rounded.GridView,
        contentDescription = stringResource(R.string.action_palette),
        testTag = "btn_open_palette",
        onClick = { onOpenModal(HudModal.PALETTE) },
    )
    GlassIconPill(
        icon = if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
        contentDescription = stringResource(R.string.action_sound),
        testTag = "btn_toggle_sound",
        isActive = !state.isMuted,
        onClick = onToggleMute,
    )
    GlassIconPill(
        icon = Icons.Rounded.Settings,
        contentDescription = stringResource(R.string.action_settings),
        testTag = "btn_open_settings",
        onClick = { onOpenModal(HudModal.SETTINGS) },
    )
}

@Composable
private fun CrosshairOverlay(
    hasTarget: Boolean,
    modifier: Modifier = Modifier,
) {
    val cd = stringResource(R.string.cd_crosshair)
    Canvas(
        modifier = modifier
            .size(22.dp)
            .semantics { contentDescription = cd },
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val arm = 7.dp.toPx()
        val gap = 2.dp.toPx()
        val stroke = if (hasTarget) 2.dp.toPx() else 1.5.dp.toPx()
        val col = if (hasTarget) CyanAccent else Color(0xCCFFFFFF)

        // Subtle dark halo for legibility on bright snow/sky
        drawLine(Color(0x66000000), Offset(cx - arm, cy), Offset(cx + arm, cy), stroke + 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(Color(0x66000000), Offset(cx, cy - arm), Offset(cx, cy + arm), stroke + 1.5.dp.toPx(), StrokeCap.Round)

        drawLine(col, Offset(cx - arm, cy), Offset(cx - gap, cy), stroke, StrokeCap.Round)
        drawLine(col, Offset(cx + gap, cy), Offset(cx + arm, cy), stroke, StrokeCap.Round)
        drawLine(col, Offset(cx, cy - arm), Offset(cx, cy - gap), stroke, StrokeCap.Round)
        drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + arm), stroke, StrokeCap.Round)
    }
}

private fun formatRunTime(sec: Float): String {
    val mins = (sec / 60f).toInt()
    val rem = sec - mins * 60f
    return String.format(Locale.US, "%d:%04.1f", mins, rem)
}
