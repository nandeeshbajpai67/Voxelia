package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.GlassBg
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.TextPrimary
import com.example.voxel.BlockType

/** Frosted dark-glass hotbar displaying miniature procedural isometric block icons. */
@Composable
fun BlockHotbar(
    slots: List<BlockType>,
    visibleCount: Int,
    activeIndex: Int,
    blockIcons: Map<BlockType, ImageBitmap>,
    showBlockLabel: Boolean,
    onSelectSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shownSlots = slots.take(visibleCount)
    val safeActive = activeIndex.coerceIn(0, (shownSlots.size - 1).coerceAtLeast(0))
    val activeBlock = shownSlots.getOrNull(safeActive)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(
            visible = showBlockLabel && activeBlock != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (activeBlock != null) {
                GlassPanel(
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = activeBlock.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        GlassPanel(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.testTag("hotbar_panel"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                shownSlots.forEachIndexed { index, block ->
                    val selected = index == safeActive
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(if (visibleCount <= 7) 40.dp else 44.dp)
                            .testTag("hotbar_slot_$index")
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) CyanGlow else Color(0x38050812))
                            .border(
                                BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) CyanAccent else Color(0x22FFFFFF),
                                ),
                                RoundedCornerShape(11.dp),
                            )
                            .clickable { onSelectSlot(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        blockIcons[block]?.let { bmp ->
                            Image(
                                bitmap = bmp,
                                contentDescription = "${stringResource(R.string.cd_block_icon)}: ${block.displayName}",
                                modifier = Modifier.size(if (visibleCount <= 7) 30.dp else 34.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
