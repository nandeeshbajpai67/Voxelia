package com.example.voxel

/** 16 × 32 × 16 chunk backed by a compact flat ByteArray. */
class Chunk(val cx: Int, val cz: Int) {
    val blocks = ByteArray(SIZE_X * SIZE_Y * SIZE_Z)
    var isDirty = true

    fun get(lx: Int, ly: Int, lz: Int): Byte {
        if (lx < 0 || lx >= SIZE_X || ly < 0 || ly >= SIZE_Y || lz < 0 || lz >= SIZE_Z) return 0
        return blocks[index(lx, ly, lz)]
    }

    fun set(lx: Int, ly: Int, lz: Int, id: Byte) {
        if (lx < 0 || lx >= SIZE_X || ly < 0 || ly >= SIZE_Y || lz < 0 || lz >= SIZE_Z) return
        val idx = index(lx, ly, lz)
        if (blocks[idx] != id) {
            blocks[idx] = id
            isDirty = true
        }
    }

    companion object {
        const val SIZE_X = 16
        const val SIZE_Y = 32
        const val SIZE_Z = 16

        fun index(lx: Int, ly: Int, lz: Int): Int =
            (ly * SIZE_Z + lz) * SIZE_X + lx

        fun key(cx: Int, cz: Int): Long =
            (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
    }
}
