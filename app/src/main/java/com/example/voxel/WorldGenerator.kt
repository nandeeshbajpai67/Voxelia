package com.example.voxel

import kotlin.math.abs
import kotlin.math.hypot

data class Vec3i(val x: Int, val y: Int, val z: Int)
data class Vec3f(val x: Float, val y: Float, val z: Float)

/** Deterministic procedural terrain generator for all 4 Voxelia presets. */
object WorldGenerator {

    private const val WATER_LEVEL_MEADOW = 10
    private const val WATER_LEVEL_SAKURA = 9

    val PARKOUR_CHECKPOINTS: List<Vec3i> = listOf(
        Vec3i(0, 10, 0),
        Vec3i(0, 12, -13),
        Vec3i(13, 15, -18),
        Vec3i(24, 18, -8),
        Vec3i(20, 21, 9),
        Vec3i(4, 24, 18),
        Vec3i(-12, 26, 12),
    )

    fun defaultSpawn(preset: WorldPreset): Vec3f = when (preset) {
        WorldPreset.MEADOW_VALLEY -> Vec3f(0.5f, 16.2f, 0.5f)
        WorldPreset.SAKURA_ISLES -> Vec3f(0.5f, 15.2f, 2.5f)
        WorldPreset.SKY_PARKOUR -> Vec3f(0.5f, 11.8f, 0.5f)
        WorldPreset.NEON_CYBER -> Vec3f(0.5f, 12.2f, 0.5f)
    }

    fun generateChunk(preset: WorldPreset, cx: Int, cz: Int): Chunk {
        val chunk = Chunk(cx, cz)
        val noise = SeededNoise(preset.seed)
        when (preset) {
            WorldPreset.MEADOW_VALLEY -> generateMeadow(chunk, noise)
            WorldPreset.SAKURA_ISLES -> generateSakura(chunk, noise)
            WorldPreset.SKY_PARKOUR -> generateSkyParkour(chunk, noise)
            WorldPreset.NEON_CYBER -> generateNeonCyber(chunk, noise)
        }
        return chunk
    }

    private fun generateMeadow(chunk: Chunk, noise: SeededNoise) {
        val baseX = chunk.cx * Chunk.SIZE_X
        val baseZ = chunk.cz * Chunk.SIZE_Z

        for (lx in 0 until Chunk.SIZE_X) {
            val wx = baseX + lx
            for (lz in 0 until Chunk.SIZE_Z) {
                val wz = baseZ + lz
                val hBase = noise.fbm2D(wx * 0.032f, wz * 0.032f, 4)
                val ridge = noise.value2D(wx * 0.08f + 50f, wz * 0.08f - 30f)
                var h = (7f + hBase * 12f + (if (ridge > 0.72f) (ridge - 0.72f) * 16f else 0f)).toInt()
                    .coerceIn(4, 24)

                // Keep spawn meadow gently flat
                val distSpawn = hypot(wx.toDouble(), wz.toDouble()).toFloat()
                if (distSpawn < 7f) {
                    h = (h * (distSpawn / 7f) + 13f * (1f - distSpawn / 7f)).toInt()
                }

                for (y in 0..h) {
                    val b = when {
                        y == 0 -> BlockType.OBSIDIAN
                        y >= 20 -> BlockType.SNOW
                        y == h && h <= WATER_LEVEL_MEADOW + 1 -> BlockType.SAND
                        y == h -> BlockType.GRASS
                        y >= h - 2 && h > WATER_LEVEL_MEADOW + 1 -> BlockType.DIRT
                        y >= h - 1 -> BlockType.SAND
                        else -> BlockType.STONE
                    }
                    chunk.set(lx, y, lz, b.id)
                }

                if (h < WATER_LEVEL_MEADOW) {
                    for (y in (h + 1)..WATER_LEVEL_MEADOW) {
                        chunk.set(lx, y, lz, BlockType.WATER.id)
                    }
                }

                // Oak trees & lanterns safely away from chunk border using fast cell-based placement
                if (h > WATER_LEVEL_MEADOW + 1 && h < 19 && lx in 2..13 && lz in 2..13 && distSpawn > 4.2f) {
                    val isTreeSlot = Math.floorMod(wx, 5) == 2 && Math.floorMod(wz, 5) == 2
                    val tHash = noise.hash2D(wx * 3 + 11, wz * 3 - 7)
                    if (isTreeSlot && tHash > 0.42f) {
                        placeOakTree(chunk, lx, h + 1, lz, noise.hash2D(wx, wz))
                    } else if (tHash in 0.008f..0.015f) {
                        // Cozy glowing meadow lantern post
                        chunk.set(lx, h + 1, lz, BlockType.OAK_LOG.id)
                        chunk.set(lx, h + 2, lz, BlockType.GLOWSTONE.id)
                    }
                }
            }
        }
        // Subtle glowstone shrine lantern right near spawn
        if (chunk.cx == 0 && chunk.cz == 0) {
            placePostLantern(chunk, 3, 14, 3, BlockType.OAK_LOG, BlockType.GLOWSTONE)
            placePostLantern(chunk, 12, 14, 12, BlockType.OAK_LOG, BlockType.GLOWSTONE)
        }
    }

