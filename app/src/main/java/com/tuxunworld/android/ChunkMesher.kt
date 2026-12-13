package com.tuxunworld.android

import kotlin.math.min
import kotlin.math.sqrt

/**
 * Background chunk meshing (v1.9.0): turns a voxel snapshot into vertex
 * arrays off the GL thread. The renderer only uploads the result.
 *
 * The mesher reads blocks through a [get] function over a snapshot
 * (centre chunk plus the four neighbours), so it never touches live
 * world state and cannot race player edits or chunk unloading. Faces
 * against a missing neighbour are emitted, never culled into a hole;
 * when the neighbour arrives the chunk is remeshed and the seam faces
 * disappear.
 */
object ChunkMesher {
    class MeshData(
        val opaque: FloatArray,
        val trans: FloatArray
    ) {
        val totalFloats: Int get() = opaque.size + trans.size
        val isEmpty: Boolean get() = opaque.isEmpty() && trans.isEmpty()
    }

    private class FloatList(initial: Int) {
        var arr = FloatArray(initial)
        var size = 0
        fun add(v: Float) {
            if (size >= arr.size) arr = arr.copyOf(arr.size * 2)
            arr[size++] = v
        }
        fun toArray(): FloatArray = arr.copyOf(size)
        fun reset() { size = 0 }
    }

    // Worker-thread scratch (v1.14.0): meshing runs on a small pool,
    // so per-thread lists avoid reallocating ~144KB per chunk mesh.
    private val opaqueScratch = ThreadLocal.withInitial { FloatList(32768) }
    private val transScratch = ThreadLocal.withInitial { FloatList(4096) }

