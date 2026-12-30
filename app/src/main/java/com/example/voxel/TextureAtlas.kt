package com.example.voxel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.abs
import kotlin.random.Random

/**
 * Generates a crisp procedural 16×16 pixel-art texture atlas (16×16 tiles -> 256×256px)
 * and miniature isometric block preview icons for the HUD hotbar and palette.
 */
object TextureAtlas {
    const val TILE_SIZE = 16
    const val GRID_TILES = 16
    const val ATLAS_SIZE = TILE_SIZE * GRID_TILES // 256
    private const val UV_EPS = 0.002f

    fun uvBounds(tileIndex: Int): FloatArray {
        val tx = tileIndex % GRID_TILES
        val ty = tileIndex / GRID_TILES
        val step = 1f / GRID_TILES
        return floatArrayOf(
            tx * step + UV_EPS,
            ty * step + UV_EPS,
            (tx + 1) * step - UV_EPS,
            (ty + 1) * step - UV_EPS,
        )
    }

    fun generateAtlasBitmap(): Bitmap {
        val pixels = IntArray(ATLAS_SIZE * ATLAS_SIZE)
        for (tile in 0..17) {
            val ox = (tile % GRID_TILES) * TILE_SIZE
            val oy = (tile / GRID_TILES) * TILE_SIZE
            val rng = Random(1337 + tile * 97)
            for (y in 0 until TILE_SIZE) {
                for (x in 0 until TILE_SIZE) {
                    val c = sampleTilePixel(tile, x, y, rng)
                    pixels[(oy + y) * ATLAS_SIZE + (ox + x)] = c
                }
            }
        }
        return Bitmap.createBitmap(pixels, ATLAS_SIZE, ATLAS_SIZE, Bitmap.Config.ARGB_8888)
    }