    private fun generateSakura(chunk: Chunk, noise: SeededNoise) {
        val baseX = chunk.cx * Chunk.SIZE_X
        val baseZ = chunk.cz * Chunk.SIZE_Z

        for (lx in 0 until Chunk.SIZE_X) {
            val wx = baseX + lx
            for (lz in 0 until Chunk.SIZE_Z) {
                val wz = baseZ + lz
                val isleNoise = noise.fbm2D(wx * 0.042f, wz * 0.042f, 3)
                val channel = abs(noise.value2D(wx * 0.025f + 100f, wz * 0.025f) - 0.5f)
                var h = (6f + isleNoise * 13f).toInt().coerceIn(4, 21)

                // Serene winding canal
                if (channel < 0.085f) {
                    h = minOf(h, 6)
                }

                // Gentle central plateau at spawn
                val distSpawn = hypot(wx.toDouble(), wz.toDouble()).toFloat()
                if (distSpawn < 8f) {
                    h = 12
                }

                for (y in 0..h) {
                    val b = when {
                        y == 0 -> BlockType.OBSIDIAN
                        y == h && h <= WATER_LEVEL_SAKURA -> BlockType.SAND
                        y == h && isleNoise > 0.72f -> BlockType.SNOW
                        y == h -> BlockType.GRASS
                        y >= h - 2 -> BlockType.DIRT
                        else -> BlockType.STONE
                    }
                    chunk.set(lx, y, lz, b.id)
                }

                if (h < WATER_LEVEL_SAKURA) {
                    for (y in (h + 1)..WATER_LEVEL_SAKURA) {
                        chunk.set(lx, y, lz, BlockType.WATER.id)
                    }
                }

                // Sakura cherry blossom trees & stone lanterns with fast cell-based spacing
                if (h > WATER_LEVEL_SAKURA && h < 18 && lx in 2..13 && lz in 2..13 && distSpawn > 4.2f) {
                    val isTreeSlot = Math.floorMod(wx, 5) == 3 && Math.floorMod(wz, 5) == 1
                    val tHash = noise.hash2D(wx * 5 + 17, wz * 5 + 23)
                    if (isTreeSlot && tHash > 0.34f) {
                        placeSakuraTree(chunk, lx, h + 1, lz)
                    } else if (tHash in 0.005f..0.015f) {
                        placePostLantern(chunk, lx, h + 1, lz, BlockType.COBBLESTONE, BlockType.GLOWSTONE)
                    }
                }
            }
        }

        // Cozy wooden garden bridge & lanterns around spawn chunk
        if (chunk.cx == 0 && chunk.cz == 0) {
            for (x in 2..8) {
                for (z in 2..6) {
                    chunk.set(x, 12, z, BlockType.OAK_PLANKS.id)
                }
            }
            placePostLantern(chunk, 2, 13, 2, BlockType.COBBLESTONE, BlockType.GLOWSTONE)
            placePostLantern(chunk, 8, 13, 2, BlockType.COBBLESTONE, BlockType.GLOWSTONE)
            placeSakuraTree(chunk, 12, 13, 11)
        }
    }

