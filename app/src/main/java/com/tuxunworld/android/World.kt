package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Block ids. All artwork is generated procedurally in [Textures]. */
object Blocks {
    const val AIR: Byte = 0
    const val GRASS: Byte = 1
    const val DIRT: Byte = 2
    const val STONE: Byte = 3
    const val SAND: Byte = 4
    const val LOG: Byte = 5
    const val LEAVES: Byte = 6
    const val PLANKS: Byte = 7
    const val GLASS: Byte = 8
    const val BRICK: Byte = 9
    const val WATER: Byte = 10
    const val COAL: Byte = 11
    const val CRYSTAL: Byte = 12
    const val BEDROCK: Byte = 13
    const val GRAVEL: Byte = 14
    const val SNOW: Byte = 15
    const val STONE_BRICK: Byte = 16
    const val GOLD: Byte = 17
    const val WORKBENCH: Byte = 18

    val NAMES = mapOf<Byte, String>(
        GRASS to "草方块", DIRT to "泥土", STONE to "石头", SAND to "沙子",
        LOG to "原木", LEAVES to "树叶", PLANKS to "木板", GLASS to "玻璃",
        BRICK to "砖块", WATER to "水", COAL to "煤矿石", CRYSTAL to "水晶矿石",
        BEDROCK to "基岩", GRAVEL to "沙砾", SNOW to "雪块",
        STONE_BRICK to "石砖", GOLD to "金矿石", WORKBENCH to "工作台"
    )

    /** Seconds of holding the dig button needed to break the block. */
    fun hardness(b: Byte): Float = when (b) {
        LEAVES, GLASS -> 0.12f
        GRASS, DIRT, SAND, GRAVEL, SNOW -> 0.35f
        PLANKS, LOG, WORKBENCH -> 0.7f
        STONE, BRICK, STONE_BRICK -> 1.1f
        COAL, GOLD -> 1.4f
        CRYSTAL -> 1.8f
        BEDROCK -> Float.MAX_VALUE
        else -> 0.5f
    }

    fun isSolid(b: Byte): Boolean = b != AIR && b != WATER
    fun isTransparent(b: Byte): Boolean = b == AIR || b == WATER || b == GLASS

    /** Hotbar / particle colour, ARGB. */
    fun color(b: Byte): Int = when (b) {
        GRASS -> 0xFF5FA83C.toInt()
        DIRT -> 0xFF8A5A33.toInt()
        STONE -> 0xFF7D7D84.toInt()
        SAND -> 0xFFE3D29A.toInt()
        LOG -> 0xFF6B4A26.toInt()
        LEAVES -> 0xFF3E7A2E.toInt()
        PLANKS -> 0xFFC49A5C.toInt()
        GLASS -> 0xFFBFE6F2.toInt()
        BRICK -> 0xFFA34A38.toInt()
        WATER -> 0xFF2E6FD8.toInt()
        COAL -> 0xFF3A3A40.toInt()
        CRYSTAL -> 0xFF37C8E8.toInt()
        BEDROCK -> 0xFF2B2B30.toInt()
        GRAVEL -> 0xFF8D8578.toInt()
        SNOW -> 0xFFF4F8FA.toInt()
        STONE_BRICK -> 0xFF8B8B92.toInt()
        GOLD -> 0xFFF2C230.toInt()
        WORKBENCH -> 0xFFA97C46.toInt()
        else -> 0xFFFFFFFF.toInt()
    }

    val HOTBAR = byteArrayOf(
        GRASS, DIRT, STONE, PLANKS, LOG, SAND,
        GLASS, BRICK, LEAVES, STONE_BRICK, SNOW, GRAVEL
    )
}

class Hit(
    val x: Int, val y: Int, val z: Int,
    val nx: Int, val ny: Int, val nz: Int,
    val block: Byte, val dist: Float
)

/**
 * A finite voxel island, generated from a seed. Player edits are kept in a
 * separate map so a save file only stores the seed plus what changed.
 */
class World(val seed: Long) {
    val data = ByteArray(SX * SY * SZ)
    val edits = HashMap<Int, Byte>()

    fun idx(x: Int, y: Int, z: Int): Int = (y * SZ + z) * SX + x
    fun inBounds(x: Int, y: Int, z: Int): Boolean =
        x in 0 until SX && y in 0 until SY && z in 0 until SZ

    fun get(x: Int, y: Int, z: Int): Byte =
        if (inBounds(x, y, z)) data[idx(x, y, z)] else Blocks.AIR

    fun setRaw(x: Int, y: Int, z: Int, b: Byte) {
        if (inBounds(x, y, z)) data[idx(x, y, z)] = b
    }

    /** Player edit: also recorded for the save file. */
    fun set(x: Int, y: Int, z: Int, b: Byte) {
        if (!inBounds(x, y, z)) return
        val i = idx(x, y, z)
        data[i] = b
        edits[i] = b
    }