    fun generateBlockIcons(atlas: Bitmap): Map<BlockType, ImageBitmap> {
        val out = mutableMapOf<BlockType, ImageBitmap>()
        val size = 64
        val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        }
        val shadePaint = Paint().apply { isAntiAlias = false }
        val strokePaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = 0x38FFFFFF
        }

        for (block in BlockType.PALETTE) {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val topBmp = extractTile(atlas, block.topTile)
            val sideBmp = extractTile(atlas, block.sideTile)

            // Isometric cube coordinates
            val cx = size * 0.5f
            val topY = 8f
            val midY = 22f
            val lowY = 36f
            val botY = 56f
            val dx = 22f

            // Top diamond
            drawWarpedTile(
                canvas, topBmp,
                cx, topY,
                cx + dx, midY,
                cx, lowY,
                cx - dx, midY,
                paint, shadePaint, 0x00000000,
            )
            // Left face (slightly shaded)
            drawWarpedTile(
                canvas, sideBmp,
                cx - dx, midY,
                cx, lowY,
                cx, botY,
                cx - dx, botY - 14f,
                paint, shadePaint, 0x26000000,
            )
            // Right face (deeper shade)
            drawWarpedTile(
                canvas, sideBmp,
                cx, lowY,
                cx + dx, midY,
                cx + dx, botY - 14f,
                cx, botY,
                paint, shadePaint, 0x4E000000,
            )

            // Crisp outer edge glow for emissive blocks
            if (block.isEmissive) {
                strokePaint.color = if (block == BlockType.NEON_CYAN) 0xCC4AF7FF.toInt() else 0xCCFFDF7B.toInt()
            } else {
                strokePaint.color = 0x44FFFFFF
            }
            val outline = Path().apply {
                moveTo(cx, topY)
                lineTo(cx + dx, midY)
                lineTo(cx + dx, botY - 14f)
                lineTo(cx, botY)
                lineTo(cx - dx, botY - 14f)
                lineTo(cx - dx, midY)
                close()
            }
            canvas.drawPath(outline, strokePaint)

            topBmp.recycle()
            sideBmp.recycle()
            out[block] = bmp.asImageBitmap()
        }
        return out
    }

    private fun extractTile(atlas: Bitmap, tileIndex: Int): Bitmap {
        val ox = (tileIndex % GRID_TILES) * TILE_SIZE
        val oy = (tileIndex / GRID_TILES) * TILE_SIZE
        return Bitmap.createBitmap(atlas, ox, oy, TILE_SIZE, TILE_SIZE)
    }

    private fun drawWarpedTile(
        canvas: Canvas,
        tile: Bitmap,
        x0: Float, y0: Float,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        paint: Paint,
        shadePaint: Paint,
        tintOverlay: Int,
    ) {
        val w = tile.width.toFloat()
        val h = tile.height.toFloat()
        val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        val dst = floatArrayOf(x0, y0, x1, y1, x2, y2, x3, y3)
        val matrix = android.graphics.Matrix()
        matrix.setPolyToPoly(src, 0, dst, 0, 4)

        canvas.save()
        val path = Path().apply {
            moveTo(x0, y0)
            lineTo(x1, y1)
            lineTo(x2, y2)
            lineTo(x3, y3)
            close()
        }
        canvas.clipPath(path)
        canvas.drawBitmap(tile, matrix, paint)
        if (tintOverlay != 0) {
            shadePaint.color = tintOverlay
            canvas.drawPath(path, shadePaint)
        }
        canvas.restore()
    }

    private fun sampleTilePixel(tile: Int, x: Int, y: Int, rng: Random): Int {
        val n = rng.nextInt(-14, 15)
        return when (tile) {
            // 0: Grass Top
            0 -> {
                val tuft = if ((x * 5 + y * 11) % 17 == 0) 18 else if ((x * 3 + y * 7) % 13 == 0) -14 else 0
                val border = if (x == 0 || y == 0 || x == 15 || y == 15) -6 else 0
                rgb(86 + n / 2 + tuft + border, 184 + n + tuft + border, 76 + n / 2 + border)
            }
            // 1: Grass Side
            1 -> {
                val overhang = 3 + ((x * 7 + (x % 3) * 5) % 4)
                if (y < overhang) {
                    val edgeShade = if (y == overhang - 1) -18 else 0
                    rgb(84 + n / 2 + edgeShade, 180 + n + edgeShade, 74 + n / 2 + edgeShade)
                } else if (y == overhang) {
                    rgb(102 + n / 2, 72 + n / 2, 46 + n / 2) // shadow line under grass
                } else {
                    dirtPixel(x, y, n)
                }
            }
            // 2: Dirt
            2 -> dirtPixel(x, y, n)
            // 3: Stone
            3 -> {
                val band = if ((y / 4 + x / 6) % 2 == 0) 5 else -5
                val speck = if ((x * 13 + y * 7) % 23 == 0) -18 else if ((x * 11 + y * 19) % 29 == 0) 14 else 0
                rgb(138 + n / 2 + band + speck, 144 + n / 2 + band + speck, 154 + n / 2 + band + speck)
            }
            // 4: Cobblestone
            4 -> {
                val row = y / 4
                val off = if (row % 2 == 0) 0 else 4
                val bx = (x + off) % 8
                val by = y % 4
                val isMortar = bx == 0 || by == 0 || (by == 2 && bx == 5 && row % 2 == 1)
                if (isMortar) {
                    rgb(64 + n / 3, 68 + n / 3, 76 + n / 3)
                } else {
                    val bevel = if (bx == 1 || by == 1) 16 else if (bx == 7 || by == 3) -14 else 0
                    val stoneTone = ((x + off) / 8 + row * 3) % 3 * 9 - 9
                    rgb(122 + stoneTone + bevel + n / 2, 128 + stoneTone + bevel + n / 2, 138 + stoneTone + bevel + n / 2)
                }
            }
            // 5: Oak Log Side
            5 -> {
                val stripe = if (x % 4 == 0) -22 else if (x % 4 == 2) 10 else 0
                val crack = if ((x % 4 == 1 && (y + x) % 7 == 0)) -26 else 0
                rgb(112 + stripe + crack + n / 2, 78 + stripe + crack + n / 2, 48 + stripe / 2 + crack / 2 + n / 3)
            }
            // 6: Oak Log Top
            6 -> {
                val dx = abs(x - 7.5f)
                val dy = abs(y - 7.5f)
                val dist = maxOf(dx, dy)
                when {
                    dist >= 6.4f -> rgb(96 + n / 2, 66 + n / 2, 40 + n / 2)
                    dist >= 4.4f && dist < 5.3f -> rgb(138 + n / 2, 102 + n / 2, 64 + n / 2)
                    dist >= 2.2f && dist < 3.1f -> rgb(130 + n / 2, 95 + n / 2, 58 + n / 2)
                    dist < 1.3f -> rgb(118 + n / 2, 84 + n / 2, 52 + n / 2)
                    else -> rgb(174 + n / 2, 134 + n / 2, 88 + n / 2)
                }
            }
            // 7: Oak Planks
            7 -> {
                val row = y / 4
                val isSeam = y % 4 == 0 || (x == (if (row % 2 == 0) 0 else 8))
                if (isSeam) {
                    rgb(118 + n / 3, 82 + n / 3, 46 + n / 3)
                } else {
                    val grain = if (y % 4 == 1) 12 else if (y % 4 == 3) -8 else 0
                    val nail = if (y % 4 == 2 && (x == 1 || x == 14)) -30 else 0
                    rgb(186 + grain + nail + n / 2, 138 + grain + nail + n / 2, 82 + grain + nail + n / 2)
                }
            }
            // 8: Oak Leaves
            8 -> {
                val gap = (x * 7 + y * 13) % 19 == 0 && (x in 2..13 && y in 2..13)
                if (gap) {
                    Color.argb(255, 28, 72, 26)
                } else {
                    val highlight = if ((x + y * 3) % 9 == 0) 24 else if ((x * 5 + y) % 11 == 0) -18 else 0
                    rgb(64 + highlight + n / 2, 146 + highlight + n, 58 + highlight / 2 + n / 2)
                }
            }
            // 9: Sakura Leaves
            9 -> {
                val petal = (x * 5 + y * 9) % 7
                when (petal) {
                    0 -> rgb(255, 214 + n / 2, 232 + n / 2) // bright blossom
                    1 -> rgb(248, 174 + n / 2, 206 + n / 2)
                    2 -> rgb(228, 128 + n / 2, 172 + n / 2) // deep pink shadow
                    else -> rgb(246 + n / 3, 158 + n / 2, 198 + n / 2)
                }
            }
            // 10: Sand
            10 -> {
                val ripple = if ((y + (x / 5)) % 6 == 0) 10 else if ((y + (x / 5)) % 6 == 3) -8 else 0
                val glint = if ((x * 17 + y * 23) % 37 == 0) 18 else 0
                rgb(228 + ripple + glint + n / 2, 208 + ripple + glint + n / 2, 150 + ripple + glint / 2 + n / 2)
            }
            // 11: Water (translucent!)
            11 -> {
                val wave = if ((y * 2 + x) % 10 == 0 || (x == 5 && y in 3..5) || (x == 11 && y in 9..11)) 34 else 0
                val deep = if ((x + y) % 5 == 0) -10 else 0
                Color.argb(176, clamp(34 + wave + deep), clamp(154 + wave + deep), clamp(218 + wave / 2 + deep))
            }
            // 12: Glass (crisp translucent frame with diagonal gleam)
            12 -> {
                val border = x == 0 || y == 0 || x == 15 || y == 15
                val bevel = x == 1 || y == 1 || x == 14 || y == 14
                val gleam = (x + y == 7 || x + y == 8 || (x + y == 12 && x in 2..6))
                when {
                    border -> Color.argb(235, 198, 240, 255)
                    bevel -> Color.argb(110, 150, 224, 248)
                    gleam -> Color.argb(135, 228, 250, 255)
                    else -> Color.argb(48, 165, 228, 250)
                }
            }
            // 13: Brick
            13 -> {
                val row = y / 4
                val off = if (row % 2 == 0) 0 else 4
                val isMortar = y % 4 == 0 || (x + off) % 8 == 0
                if (isMortar) {
                    rgb(198 + n / 3, 190 + n / 3, 178 + n / 3)
                } else {
                    val shade = ((x + off) / 8 + row) % 3 * 10 - 10
                    val bevel = if (y % 4 == 1) 14 else if (y % 4 == 3) -12 else 0
                    rgb(178 + shade + bevel + n / 2, 78 + shade / 2 + bevel + n / 3, 64 + shade / 2 + bevel + n / 3)
                }
            }
            // 14: Snow
            14 -> {
                val spark = if ((x * 19 + y * 31) % 41 == 0) 12 else if ((x + y * 3) % 11 == 0) -10 else 0
                rgb(232 + spark + n / 3, 242 + spark + n / 3, 252 + spark / 2 + n / 3)
            }
            // 15: Obsidian
            15 -> {
                val streak = if ((x + y * 2) % 11 == 0) 24 else if ((x * 3 - y + 32) % 13 == 0) 14 else 0
                val border = if (x == 0 || y == 0 || x == 15 || y == 15) 6 else 0
                rgb(26 + streak / 2 + border + n / 3, 20 + streak / 3 + border + n / 3, 46 + streak + border + n / 2)
            }
            // 16: Glowstone (warm luminous lantern crystal!)
            16 -> {
                val frame = x == 0 || y == 0 || x == 15 || y == 15
                val vein = (x + y * 2) % 7 == 0 || (x * 3 + y) % 9 == 0
                when {
                    frame -> rgb(188 + n / 2, 128 + n / 2, 52 + n / 2)
                    vein -> rgb(255, 246, 194)
                    else -> rgb(255, 200 + n / 2, 88 + n)
                }
            }
            // 17: Neon Cyan (futuristic glowing circuit frame!)
            17 -> {
                val frame = x == 0 || y == 0 || x == 15 || y == 15
                val inner = x == 1 || y == 1 || x == 14 || y == 14
                val core = (x in 5..10 && y in 5..10)
                val cross = (x == 7 || x == 8 || y == 7 || y == 8) && (x in 2..13 && y in 2..13)
                when {
                    frame -> rgb(16, 48, 72)
                    inner -> rgb(74, 246, 255)
                    core -> rgb(214, 255, 255)
                    cross -> rgb(42, 224, 248)
                    else -> rgb(18, 128, 164 + n)
                }
            }
            else -> rgb(255, 0, 255)
        }
    }

    private fun dirtPixel(x: Int, y: Int, n: Int): Int {
        val pebble = when {
            (x * 11 + y * 17) % 29 == 0 -> -24
            (x * 7 + y * 13) % 23 == 0 -> 16
            else -> 0
        }
        return rgb(138 + n + pebble, 96 + n * 2 / 3 + pebble * 2 / 3, 60 + n / 2 + pebble / 2)
    }

    private fun rgb(r: Int, g: Int, b: Int): Int =
        Color.argb(255, clamp(r), clamp(g), clamp(b))

    private fun clamp(v: Int): Int = v.coerceIn(0, 255)
}
