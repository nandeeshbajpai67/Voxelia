package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DangerBreak
import com.example.ui.theme.GlassBg
import com.example.ui.theme.GlassBgSoft
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderActive
import com.example.ui.theme.TextPrimary
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Full-screen transparent look pad that tracks an independent drag pointer ID for smooth yaw/pitch. */
@Composable
fun CameraLookSurface(
    sensitivity: Float,
    onLookDelta: (yawDeg: Float, pitchDeg: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(sensitivity) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val activeId: PointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == activeId } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            onLookDelta(delta.x * sensitivity, -delta.y * sensitivity)
                            change.consume()
                        }
                    }
                }
            }
    )
}

/** Dark-glass multi-touch virtual joystick for 360-degree movement. */
@Composable
fun VirtualJoystick(
    onMove: (forward: Float, strafe: Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 116.dp,
    thumbSize: Dp = 46.dp,
) {
    val density = LocalDensity.current
    val maxRadiusPx = with(density) { ((size - thumbSize) * 0.52f).toPx() }
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    var isPressed by remember { mutableStateOf(false) }
    val joystickCd = stringResource(R.string.cd_joystick)

    Box(
        modifier = modifier
            .size(size)
            .testTag("virtual_joystick")
            .semantics { contentDescription = joystickCd }
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(GlassBgSoft, GlassBg)
                )
            )
            .border(
                BorderStroke(1.dp, if (isPressed) GlassBorderActive else GlassBorder),
                CircleShape,
            )
            .pointerInput(maxRadiusPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val activeId = down.id
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    isPressed = true

                    fun dispatch(pos: Offset) {
                        val raw = pos - center
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxRadiusPx && dist > 0f) {
                            raw * (maxRadiusPx / dist)
                        } else {
                            raw
                        }
                        thumbOffset = clamped
                        val strafe = (clamped.x / maxRadiusPx).coerceIn(-1f, 1f)
                        val forward = (-clamped.y / maxRadiusPx).coerceIn(-1f, 1f)
                        onMove(forward, strafe)
                    }

                    dispatch(down.position)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == activeId } ?: break
                        if (!change.pressed) break
                        dispatch(change.position)
                        change.consume()
                    }
                    isPressed = false
                    thumbOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Subtle inner guide ring
        Box(
            modifier = Modifier
                .size(size * 0.56f)
                .border(BorderStroke(1.dp, Color(0x1EFFFFFF)), CircleShape)
        )
        // Tactile draggable thumb
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.x.roundToInt(), thumbOffset.y.roundToInt()) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(
                    if (isPressed) {
                        Brush.radialGradient(listOf(CyanAccent.copy(alpha = 0.55f), Color(0xCC132036)))
                    } else {
                        Brush.radialGradient(listOf(Color(0x55FFFFFF), Color(0x99131C2E)))
                    }
                )
                .border(
                    BorderStroke(1.dp, if (isPressed) CyanAccent else Color(0x66FFFFFF)),
                    CircleShape,
                )
        )
    }
}

/** Press-and-hold tactile circular control for multi-touch jump/ascend/descend/break/place. */
@Composable
private fun HoldActionCircle(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    accent: Color,
    diameter: Dp = 54.dp,
    onPressedChange: (Boolean) -> Unit,
    onTap: (() -> Unit)? = null,
) {
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(diameter)
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription }
            .clip(CircleShape)
            .background(
                if (pressed) accent.copy(alpha = 0.34f) else GlassBg
            )
            .border(
                BorderStroke(1.dp, if (pressed) accent else GlassBorder),
                CircleShape,
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val activeId = down.id
                    pressed = true
                    onPressedChange(true)
                    onTap?.invoke()
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == activeId } ?: break
                        if (!change.pressed) break
                        change.consume()
                    }
                    pressed = false
                    onPressedChange(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (pressed) Color.White else accent.copy(alpha = 0.92f),
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Ergonomic right-bottom multi-touch cluster: Break, Place, Jump/Ascend, and Descend (when flying). */
@Composable
fun ActionCluster(
    isFlying: Boolean,
    onBreak: () -> Unit,
    onPlace: () -> Unit,
    onJumpHeld: (Boolean) -> Unit,
    onDescendHeld: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Jump / Ascend & Descend row
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                visible = isFlying,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                HoldActionCircle(
                    icon = Icons.Rounded.ArrowDownward,
                    contentDescription = stringResource(R.string.action_down),
                    testTag = "btn_descend",
                    accent = CyanAccent,
                    diameter = 50.dp,
                    onPressedChange = onDescendHeld,
                )
            }
            HoldActionCircle(
                icon = Icons.Rounded.ArrowUpward,
                contentDescription = if (isFlying) stringResource(R.string.action_up) else stringResource(R.string.action_jump),
                testTag = "btn_jump",
                accent = if (isFlying) CyanAccent else TextPrimary,
                diameter = 54.dp,
                onPressedChange = onJumpHeld,
            )
        }

        // Break & Place row
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HoldActionCircle(
                icon = Icons.Rounded.Construction,
                contentDescription = stringResource(R.string.action_break),
                testTag = "btn_break",
                accent = DangerBreak,
                diameter = 56.dp,
                onPressedChange = {},
                onTap = onBreak,
            )
            HoldActionCircle(
                icon = Icons.Rounded.AddBox,
                contentDescription = stringResource(R.string.action_place),
                testTag = "btn_place",
                accent = CyanAccent,
                diameter = 56.dp,
                onPressedChange = {},
                onTap = onPlace,
            )
        }
    }
}