    // Face corners per direction: +x, -x, +y, -y, +z, -z.
    private val DIRS = arrayOf(
        intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
        intArrayOf(0, 1, 0), intArrayOf(0, -1, 0),
        intArrayOf(0, 0, 1), intArrayOf(0, 0, -1)
    )
    private val FACES = arrayOf(
        arrayOf(
            floatArrayOf(1f, 0f, 1f), floatArrayOf(1f, 0f, 0f),
            floatArrayOf(1f, 1f, 0f), floatArrayOf(1f, 1f, 1f)
        ),
        arrayOf(
            floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 1f),
            floatArrayOf(0f, 1f, 1f), floatArrayOf(0f, 1f, 0f)
        ),
        arrayOf(
            floatArrayOf(0f, 1f, 1f), floatArrayOf(1f, 1f, 1f),
            floatArrayOf(1f, 1f, 0f), floatArrayOf(0f, 1f, 0f)
        ),
        arrayOf(
            floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 0f, 0f),
            floatArrayOf(1f, 0f, 1f), floatArrayOf(0f, 0f, 1f)
        ),
        arrayOf(
            floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 0f, 1f),
            floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 1f, 1f)
        ),
        arrayOf(
            floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 0f),
            floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 1f, 0f)
        )
    )
    private val SHADES = floatArrayOf(0.82f, 0.82f, 1f, 0.55f, 0.92f, 0.7f)
    private val ORDER = intArrayOf(0, 1, 2, 0, 2, 3)

    fun faceVisible(block: Byte, neighbor: Byte): Boolean {
        if (neighbor == Blocks.AIR) return true
        if (block == Blocks.WATER) {
            return neighbor != Blocks.WATER && Blocks.isTransparent(neighbor)
        }
        if (block == Blocks.GLASS) {
            return neighbor != Blocks.GLASS && Blocks.isTransparent(neighbor)
        }
        return Blocks.isTransparent(neighbor)
    }

    /**
     * Build both passes for chunk ([cx], [cz]). [get] answers world
     * block coordinates (snapshot or live world); [torches] holds
     * (x, y, z, scale) light sources for the simplified torch light.
     */
    fun build(
        cx: Int,
        cz: Int,
        topY: Int,
        get: (Int, Int, Int) -> Byte,
        torches: List<FloatArray>
    ): MeshData {
        val opaque = opaqueScratch.get().apply { reset() }
        val trans = transScratch.get().apply { reset() }
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        fun lightAt(x: Int, y: Int, z: Int): Float {
            if (torches.isEmpty()) return 0f
            var best = 0f
            for (t in torches) {
                val ddx = t[0] - (x + 0.5f)
                val ddy = t[1] - (y + 0.5f)
                val ddz = t[2] - (z + 0.5f)
                val dist = sqrt(ddx * ddx + ddy * ddy + ddz * ddz)
                val boost = Blocks.torchBoost(dist / t[3])
                if (boost > best) best = boost
            }
            return best
        }
        for (y in 0..topY) {
            for (z in z0 until z0 + World.CHUNK) {
                for (x in x0 until x0 + World.CHUNK) {
                    val b = get(x, y, z)
                    if (b == Blocks.AIR) continue
                    val target = if (b == Blocks.WATER || b == Blocks.GLASS) {
                        trans
                    } else {
                        opaque
                    }
                    val light = lightAt(x, y, z)
                    if (Blocks.isShape(b)) {
                        emitShape(target, x, y, z, b, light)
                        continue
                    }
                    for (dir in 0..5) {
                        val n = DIRS[dir]
                        val nb = get(x + n[0], y + n[1], z + n[2])
                        if (!faceVisible(b, nb)) continue
                        emitFace(
                            target, x, y, z, dir,
                            Textures.tileFor(b, dir), light, b
                        )
                    }
                }
            }
        }
        return MeshData(opaque.toArray(), trans.toArray())
    }

    private fun emitFace(
        out: FloatList, x: Int, y: Int, z: Int, dir: Int, tile: Int,
        light: Float, block: Byte = Blocks.AIR
    ) {
        val corners = FACES[dir]
        val uv = Textures.uv(tile)
        // Leaf species tint (v1.13.0): same tile, different canopy tone.
        val tint = when (block) {
            Blocks.LEAVES_DARK -> 0.68f
            Blocks.LEAVES_LIGHT -> 1.22f
            else -> 1f
        }
        val shade = min(2f, SHADES[dir] + light) * tint
        val uvs = arrayOf(
            floatArrayOf(uv[0], uv[3]), floatArrayOf(uv[2], uv[3]),
            floatArrayOf(uv[2], uv[1]), floatArrayOf(uv[0], uv[1])
        )
        for (i in ORDER) {
            val c = corners[i]
            out.add(x + c[0]); out.add(y + c[1]); out.add(z + c[2])
            out.add(uvs[i][0]); out.add(uvs[i][1])
            out.add(shade)
        }
    }

    /** Emit every face of a shape block's boxes (stairs/slab/fence/door). */
    private fun emitShape(
        out: FloatList, x: Int, y: Int, z: Int, block: Byte, light: Float
    ) {
        for (box in Blocks.shapeBoxes(block)) {
            for (dir in 0..5) {
                val tile = Textures.tileFor(block, dir)
                val uv = Textures.uv(tile)
                val shade = min(2f, SHADES[dir] + light) +
                    if (block == Blocks.TORCH || block == Blocks.CAMPFIRE) {
                        0.9f
                    } else {
                        0f
                    }
                val corners = FACES[dir]
                val uvs = arrayOf(
                    floatArrayOf(uv[0], uv[3]), floatArrayOf(uv[2], uv[3]),
                    floatArrayOf(uv[2], uv[1]), floatArrayOf(uv[0], uv[1])
                )
                for (i in ORDER) {
                    val c = corners[i]
                    out.add(x + box[0] + c[0] * (box[3] - box[0]))
                    out.add(y + box[1] + c[1] * (box[4] - box[1]))
                    out.add(z + box[2] + c[2] * (box[5] - box[2]))
                    out.add(uvs[i][0]); out.add(uvs[i][1])
                    out.add(shade)
                }
            }
        }
    }
}
