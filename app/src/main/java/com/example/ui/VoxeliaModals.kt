package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DangerBreak
import com.example.ui.theme.GlassBgStrong
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voxel.AtmosphereMood
import com.example.voxel.BlockType
import com.example.voxel.WorldPreset

enum class HudModal {
    NONE,
    PALETTE,
    WORLDS,
    MOODS,
    SETTINGS,
}

@Composable
fun ModalBackdrop(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88050812))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(
            shape = RoundedCornerShape(22.dp),
            backgroundColor = GlassBgStrong,
            borderColor = Color(0x40FFFFFF),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {},
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        if (subtitle != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("modal_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = TextSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
fun PaletteModal(
    selectedBlock: BlockType,
    blockIcons: Map<BlockType, ImageBitmap>,
    onPickBlock: (BlockType) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBackdrop(
        title = stringResource(R.string.palette_title),
        subtitle = stringResource(R.string.palette_subtitle),
        onDismiss = onDismiss,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 86.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(340.dp),
        ) {
            items(BlockType.PALETTE, key = { it.id }) { block ->
                val isSelected = block == selectedBlock
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) CyanAccent.copy(alpha = 0.20f) else Color(0x36060A14))
                        .border(
                            BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) CyanAccent else Color(0x26FFFFFF),
                            ),
                            RoundedCornerShape(14.dp),
                        )
                        .testTag("palette_block_${block.id}")
                        .clickable { onPickBlock(block) }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    blockIcons[block]?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = block.displayName,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = block.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) CyanAccent else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (block.isEmissive || block.isTranslucent) {
                        Text(
                            text = if (block.isEmissive) "GLOW" else "CLEAR",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (block.isEmissive) Color(0xFFFFD86F) else Color(0xFF7BE9FF),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WorldPresetModal(
    currentPreset: WorldPreset,
    onSelectPreset: (WorldPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBackdrop(
        title = stringResource(R.string.world_title),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WorldPreset.entries.forEach { preset ->
                val accent = Color(preset.accentColorHex)
                val icon: ImageVector = when (preset) {
                    WorldPreset.MEADOW_VALLEY -> Icons.Rounded.Park
                    WorldPreset.SAKURA_ISLES -> Icons.Rounded.AutoAwesome
                    WorldPreset.SKY_PARKOUR -> Icons.Rounded.Terrain
                    WorldPreset.NEON_CYBER -> Icons.Rounded.Landscape
                }
                val selected = preset == currentPreset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accent.copy(alpha = 0.18f) else Color(0x36060A14))
                        .border(
                            BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) accent else Color(0x28FFFFFF),
                            ),
                            RoundedCornerShape(14.dp),
                        )
                        .testTag("world_preset_${preset.id}")
                        .clickable { onSelectPreset(preset) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = accent)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MoodModal(
    currentMood: AtmosphereMood,
    onSelectMood: (AtmosphereMood) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBackdrop(
        title = stringResource(R.string.mood_title),
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AtmosphereMood.entries.forEach { mood ->
                val accent = Color(mood.accentColorHex)
                val icon = when (mood) {
                    AtmosphereMood.GOLDEN_DAY -> Icons.Rounded.WbSunny
                    AtmosphereMood.VICE_SUNSET -> Icons.Rounded.WbTwilight
                    AtmosphereMood.STARRY_NIGHT -> Icons.Rounded.Bedtime
                    AtmosphereMood.COZY_RAIN -> Icons.Rounded.Grain
                }
                val selected = mood == currentMood
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accent.copy(alpha = 0.18f) else Color(0x36060A14))
                        .border(
                            BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) accent else Color(0x28FFFFFF),
                            ),
                            RoundedCornerShape(14.dp),
                        )
                        .testTag("mood_option_${mood.id}")
                        .clickable { onSelectMood(mood) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = accent)
                    }
                    Text(
                        text = mood.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsModal(
    renderRadius: Int,
    lookSensitivity: Float,
    onRenderRadiusChange: (Int) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onRespawn: () -> Unit,
    onResetWorld: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBackdrop(
        title = stringResource(R.string.settings_title),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Render Distance selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_render_distance),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "3×3", 2 to "5×5", 3 to "7×7").forEach { (r, label) ->
                        val active = r == renderRadius
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("render_radius_$r")
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) CyanAccent.copy(alpha = 0.22f) else Color(0x36060A14))
                                .border(
                                    BorderStroke(1.dp, if (active) CyanAccent else GlassBorder),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable { onRenderRadiusChange(r) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) CyanAccent else TextPrimary,
                            )
                        }
                    }
                }
            }

            // Look Sensitivity Slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_sensitivity),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${(lookSensitivity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent,
                    )
                }
                Slider(
                    value = lookSensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.10f..0.55f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanAccent,
                        activeTrackColor = CyanAccent,
                        inactiveTrackColor = Color(0x38FFFFFF),
                    ),
                    modifier = Modifier.testTag("sensitivity_slider"),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onRespawn,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_respawn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Respawn",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                }

                Button(
                    onClick = onResetWorld,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerBreak.copy(alpha = 0.22f),
                        contentColor = DangerBreak,
                    ),
                    border = BorderStroke(1.dp, DangerBreak.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_reset_world"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_saved_note),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
    }
}