    fun solidAt(x: Int, y: Int, z: Int): Boolean {
        if (y < 0) return true
        if (!inBounds(x, y, z)) return false
        return Blocks.isSolid(data[idx(x, y, z)])
    }

    /** Highest solid block y at a column, or -1. */
    fun heightAt(x: Int, z: Int): Int {
        for (y in SY - 1 downTo 0) {
            if (Blocks.isSolid(get(x, y, z))) return y
        }
        return -1
    }

    fun spawnX(): Float = SX / 2f + 0.5f
    fun spawnZ(): Float = SZ / 2f + 0.5f
    fun spawnY(): Float = heightAt(SX / 2, SZ / 2) + 1.01f

    // ---- deterministic hash noise -------------------------------------

    private fun hash2(x: Int, z: Int): Float {
        var h = seed + x.toLong() * 374761393L + z.toLong() * 668265263L
        h = (h xor (h shr 13)) * 1274126177L
        h = h xor (h shr 16)
        return (h and 0xFFFFFFL).toFloat() / 0xFFFFFFL.toFloat()
    }

    private fun hash3(x: Int, y: Int, z: Int): Float {
        var h = seed * 31L + x.toLong() * 374761393L +
            y.toLong() * 2246822519L + z.toLong() * 668265263L
        h = (h xor (h shr 13)) * 1274126177L
        h = h xor (h shr 16)
        return (h and 0xFFFFFFL).toFloat() / 0xFFFFFFL.toFloat()
    }

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    private fun valueNoise(x: Float, z: Float): Float {
        val xi = floor(x).toInt()
        val zi = floor(z).toInt()
        val xf = smooth(x - xi)
        val zf = smooth(z - zi)
        val a = hash2(xi, zi)
        val b = hash2(xi + 1, zi)
        val c = hash2(xi, zi + 1)
        val d = hash2(xi + 1, zi + 1)
        return a + (b - a) * xf + (c - a) * zf + (a - b - c + d) * xf * zf
    }

    private fun fbm(x: Float, z: Float): Float {
        var sum = 0f
        var amp = 0.55f
        var freq = 1f
        repeat(4) {
            sum += amp * valueNoise(x * freq, z * freq)
            amp *= 0.5f
            freq *= 2.1f
        }
        return sum
    }

    // ---- generation ----------------------------------------------------

    fun generate() {
        val heights = IntArray(SX * SZ)
        for (z in 0 until SZ) {
            for (x in 0 until SX) {
                val n = fbm(x * 0.035f, z * 0.035f)
                val hills = fbm(x * 0.008f + 100f, z * 0.008f + 100f)
                var h = 10f + n * 13f + max(0f, hills - 0.62f) * 34f
                // Island falloff so the edges sink into the sea.
                val dx = (x - SX / 2f) / (SX / 2f)
                val dz = (z - SZ / 2f) / (SZ / 2f)
                val d = sqrt(dx * dx + dz * dz)
                if (d > 0.72f) h -= (d - 0.72f) * 34f
                val hi = h.toInt().coerceIn(2, SY - 14)
                heights[z * SX + x] = hi
                for (y in 0..hi) {
                    val b: Byte = when {
                        y == 0 -> Blocks.BEDROCK
                        y == hi -> when {
                            hi <= SEA + 1 -> Blocks.SAND
                            hi >= 30 -> Blocks.SNOW
                            else -> Blocks.GRASS
                        }
                        y >= hi - 3 -> if (hi <= SEA + 1) Blocks.SAND else Blocks.DIRT
                        else -> Blocks.STONE
                    }
                    setRaw(x, y, z, b)
                }
                // Sea.
                if (hi < SEA) {
                    for (y in hi + 1..SEA) setRaw(x, y, z, Blocks.WATER)
                    if (hash2(x * 7, z * 7) < 0.25f) setRaw(x, hi, z, Blocks.GRAVEL)
                }
            }
        }
        // Ores and caves underground.
        for (z in 1 until SZ - 1) {
            for (x in 1 until SX - 1) {
                val hi = heights[z * SX + x]
                for (y in 2 until max(3, hi - 3)) {
                    if (get(x, y, z) != Blocks.STONE) continue
                    val r = hash3(x, y, z)
                    when {
                        y < 9 && r < 0.006f -> setRaw(x, y, z, Blocks.CRYSTAL)
                        y < 16 && r < 0.011f -> setRaw(x, y, z, Blocks.GOLD)
                        r < 0.026f -> setRaw(x, y, z, Blocks.COAL)
                    }
                    // Sparse caves: carve where 3D-ish noise is high.
                    val cave = valueNoise(x * 0.11f + y * 0.37f, z * 0.11f - y * 0.23f)
                    if (y in 4 until hi - 5 && cave > 0.86f) setRaw(x, y, z, Blocks.AIR)
                }
            }
        }
        // Trees on grass, away from the spawn point.
        for (z in 2 until SZ - 2) {
            for (x in 2 until SX - 2) {
                val hi = heights[z * SX + x]
                if (get(x, hi, z) != Blocks.GRASS) continue
                if (abs(x - SX / 2) < 3 && abs(z - SZ / 2) < 3) continue
                if (hash2(x * 13 + 5, z * 13 + 9) > 0.012f) continue
                plantTree(x, hi + 1, z)
            }
        }
    }

