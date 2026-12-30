package com.example.data

import android.content.Context
import com.example.voxel.AtmosphereMood
import com.example.voxel.BlockType
import com.example.voxel.Vec3f
import com.example.voxel.VoxelWorld
import com.example.voxel.WorldGenerator
import com.example.voxel.WorldPreset
import org.json.JSONArray
import org.json.JSONObject

data class SavedSettings(
    val preset: WorldPreset = WorldPreset.MEADOW_VALLEY,
    val mood: AtmosphereMood = AtmosphereMood.GOLDEN_DAY,
    val renderRadius: Int = 2, // 2 => 5×5 chunks
    val lookSensitivity: Float = 0.24f,
    val isMuted: Boolean = false,
    val activeSlot: Int = 0,
    val hotbar: List<BlockType> = BlockType.DEFAULT_HOTBAR,
)

data class SavedPlayerState(
    val position: Vec3f,
    val yaw: Float,
    val pitch: Float,
    val isFlying: Boolean,
)

/**
 * 100% offline SharedPreferences persistence storing only compact block deltas
 * per world preset plus player state and HUD settings.
 */
class WorldSaveStore(context: Context) {
    private val prefs = context.getSharedPreferences("voxelia_offline_save", Context.MODE_PRIVATE)

    fun loadSettings(): SavedSettings {
        val preset = WorldPreset.fromId(prefs.getString(KEY_PRESET, null))
        val mood = AtmosphereMood.fromId(prefs.getString(KEY_MOOD, preset.defaultMood.id))
        val radius = prefs.getInt(KEY_RENDER_RADIUS, 2).coerceIn(1, 3)
        val sens = prefs.getFloat(KEY_SENSITIVITY, 0.24f).coerceIn(0.08f, 0.65f)
        val muted = prefs.getBoolean(KEY_MUTED, false)
        val activeSlot = prefs.getInt(KEY_ACTIVE_SLOT, 0).coerceIn(0, 8)
        val hotbarStr = prefs.getString(KEY_HOTBAR, null)
        val hotbar = if (hotbarStr.isNullOrBlank()) {
            BlockType.DEFAULT_HOTBAR
        } else {
            val ids = hotbarStr.split(",").mapNotNull { it.toIntOrNull() }
            val parsed = ids.map { BlockType.fromId(it.toByte()) }.filter { it != BlockType.AIR }
            if (parsed.size == 9) parsed else BlockType.DEFAULT_HOTBAR
        }
        return SavedSettings(preset, mood, radius, sens, muted, activeSlot, hotbar)
    }

    fun saveSettings(settings: SavedSettings) {
        prefs.edit()
            .putString(KEY_PRESET, settings.preset.id)
            .putString(KEY_MOOD, settings.mood.id)
            .putInt(KEY_RENDER_RADIUS, settings.renderRadius)
            .putFloat(KEY_SENSITIVITY, settings.lookSensitivity)
            .putBoolean(KEY_MUTED, settings.isMuted)
            .putInt(KEY_ACTIVE_SLOT, settings.activeSlot)
            .putString(KEY_HOTBAR, settings.hotbar.joinToString(",") { it.id.toString() })
            .apply()
    }

    fun loadPlayerState(preset: WorldPreset): SavedPlayerState {
        val fallback = WorldGenerator.defaultSpawn(preset)
        val prefix = "player_${preset.id}_"
        val hasPos = prefs.contains("${prefix}x")
        return SavedPlayerState(
            position = if (hasPos) {
                Vec3f(
                    prefs.getFloat("${prefix}x", fallback.x),
                    prefs.getFloat("${prefix}y", fallback.y),
                    prefs.getFloat("${prefix}z", fallback.z),
                )
            } else {
                fallback
            },
            yaw = prefs.getFloat("${prefix}yaw", 0f),
            pitch = prefs.getFloat("${prefix}pitch", -8f),
            isFlying = prefs.getBoolean("${prefix}fly", false),
        )
    }

    fun savePlayerState(preset: WorldPreset, pos: Vec3f, yaw: Float, pitch: Float, isFlying: Boolean) {
        val prefix = "player_${preset.id}_"
        prefs.edit()
            .putFloat("${prefix}x", pos.x)
            .putFloat("${prefix}y", pos.y)
            .putFloat("${prefix}z", pos.z)
            .putFloat("${prefix}yaw", yaw)
            .putFloat("${prefix}pitch", pitch)
            .putBoolean("${prefix}fly", isFlying)
            .apply()
    }

    fun loadDeltas(preset: WorldPreset): Map<Long, Byte> {
        val raw = prefs.getString("deltas_${preset.id}", null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("d") ?: return emptyMap()
            val map = HashMap<Long, Byte>(arr.length())
            for (i in 0 until arr.length()) {
                val entry = arr.getJSONArray(i)
                val x = entry.getInt(0)
                val y = entry.getInt(1)
                val z = entry.getInt(2)
                val id = entry.getInt(3).toByte()
                map[VoxelWorld.packCoord(x, y, z)] = id
            }
            map
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun saveDeltas(preset: WorldPreset, deltas: Map<Long, Byte>) {
        val arr = JSONArray()
        for ((packed, id) in deltas) {
            val item = JSONArray()
            item.put(VoxelWorld.unpackX(packed))
            item.put(VoxelWorld.unpackY(packed))
            item.put(VoxelWorld.unpackZ(packed))
            item.put(id.toInt() and 0xFF)
            arr.put(item)
        }
        val obj = JSONObject().put("d", arr)
        prefs.edit().putString("deltas_${preset.id}", obj.toString()).apply()
    }

    fun clearDeltas(preset: WorldPreset) {
        val prefix = "player_${preset.id}_"
        prefs.edit()
            .remove("deltas_${preset.id}")
            .remove("${prefix}x")
            .remove("${prefix}y")
            .remove("${prefix}z")
            .remove("${prefix}yaw")
            .remove("${prefix}pitch")
            .remove("${prefix}fly")
            .apply()
    }

    companion object {
        private const val KEY_PRESET = "preset"
        private const val KEY_MOOD = "mood"
        private const val KEY_RENDER_RADIUS = "render_radius"
        private const val KEY_SENSITIVITY = "look_sensitivity"
        private const val KEY_MUTED = "muted"
        private const val KEY_ACTIVE_SLOT = "active_slot"
        private const val KEY_HOTBAR = "hotbar"
    }
}