    private fun generateSkyParkour(chunk: Chunk, noise: SeededNoise) {
        val baseX = chunk.cx * Chunk.SIZE_X
        val baseZ = chunk.cz * Chunk.SIZE_Z

        // 1. Place major checkpoint islands
        for ((idx, cp) in PARKOUR_CHECKPOINTS.withIndex()) {
            val radius = if (idx == 0) 4 else 3
            for (dx in -radius..radius) {
                for (dz in -radius..radius) {
                    val wx = cp.x + dx
                    val wz = cp.z + dz
                    if (wx !in baseX until (baseX + Chunk.SIZE_X) || wz !in baseZ until (baseZ + Chunk.SIZE_Z)) continue
                    val dist = hypot(dx.toDouble(), dz.toDouble()).toFloat()
                    if (dist <= radius + 0.35f) {
                        val lx = wx - baseX
                        val lz = wz - baseZ
                        val depth = (radius + 1.5f - dist).toInt().coerceAtLeast(1)
                        for (dy in 0 until depth) {
                            val y = cp.y - dy
                            if (y !in 0 until Chunk.SIZE_Y) continue
                            val block = when {
                                dy == 0 && dx == 0 && dz == 0 -> if (idx == PARKOUR_CHECKPOINTS.lastIndex) BlockType.NEON_CYAN else BlockType.GLOWSTONE
                                dy == 0 -> if (idx == 0) BlockType.GRASS else if (idx % 2 == 1) BlockType.SAKURA_LEAVES else BlockType.SNOW
                                dy == 1 -> if (idx == 0) BlockType.DIRT else BlockType.COBBLESTONE
                                else -> BlockType.STONE
                            }
                            chunk.set(lx, y, lz, block.id)
                        }
                        // Glowing corner beacon pillars on checkpoints
                        if (abs(dx) == 0 && abs(dz) == 0 && idx > 0) {
                            val beaconBlock = if (idx == PARKOUR_CHECKPOINTS.lastIndex) BlockType.NEON_CYAN else BlockType.GLOWSTONE
                            if (cp.y + 1 < Chunk.SIZE_Y) chunk.set(lx, cp.y + 1, lz, BlockType.GLASS.id)
                            if (cp.y + 2 < Chunk.SIZE_Y) chunk.set(lx, cp.y + 2, lz, beaconBlock.id)
                        }
                    }
                }
            }
        }

        // 2. Stepping blocks connecting consecutive checkpoints
        for (i in 0 until PARKOUR_CHECKPOINTS.size - 1) {
            val a = PARKOUR_CHECKPOINTS[i]
            val b = PARKOUR_CHECKPOINTS[i + 1]
            val steps = 4
            for (s in 1 until steps) {
                val t = s.toFloat() / steps.toFloat()
                val px = (a.x + (b.x - a.x) * t).toInt()
                val py = (a.y + (b.y - a.y) * t).toInt()
                val pz = (a.z + (b.z - a.z) * t).toInt()
                for (dx in -1..1) {
                    for (dz in -1..1) {
                        if (abs(dx) + abs(dz) > 1) continue
                        val wx = px + dx
                        val wz = pz + dz
                        if (wx in baseX until (baseX + Chunk.SIZE_X) && wz in baseZ until (baseZ + Chunk.SIZE_Z) && py in 0 until Chunk.SIZE_Y) {
                            val block = if (dx == 0 && dz == 0) {
                                if (s % 2 == 0) BlockType.NEON_CYAN else BlockType.GLOWSTONE
                            } else {
                                BlockType.OAK_PLANKS
                            }
                            chunk.set(wx - baseX, py, wz - baseZ, block.id)
                        }
                    }
                }
            }
        }

        // 3. Decorative distant floating cloud-islets
        val isletChance = noise.hash2D(chunk.cx * 7 + 3, chunk.cz * 11 - 5)
        if (isletChance > 0.65f && (abs(chunk.cx) > 1 || abs(chunk.cz) > 1)) {
            val ix = 7
            val iz = 7
            val iy = 8 + (noise.hash2D(chunk.cx, chunk.cz) * 14).toInt()
            for (dx in -2..2) {
                for (dz in -2..2) {
                    if (dx * dx + dz * dz <= 5) {
                        chunk.set(ix + dx, iy, iz + dz, BlockType.GRASS.id)
                        if (dx * dx + dz * dz <= 2) {
                            chunk.set(ix + dx, iy - 1, iz + dz, BlockType.STONE.id)
                        }
                    }
                }
            }
            chunk.set(ix, iy + 1, iz, BlockType.GLOWSTONE.id)
        }
    }

