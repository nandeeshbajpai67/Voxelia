package com.example.voxel

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor

/**
 * Manages active 16×32×16 chunks streamed around the player and stores
 * only player-edited block deltas for fast, tiny offline persistence.
 */
class VoxelWorld(preset: WorldPreset, initialDeltas: Map<Long, Byte> = emptyMap()) {
    @Volatile
    var preset: WorldPreset = preset
        private set

    private val chunks = ConcurrentHashMap<Long, Chunk>()
    private val deltas = ConcurrentHashMap<Long, Byte>()

    init {
        deltas.putAll(initialDeltas)
    }

    fun getDeltasSnapshot(): Map<Long, Byte> = HashMap(deltas)

    fun resetPreset(newPreset: WorldPreset, newDeltas: Map<Long, Byte>) {
        preset = newPreset
        chunks.clear()
        deltas.clear()
        deltas.putAll(newDeltas)
    }

    fun clearDeltas() {
        deltas.clear()
        chunks.clear()
    }

    fun getOrCreateChunk(cx: Int, cz: Int): Chunk {
        val key = Chunk.key(cx, cz)
        chunks[key]?.let { return it }
        val chunk = WorldGenerator.generateChunk(preset, cx, cz)
        // Reapply any saved player block deltas inside this chunk
        val minX = cx * Chunk.SIZE_X
        val maxX = minX + Chunk.SIZE_X
        val minZ = cz * Chunk.SIZE_Z
        val maxZ = minZ + Chunk.SIZE_Z
        for ((packed, blockId) in deltas) {
            val wx = unpackX(packed)
            val wy = unpackY(packed)
            val wz = unpackZ(packed)
            if (wx in minX until maxX && wz in minZ until maxZ && wy in 0 until Chunk.SIZE_Y) {
                chunk.set(wx - minX, wy, wz - minZ, blockId)
            }
        }
        chunk.isDirty = true
        chunks[key] = chunk
        return chunk
    }

    fun getLoadedChunk(cx: Int, cz: Int): Chunk? = chunks[Chunk.key(cx, cz)]

    fun getAllLoadedChunks(): Collection<Chunk> = chunks.values

    /** Stream chunks within [radius] around player chunk coords and unload far ones. */
    fun updateStreaming(playerX: Float, playerZ: Float, radius: Int): List<Long> {
        val pcx = floor(playerX / Chunk.SIZE_X).toInt()
        val pcz = floor(playerZ / Chunk.SIZE_Z).toInt()
        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                getOrCreateChunk(pcx + dx, pcz + dz)
            }
        }
        val removed = mutableListOf<Long>()
        val iter = chunks.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val c = entry.value
            if (kotlin.math.abs(c.cx - pcx) > radius + 1 || kotlin.math.abs(c.cz - pcz) > radius + 1) {
                removed.add(entry.key)
                iter.remove()
            }
        }
        return removed
    }

    fun getBlock(wx: Int, wy: Int, wz: Int): BlockType {
        if (wy < 0 || wy >= Chunk.SIZE_Y) return BlockType.AIR
        val cx = Math.floorDiv(wx, Chunk.SIZE_X)
        val cz = Math.floorDiv(wz, Chunk.SIZE_Z)
        val chunk = chunks[Chunk.key(cx, cz)] ?: return BlockType.AIR
        val lx = Math.floorMod(wx, Chunk.SIZE_X)
        val lz = Math.floorMod(wz, Chunk.SIZE_Z)
        return BlockType.fromId(chunk.get(lx, wy, lz))
    }

    fun getBlockRawForMeshing(wx: Int, wy: Int, wz: Int): Byte {
        if (wy < 0 || wy >= Chunk.SIZE_Y) return 0
        val cx = Math.floorDiv(wx, Chunk.SIZE_X)
        val cz = Math.floorDiv(wz, Chunk.SIZE_Z)
        val chunk = chunks[Chunk.key(cx, cz)] ?: return 0
        val lx = Math.floorMod(wx, Chunk.SIZE_X)
        val lz = Math.floorMod(wz, Chunk.SIZE_Z)
        return chunk.get(lx, wy, lz)
    }

    /** Modify a block and mark only the affected chunk + edge neighbor chunks dirty. */
    fun setBlock(wx: Int, wy: Int, wz: Int, type: BlockType): Boolean {
        if (wy < 0 || wy >= Chunk.SIZE_Y) return false
        val cx = Math.floorDiv(wx, Chunk.SIZE_X)
        val cz = Math.floorDiv(wz, Chunk.SIZE_Z)
        val lx = Math.floorMod(wx, Chunk.SIZE_X)
        val lz = Math.floorMod(wz, Chunk.SIZE_Z)
        val chunk = getOrCreateChunk(cx, cz)
        if (chunk.get(lx, wy, lz) == type.id) return false
        chunk.set(lx, wy, lz, type.id)
        deltas[packCoord(wx, wy, wz)] = type.id

        // Mark neighbor chunks dirty when editing on a border so shared faces stay seamless
        if (lx == 0) chunks[Chunk.key(cx - 1, cz)]?.isDirty = true
        if (lx == Chunk.SIZE_X - 1) chunks[Chunk.key(cx + 1, cz)]?.isDirty = true
        if (lz == 0) chunks[Chunk.key(cx, cz - 1)]?.isDirty = true
        if (lz == Chunk.SIZE_Z - 1) chunks[Chunk.key(cx, cz + 1)]?.isDirty = true
        return true
    }

    companion object {
        // Pack (x, y, z) into a 64-bit Long: x (26 bits signed), z (26 bits signed), y (12 bits unsigned)
        fun packCoord(x: Int, y: Int, z: Int): Long {
            val px = (x.toLong() + (1L shl 25)) and 0x3FFFFFFL
            val pz = (z.toLong() + (1L shl 25)) and 0x3FFFFFFL
            val py = y.toLong() and 0xFFFL
            return (px shl 38) or (pz shl 12) or py
        }

        fun unpackX(packed: Long): Int = ((packed ushr 38) and 0x3FFFFFFL).toInt() - (1 shl 25)
        fun unpackZ(packed: Long): Int = ((packed ushr 12) and 0x3FFFFFFL).toInt() - (1 shl 25)
        fun unpackY(packed: Long): Int = (packed and 0xFFFL).toInt()
    }
}
