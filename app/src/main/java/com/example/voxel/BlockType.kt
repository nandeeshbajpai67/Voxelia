package com.example.voxel

enum class BlockType(
    val id: Byte,
    val displayName: String,
    val topTile: Int,
    val sideTile: Int,
    val bottomTile: Int,
    val isSolid: Boolean = true,
    val isTranslucent: Boolean = false,
    val isWater: Boolean = false,
    val isEmissive: Boolean = false,
    val debrisColorRgb: Int = 0xFF888888.toInt(),
) {
    AIR(0, "Air", -1, -1, -1, isSolid = false, isTranslucent = true),
    GRASS(1, "Grass", topTile = 0, sideTile = 1, bottomTile = 2, debrisColorRgb = 0xFF4EB34A.toInt()),
    DIRT(2, "Dirt", topTile = 2, sideTile = 2, bottomTile = 2, debrisColorRgb = 0xFF8B5E3C.toInt()),
    STONE(3, "Stone", topTile = 3, sideTile = 3, bottomTile = 3, debrisColorRgb = 0xFF8C929B.toInt()),
    COBBLESTONE(4, "Cobblestone", topTile = 4, sideTile = 4, bottomTile = 4, debrisColorRgb = 0xFF727882.toInt()),
    OAK_LOG(5, "Oak Log", topTile = 6, sideTile = 5, bottomTile = 6, debrisColorRgb = 0xFF6B4C30.toInt()),
    OAK_PLANKS(6, "Oak Planks", topTile = 7, sideTile = 7, bottomTile = 7, debrisColorRgb = 0xFFB88753.toInt()),
    OAK_LEAVES(7, "Oak Leaves", topTile = 8, sideTile = 8, bottomTile = 8, isTranslucent = true, debrisColorRgb = 0xFF3E8E3A.toInt()),
    SAKURA_LEAVES(8, "Sakura Leaves", topTile = 9, sideTile = 9, bottomTile = 9, isTranslucent = true, debrisColorRgb = 0xFFF59BC1.toInt()),
    SAND(9, "Sand", topTile = 10, sideTile = 10, bottomTile = 10, debrisColorRgb = 0xFFE2CF94.toInt()),
    WATER(10, "Water", topTile = 11, sideTile = 11, bottomTile = 11, isSolid = false, isTranslucent = true, isWater = true, debrisColorRgb = 0xFF2EA9D8.toInt()),
    GLASS(11, "Glass", topTile = 12, sideTile = 12, bottomTile = 12, isTranslucent = true, debrisColorRgb = 0xFFB7EEFF.toInt()),
    BRICK(12, "Brick", topTile = 13, sideTile = 13, bottomTile = 13, debrisColorRgb = 0xFFB24E41.toInt()),
    SNOW(13, "Snow", topTile = 14, sideTile = 14, bottomTile = 14, debrisColorRgb = 0xFFEAF2FA.toInt()),
    OBSIDIAN(14, "Obsidian", topTile = 15, sideTile = 15, bottomTile = 15, debrisColorRgb = 0xFF241B35.toInt()),
    GLOWSTONE(15, "Glowstone", topTile = 16, sideTile = 16, bottomTile = 16, isEmissive = true, debrisColorRgb = 0xFFFFCA5E.toInt()),
    NEON_CYAN(16, "Neon Cyan", topTile = 17, sideTile = 17, bottomTile = 17, isEmissive = true, debrisColorRgb = 0xFF29F0FF.toInt());

    companion object {
        val BY_ID: Array<BlockType> = Array(32) { id ->
            entries.firstOrNull { it.id.toInt() == id } ?: AIR
        }

        val PALETTE: List<BlockType> = entries.filter { it != AIR }

        fun fromId(id: Byte): BlockType {
            val i = id.toInt() and 0xFF
            return if (i < BY_ID.size) BY_ID[i] else AIR
        }

        val DEFAULT_HOTBAR: List<BlockType> = listOf(
            GRASS,
            COBBLESTONE,
            OAK_PLANKS,
            OAK_LOG,
            SAKURA_LEAVES,
            GLASS,
            GLOWSTONE,
            NEON_CYAN,
            BRICK,
        )
    }
}