    private fun plantTree(x: Int, baseY: Int, z: Int) {
        val trunk = 4 + (hash2(x, z) * 2f).toInt()
        for (dy in trunk - 2..trunk + 1) {
            val r = if (dy >= trunk) 1 else 2
            for (dx in -r..r) {
                for (dz in -r..r) {
                    if (dx == 0 && dz == 0 && dy <= trunk) continue
                    if (abs(dx) == r && abs(dz) == r && hash3(x + dx, baseY + dy, z + dz) < 0.6f) continue
                    val px = x + dx
                    val py = baseY + dy
                    val pz = z + dz
                    if (get(px, py, pz) == Blocks.AIR) setRaw(px, py, pz, Blocks.LEAVES)
                }
            }
        }
        for (dy in 0 until trunk) setRaw(x, baseY + dy, z, Blocks.LOG)
    }

    // ---- raycast (voxel DDA) -------------------------------------------

    fun raycast(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float
    ): Hit? {
        var x = floor(ox).toInt()
        var y = floor(oy).toInt()
        var z = floor(oz).toInt()
        val stepX = if (dx > 0) 1 else -1
        val stepY = if (dy > 0) 1 else -1
        val stepZ = if (dz > 0) 1 else -1
        val tDeltaX = if (dx != 0f) abs(1f / dx) else Float.MAX_VALUE
        val tDeltaY = if (dy != 0f) abs(1f / dy) else Float.MAX_VALUE
        val tDeltaZ = if (dz != 0f) abs(1f / dz) else Float.MAX_VALUE
        var tMaxX = if (dx != 0f) ((if (dx > 0) x + 1 - ox else ox - x) * tDeltaX) else Float.MAX_VALUE
        var tMaxY = if (dy != 0f) ((if (dy > 0) y + 1 - oy else oy - y) * tDeltaY) else Float.MAX_VALUE
        var tMaxZ = if (dz != 0f) ((if (dz > 0) z + 1 - oz else oz - z) * tDeltaZ) else Float.MAX_VALUE
        var nx = 0
        var ny = 0
        var nz = 0
        var t = 0f
        repeat(256) {
            val b = get(x, y, z)
            if (b != Blocks.AIR && b != Blocks.WATER) {
                return Hit(x, y, z, nx, ny, nz, b, t)
            }
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                x += stepX; t = tMaxX; tMaxX += tDeltaX
                nx = -stepX; ny = 0; nz = 0
            } else if (tMaxY < tMaxZ) {
                y += stepY; t = tMaxY; tMaxY += tDeltaY
                nx = 0; ny = -stepY; nz = 0
            } else {
                z += stepZ; t = tMaxZ; tMaxZ += tDeltaZ
                nx = 0; ny = 0; nz = -stepZ
            }
            if (t > maxDist) return null
        }
        return null
    }

    // ---- save encoding ---------------------------------------------------

    /** Seed (8 bytes) + count (4) + per edit: index (4) + block (1). */
    fun encodeEdits(): ByteArray {
        val out = ByteArray(12 + edits.size * 5)
        var p = 0
        var s = seed
        repeat(8) { out[p++] = (s and 0xFF).toByte(); s = s shr 8 }
        var c = edits.size
        repeat(4) { out[p++] = (c and 0xFF).toByte(); c = c shr 8 }
        for ((i, b) in edits) {
            var v = i
            repeat(4) { out[p++] = (v and 0xFF).toByte(); v = v shr 8 }
            out[p++] = b
        }
        return out
    }

    fun applyEncoded(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        var p = 8
        var count = 0
        repeat(4) { count = count or ((bytes[p++].toInt() and 0xFF) shl (it * 8)) }
        if (count < 0 || bytes.size < 12 + count * 5) return false
        repeat(count) {
            var i = 0
            repeat(4) { i = i or ((bytes[p++].toInt() and 0xFF) shl (it * 8)) }
            val b = bytes[p++]
            if (i in data.indices) {
                data[i] = b
                edits[i] = b
            }
        }
        return true
    }

    companion object {
        const val SX = 96
        const val SY = 48
        const val SZ = 96
        const val SEA = 15
        const val CHUNK = 16

        fun seedFromEncoded(bytes: ByteArray): Long? {
            if (bytes.size < 12) return null
            var s = 0L
            for (i in 7 downTo 0) s = (s shl 8) or (bytes[i].toLong() and 0xFF)
            return s
        }

        fun clampPitch(p: Float): Float = min(1.55f, max(-1.55f, p))
    }
}