    private fun generateNeonCyber(chunk: Chunk, noise: SeededNoise) {
        val baseX = chunk.cx * Chunk.SIZE_X
        val baseZ = chunk.cz * Chunk.SIZE_Z

        for (lx in 0 until Chunk.SIZE_X) {
            val wx = baseX + lx
            for (lz in 0 until Chunk.SIZE_Z) {
                val wz = baseZ + lz

                // Terraced futuristic cyber-grid plateaus
                val gridX = Math.floorMod(wx, 8)
                val gridZ = Math.floorMod(wz, 8)
                val cellNoise = noise.value2D((wx / 8) * 0.65f, (wz / 8) * 0.65f)
                var topY = when {
                    cellNoise > 0.78f -> 15
                    cellNoise > 0.56f -> 12
                    cellNoise > 0.34f -> 9
                    else -> 7
                }

                // Wide open obsidian plaza around spawn
                val distSpawn = hypot(wx.toDouble(), wz.toDouble()).toFloat()
                if (distSpawn < 9f) topY = 10

                for (y in 0..topY) {
                    val isTrim = y == topY && (gridX == 0 || gridZ == 0)
                    val isCross = y == topY && gridX == 4 && gridZ == 4
                    val b = when {
                        isTrim && topY >= 12 -> BlockType.NEON_CYAN
                        isTrim -> if ((Math.floorDiv(wx, 8) + Math.floorDiv(wz, 8)) % 2 == 0) BlockType.NEON_CYAN else BlockType.OBSIDIAN
                        isCross -> BlockType.GLOWSTONE
                        y == topY && topY == 7 -> BlockType.GLASS
                        y == topY -> BlockType.OBSIDIAN
                        else -> BlockType.OBSIDIAN
                    }
                    chunk.set(lx, y, lz, b.id)
                }

                // Sleek cyber monolith spires
                if (distSpawn > 10f && gridX == 4 && gridZ == 4 && noise.hash2D(Math.floorDiv(wx, 8), Math.floorDiv(wz, 8)) > 0.72f) {
                    val height = 5 + (noise.hash2D(wx, wz) * 7).toInt()
                    for (dy in 1..height) {
                        val yy = topY + dy
                        if (yy >= Chunk.SIZE_Y) break
                        val b = if (dy == height || dy % 3 == 0) BlockType.NEON_CYAN else BlockType.GLASS
                        chunk.set(lx, yy, lz, b.id)
                    }
                }
            }
        }

        // Illuminated spawn sky-frame arches
        if (chunk.cx == 0 && chunk.cz == 0) {
            for (i in 4..12) {
                chunk.set(i, 10, 4, BlockType.NEON_CYAN.id)
                chunk.set(i, 10, 12, BlockType.NEON_CYAN.id)
                chunk.set(4, 10, i, BlockType.NEON_CYAN.id)
                chunk.set(12, 10, i, BlockType.NEON_CYAN.id)
            }
            for (y in 11..15) {
                chunk.set(4, y, 4, BlockType.OBSIDIAN.id)
                chunk.set(12, y, 4, BlockType.OBSIDIAN.id)
            }
            for (x in 4..12) {
                chunk.set(x, 16, 4, BlockType.NEON_CYAN.id)
            }
        }
    }

    private fun placeOakTree(chunk: Chunk, lx: Int, baseY: Int, lz: Int, rand: Float) {
        val trunkH = 4 + (rand * 2).toInt()
        for (y in 0 until trunkH) {
            chunk.set(lx, baseY + y, lz, BlockType.OAK_LOG.id)
        }
        val crownY = baseY + trunkH - 1
        for (dy in 0..2) {
            val r = if (dy == 2) 1 else 2
            for (dx in -r..r) {
                for (dz in -r..r) {
                    if (dy == 0 && abs(dx) == 2 && abs(dz) == 2) continue
                    val tx = lx + dx
                    val tz = lz + dz
                    val ty = crownY + dy
                    if (tx in 0 until Chunk.SIZE_X && tz in 0 until Chunk.SIZE_Z && ty < Chunk.SIZE_Y) {
                        if (chunk.get(tx, ty, tz).toInt() == 0) {
                            chunk.set(tx, ty, tz, BlockType.OAK_LEAVES.id)
                        }
                    }
                }
            }
        }
    }

    private fun placeSakuraTree(chunk: Chunk, lx: Int, baseY: Int, lz: Int) {
        val trunkH = 4
        for (y in 0 until trunkH) {
            chunk.set(lx, baseY + y, lz, BlockType.OAK_LOG.id)
        }
        val crownY = baseY + trunkH - 1
        for (dy in 0..2) {
            val r = if (dy == 2) 1 else 2
            for (dx in -r..r) {
                for (dz in -r..r) {
                    if (dy < 2 && abs(dx) == 2 && abs(dz) == 2) continue
                    val tx = lx + dx
                    val tz = lz + dz
                    val ty = crownY + dy
                    if (tx in 0 until Chunk.SIZE_X && tz in 0 until Chunk.SIZE_Z && ty < Chunk.SIZE_Y) {
                        if (chunk.get(tx, ty, tz).toInt() == 0) {
                            chunk.set(tx, ty, tz, BlockType.SAKURA_LEAVES.id)
                        }
                    }
                }
            }
        }
    }

    private fun placePostLantern(
        chunk: Chunk,
        lx: Int,
        baseY: Int,
        lz: Int,
        post: BlockType,
        light: BlockType,
    ) {
        if (lx !in 0 until Chunk.SIZE_X || lz !in 0 until Chunk.SIZE_Z) return
        if (baseY + 1 >= Chunk.SIZE_Y) return
        chunk.set(lx, baseY, lz, post.id)
        chunk.set(lx, baseY + 1, lz, light.id)
    }
}
