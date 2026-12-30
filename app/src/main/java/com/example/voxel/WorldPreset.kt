package com.example.voxel

enum class WorldPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val seed: Int,
    val defaultMood: AtmosphereMood,
    val accentColorHex: Long,
) {
    MEADOW_VALLEY(
        id = "meadow",
        title = "Meadow Valley",
        subtitle = "Rolling hills, oak groves & glowing lanterns",
        seed = 104729,
        defaultMood = AtmosphereMood.GOLDEN_DAY,
        accentColorHex = 0xFF56D46C,
    ),
    SAKURA_ISLES(
        id = "sakura",
        title = "Sakura Isles",
        subtitle = "Cherry blossoms, stone lanterns & calm canals",
        seed = 228193,
        defaultMood = AtmosphereMood.VICE_SUNSET,
        accentColorHex = 0xFFFF9EC7,
    ),
    SKY_PARKOUR(
        id = "parkour",
        title = "Sky Parkour",
        subtitle = "Floating islands, beacons & run timer",
        seed = 339411,
        defaultMood = AtmosphereMood.GOLDEN_DAY,
        accentColorHex = 0xFFFFC14D,
    ),
    NEON_CYBER(
        id = "cyber",
        title = "Neon Cyber-Grid",
        subtitle = "Obsidian terraces & luminous cyan bridges",
        seed = 808021,
        defaultMood = AtmosphereMood.STARRY_NIGHT,
        accentColorHex = 0xFF3BE4FF,
    );

    companion object {
        fun fromId(id: String?): WorldPreset =
            entries.firstOrNull { it.id == id } ?: MEADOW_VALLEY
    }
}

enum class AtmosphereMood(
    val id: String,
    val title: String,
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val skyBottom: FloatArray,
    val fogColor: FloatArray,
    val ambientLight: Float,
    val sunIntensity: Float,
    val sunTint: FloatArray,
    val sunDir: FloatArray,
    val fogDensity: Float,
    val starAlpha: Float,
    val isRaining: Boolean,
    val emissiveBoost: Float,
    val accentColorHex: Long,
) {
    GOLDEN_DAY(
        id = "day",
        title = "Golden Day",
        skyTop = floatArrayOf(0.16f, 0.49f, 0.88f),
        skyHorizon = floatArrayOf(0.66f, 0.84f, 0.98f),
        skyBottom = floatArrayOf(0.50f, 0.69f, 0.85f),
        fogColor = floatArrayOf(0.65f, 0.82f, 0.96f),
        ambientLight = 0.62f,
        sunIntensity = 0.46f,
        sunTint = floatArrayOf(1.00f, 0.97f, 0.89f),
        sunDir = floatArrayOf(0.52f, 0.78f, 0.34f),
        fogDensity = 0.014f,
        starAlpha = 0.0f,
        isRaining = false,
        emissiveBoost = 1.0f,
        accentColorHex = 0xFFFFCA5E,
    ),
    VICE_SUNSET(
        id = "sunset",
        title = "Vice Sunset",
        skyTop = floatArrayOf(0.18f, 0.09f, 0.36f),
        skyHorizon = floatArrayOf(0.95f, 0.39f, 0.56f),
        skyBottom = floatArrayOf(0.28f, 0.13f, 0.33f),
        fogColor = floatArrayOf(0.76f, 0.35f, 0.52f),
        ambientLight = 0.48f,
        sunIntensity = 0.54f,
        sunTint = floatArrayOf(1.00f, 0.66f, 0.54f),
        sunDir = floatArrayOf(-0.68f, 0.24f, -0.69f),
        fogDensity = 0.017f,
        starAlpha = 0.35f,
        isRaining = false,
        emissiveBoost = 1.35f,
        accentColorHex = 0xFFFF6E8A,
    ),
    STARRY_NIGHT(
        id = "night",
        title = "Starry Night",
        skyTop = floatArrayOf(0.02f, 0.04f, 0.12f),
        skyHorizon = floatArrayOf(0.08f, 0.13f, 0.28f),
        skyBottom = floatArrayOf(0.03f, 0.05f, 0.12f),
        fogColor = floatArrayOf(0.06f, 0.10f, 0.22f),
        ambientLight = 0.28f,
        sunIntensity = 0.28f,
        sunTint = floatArrayOf(0.58f, 0.72f, 1.00f),
        sunDir = floatArrayOf(0.32f, 0.80f, -0.50f),
        fogDensity = 0.020f,
        starAlpha = 1.0f,
        isRaining = false,
        emissiveBoost = 1.65f,
        accentColorHex = 0xFF7FA8FF,
    ),
    COZY_RAIN(
        id = "rain",
        title = "Cozy Rain",
        skyTop = floatArrayOf(0.16f, 0.24f, 0.30f),
        skyHorizon = floatArrayOf(0.34f, 0.45f, 0.50f),
        skyBottom = floatArrayOf(0.20f, 0.29f, 0.34f),
        fogColor = floatArrayOf(0.33f, 0.44f, 0.49f),
        ambientLight = 0.46f,
        sunIntensity = 0.22f,
        sunTint = floatArrayOf(0.75f, 0.86f, 0.92f),
        sunDir = floatArrayOf(0.25f, 0.92f, 0.28f),
        fogDensity = 0.026f,
        starAlpha = 0.0f,
        isRaining = true,
        emissiveBoost = 1.35f,
        accentColorHex = 0xFF56C8D8,
    );

    companion object {
        fun fromId(id: String?): AtmosphereMood =
            entries.firstOrNull { it.id == id } ?: GOLDEN_DAY
    }
}
