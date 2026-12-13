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
    /**
     * Ambient-occlusion strength (v1.24.0 lighting): 0 = off,
     * 0.55 = basic, 0.8 = fine. Corner shading baked into the
     * vertex shade at mesh time; zero extra draw cost. The C++
     * mesher receives the same value and mirrors the math.
     */
    @Volatile var aoStrength: Float = Perf.lightingAo(
        Perf.DEFAULT_LIGHTING_INDEX
    )

    /** AO factor for one face corner (pure, unit-tested). */
    fun aoFactor(side1: Boolean, side2: Boolean, corner: Boolean): Float {
        if (aoStrength <= 0f) return 1f
        val level = if (side1 && side2) {
            0
        } else {
            3 - ((if (side1) 1 else 0) + (if (side2) 1 else 0) +
                (if (corner) 1 else 0))
        }
        return 1f - aoStrength * 0.16f * (3 - level)
    }

    class MeshData(
        val opaque: FloatArray,
        val trans: FloatArray
    ) {
        val totalFloats: Int get() = opaque.size + trans.size
        val isEmpty: Boolean get() = opaque.isEmpty() && trans.isEmpty()
    }

    /**
     * One vertical band of a chunk mesh (v1.26.0): faces whose
     * lowest vertex sits in [minY, maxY). Bands draw with their
     * own frustum test, so high-altitude views skip low bands
     * and ground views skip high bands instead of drawing the
     * whole 512-tall column. Partitioning runs on the meshing
     * worker; face count is conserved exactly.
     *
     * Band arrays are indexed-ready (v1.28.0): 4 vertices per
     * face (24 floats, slots 0/1/2/5 of the mesher's 6-vertex
     * face) drawn with the shared [indexPattern] 0,1,2,0,2,3,
     * which reproduces the exact same triangles in the exact
     * same order for a third less vertex data and upload.
     */
    class BandData(
        val minY: Float,
        val maxY: Float,
        val opaque: FloatArray,
        val trans: FloatArray
    ) {
        val totalFloats: Int get() = opaque.size + trans.size
    }

    /** Band height in blocks for vertical culling. */
    const val BAND_HEIGHT = 32

    fun partitionBands(mesh: MeshData): List<BandData> {
        if (mesh.isEmpty) return emptyList()
        // Face = 6 vertices x 6 floats; band by lowest vertex y.
        fun bandIndex(data: FloatArray, faceAt: Int): Int {
            var minY = Float.MAX_VALUE
            for (v in 0 until 6) {
                val y = data[faceAt + v * 6 + 1]
                if (y < minY) minY = y
            }
            return (minY / BAND_HEIGHT).toInt().coerceAtLeast(0)
        }
        val opaqueBands = HashMap<Int, FloatList>()
        val transBands = HashMap<Int, FloatList>()
        fun split(data: FloatArray, into: HashMap<Int, FloatList>) {
            var at = 0
            while (at + 36 <= data.size) {
                val list = into.getOrPut(bandIndex(data, at)) {
                    FloatList(4096)
                }
                // Indexed form: unique corners 0,1,2,5 (the
                // mesher emits ORDER 0,1,2,0,2,3, so slots 3
                // and 4 duplicate slots 0 and 2 exactly).
                for (slot in intArrayOf(0, 1, 2, 5)) {
                    val base = at + slot * 6
                    for (i in base until base + 6) list.add(data[i])
                }
                at += 36
            }
        }
        split(mesh.opaque, opaqueBands)
        split(mesh.trans, transBands)
        val indices = (opaqueBands.keys + transBands.keys).sorted()
        return indices.map { index ->
            BandData(
                minY = (index * BAND_HEIGHT).toFloat(),
                maxY = ((index + 1) * BAND_HEIGHT).toFloat(),
                opaque = opaqueBands[index]?.toArray()
                    ?: FloatArray(0),
                trans = transBands[index]?.toArray()
                    ?: FloatArray(0)
            )
        }
    }

    /**
     * Shared quad index pattern for [faceCount] indexed faces:
     * face f uses vertices 4f..4f+3 as triangles (0,1,2) and
     * (0,2,3) — the mesher's exact emission order (v1.28.0).
     */
    fun indexPattern(faceCount: Int): IntArray {
        val out = IntArray(faceCount * 6)
        var at = 0
        for (f in 0 until faceCount) {
            val b = f * 4
            out[at++] = b; out[at++] = b + 1; out[at++] = b + 2
            out[at++] = b; out[at++] = b + 2; out[at++] = b + 3
        }
        return out
    }

    /**
     * Expand indexed band data (24 floats/face) back to the
     * mesher's 6-vertex form (36 floats/face). Pure; the unit
     * tests prove expansion reproduces mesher output exactly.
     */
    fun expandIndexed(data: FloatArray): FloatArray {
        val faces = data.size / 24
        val out = FloatArray(faces * 36)
        var dst = 0
        for (f in 0 until faces) {
            val base = f * 24
            for (slot in intArrayOf(0, 1, 2, 0, 2, 3)) {
                val src = base + slot * 6
                for (i in 0 until 6) out[dst++] = data[src + i]
            }
        }
        return out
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
    private val aoScratch = ThreadLocal.withInitial { FloatArray(4) }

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

    // ---- native mesher bridge (v1.16.0) --------------------------------
    //
    // The C++ core is a pure function over the flattened snapshot plus
    // these rule tables, generated here from Blocks/Textures so the
    // rules keep one source of truth. Flag bits must match
    // chunk_mesher_core.h.

    class NativeTables(
        val tiles: IntArray,
        val flags: ByteArray,
        val shapeOffsets: IntArray,
        val shapeBoxes: FloatArray,
        val uv: FloatArray
    )

    private const val FLAG_TRANSPARENT = 1
    private const val FLAG_SHAPE = 2
    private const val FLAG_WATER = 4
    private const val FLAG_GLASS = 8
    private const val FLAG_LEAVES_DARK = 16
    private const val FLAG_LEAVES_LIGHT = 32
    private const val FLAG_EMISSIVE = 64

    /** Rule tables for all 256 block ids, built once and cached. */
    val nativeTables: NativeTables by lazy { buildNativeTables() }

    fun buildNativeTables(): NativeTables {
        val tiles = IntArray(256 * 6)
        val flags = ByteArray(256)
        val shapeOffsets = IntArray(257)
        val boxes = ArrayList<Float>()
        for (id in 0..255) {
            val b = id.toByte()
            for (dir in 0..5) tiles[id * 6 + dir] = Textures.tileFor(b, dir)
            var f = 0
            if (Blocks.isTransparent(b)) f = f or FLAG_TRANSPARENT
            if (Blocks.isShape(b)) f = f or FLAG_SHAPE
            if (WaterFlow.isWater(b) || b == Blocks.LAVA) {
                f = f or FLAG_WATER
            }
            if (b == Blocks.GLASS) f = f or FLAG_GLASS
            if (b == Blocks.LEAVES_DARK) f = f or FLAG_LEAVES_DARK
            if (b == Blocks.LEAVES_LIGHT) f = f or FLAG_LEAVES_LIGHT
            if (b == Blocks.TORCH || b == Blocks.CAMPFIRE ||
                b == Blocks.EMBER_BLOCK || b == Blocks.LAVA ||
                Blocks.isStarGate(b)
            ) {
                f = f or FLAG_EMISSIVE
            }
            flags[id] = f.toByte()
            shapeOffsets[id] = boxes.size / 6
            if (Blocks.isShape(b)) {
                for (box in Blocks.shapeBoxes(b)) {
                    for (v in box) boxes.add(v)
                }
            }
        }
        shapeOffsets[256] = boxes.size / 6
        val tileCount = Textures.COLS * Textures.ROWS
        val uv = FloatArray(tileCount * 4)
        for (tile in 0 until tileCount) {
            val rect = Textures.uv(tile)
            rect.copyInto(uv, tile * 4)
        }
        return NativeTables(
            tiles, flags, shapeOffsets,
            FloatArray(boxes.size) { boxes[it] }, uv
        )
    }

    /** Session latch: a native failure disables it until re-enabled. */
    @Volatile
    var nativeFailed: Boolean = false
        private set

    /** Which path built the most recent snapshot mesh (diagnostics). */
    @Volatile
    var lastUsedNative: Boolean = false
        private set

    /** Clear the failure latch (settings toggle off->on retries). */
    fun resetNativeFailure() {
        nativeFailed = false
    }

    /**
     * Mesh a snapshot, natively when [useNative] and the library is
     * healthy, otherwise with the Kotlin builder below. A native
     * failure rebuilds the same chunk in Kotlin and latches the
     * native path off for the session: never a hole, never a crash.
     */
    /**
     * Drop light sources that cannot reach this chunk (v1.28.0):
     * torch boost is exactly zero at distance >= 7*scale, and
     * collection scans a 3x3 chunk area, so most village lights
     * were scanned for every block of every neighbouring chunk
     * (host-measured: 40 torches took meshing 0.6ms -> 4.1ms).
     * Filtering is exact: a dropped torch boosts nothing here.
     */
    fun nearTorches(
        cx: Int, cz: Int, topY: Int, torches: List<FloatArray>
    ): List<FloatArray> {
        if (torches.isEmpty()) return torches
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        return torches.filter { t ->
            val reach = 7f * t[3] + 1f
            t[0] >= x0 - reach && t[0] <= x0 + World.CHUNK + reach &&
                t[2] >= z0 - reach &&
                t[2] <= z0 + World.CHUNK + reach &&
                t[1] >= -reach && t[1] <= topY + 1 + reach
        }
    }

    private val EMPTY_TORCHES = FloatArray(0)

    private fun flattenTorches(torches: List<FloatArray>): FloatArray {
        if (torches.isEmpty()) return EMPTY_TORCHES
        val flat = FloatArray(torches.size * 4)
        torches.forEachIndexed { i, t -> t.copyInto(flat, i * 4, 0, 4) }
        return flat
    }

    fun buildSnapshot(
        snapshot: ChunkSnapshot,
        torchesIn: List<FloatArray>,
        useNative: Boolean
    ): MeshData {
        val torches = nearTorches(
            snapshot.cx, snapshot.cz, snapshot.topY, torchesIn
        )
        if (useNative && !nativeFailed && NativeMesher.loaded) {
            val flatTorches = flattenTorches(torches)
            val result = NativeMesher.build(
                snapshot.cx, snapshot.cz, snapshot.topY,
                snapshot.exportFlat(), flatTorches, nativeTables,
                aoStrength
            )
            if (result != null && result.size == 2 &&
                result[0].size % 36 == 0 && result[1].size % 36 == 0
            ) {
                lastUsedNative = true
                return MeshData(result[0], result[1])
            }
            nativeFailed = true
        }
        lastUsedNative = false
        return build(
            snapshot.cx, snapshot.cz, snapshot.topY,
            { x, y, z -> snapshot.get(x, y, z) }, torches
        )
    }

    /**
     * Mesh a flattened snapshot (v1.16.0): native when allowed and
     * healthy, Kotlin otherwise, same failure latch as
     * [buildSnapshot]. The flat array is handed to C++ as-is; the
     * Kotlin path reads it through local coordinates.
     */
    fun buildFlat(
        snapshot: FlatChunkSnapshot,
        torchesIn: List<FloatArray>,
        useNative: Boolean
    ): MeshData {
        val torches = nearTorches(
            snapshot.cx, snapshot.cz, snapshot.topY, torchesIn
        )
        if (useNative && !nativeFailed && NativeMesher.loaded) {
            val flatTorches = flattenTorches(torches)
            val result = NativeMesher.build(
                snapshot.cx, snapshot.cz, snapshot.topY,
                snapshot.blocks, flatTorches, nativeTables, aoStrength
            )
            if (result != null && result.size == 2 &&
                result[0].size % 36 == 0 && result[1].size % 36 == 0
            ) {
                lastUsedNative = true
                return MeshData(result[0], result[1])
            }
            nativeFailed = true
        }
        lastUsedNative = false
        val x0 = snapshot.cx * World.CHUNK
        val z0 = snapshot.cz * World.CHUNK
        return build(
            snapshot.cx, snapshot.cz, snapshot.topY,
            { x, y, z -> snapshot.getLocal(x - x0, y, z - z0) },
            torches
        )
    }

    fun faceVisible(block: Byte, neighbor: Byte): Boolean {
        if (neighbor == Blocks.AIR) return true
        if (WaterFlow.isWater(block) || block == Blocks.LAVA) {
            return !WaterFlow.isWater(neighbor) &&
                neighbor != Blocks.LAVA &&
                Blocks.isTransparent(neighbor)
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
                // Component early-out (v1.28.0): distance is at
                // least any single component, and boost is zero
                // at 7*scale, so this skips only exact zeros.
                val reach = 7f * t[3]
                if (ddx >= reach || ddx <= -reach ||
                    ddy >= reach || ddy <= -reach ||
                    ddz >= reach || ddz <= -reach
                ) {
                    continue
                }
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
                    val target = if (
                        WaterFlow.isWater(b) ||
                        b == Blocks.LAVA || b == Blocks.GLASS
                    ) {
                        trans
                    } else {
                        opaque
                    }
                    // Torch light is lazy (v1.28.0): fully buried
                    // blocks emit no face and must not pay the
                    // torch scan — they are most of a chunk.
                    var light = -1f
                    if (Blocks.isShape(b)) {
                        emitShape(target, x, y, z, b, lightAt(x, y, z))
                        continue
                    }
                    for (dir in 0..5) {
                        val n = DIRS[dir]
                        val nb = get(x + n[0], y + n[1], z + n[2])
                        if (!faceVisible(b, nb)) continue
                        if (light < 0f) light = lightAt(x, y, z)
                        // Water surface sits below the block top,
                        // lower for weaker flow (v1.24.0): lakes no
                        // longer read as solid cubes flush with the
                        // shore, and streams visibly thin out.
                        val topH = if (
                            WaterFlow.isWater(b) &&
                            !WaterFlow.isWater(get(x, y + 1, z))
                        ) {
                            WaterFlow.surfaceHeight(b)
                        } else {
                            1f
                        }
                        val ao = if (
                            aoStrength > 0f && !Blocks.isTransparent(b)
                        ) {
                            faceAo(get, x, y, z, dir)
                        } else {
                            null
                        }
                        emitFace(
                            target, x, y, z, dir,
                            Textures.tileFor(b, dir), light, b, topH, ao
                        )
                    }
                }
            }
        }
        return MeshData(opaque.toArray(), trans.toArray())
    }

    /**
     * Per-corner ambient occlusion for one cube face: a corner
     * darkens when the blocks beside the face plane crowd it.
     */
    private fun faceAo(
        get: (Int, Int, Int) -> Byte, x: Int, y: Int, z: Int, dir: Int
    ): FloatArray {
        val n = DIRS[dir]
        val axis = when {
            n[0] != 0 -> 0
            n[1] != 0 -> 1
            else -> 2
        }
        val t1 = (axis + 1) % 3
        val t2 = (axis + 2) % 3
        fun occludes(dx: Int, dy: Int, dz: Int): Boolean {
            val b = get(x + dx, y + dy, z + dz)
            return b != Blocks.AIR && !Blocks.isTransparent(b) &&
                !Blocks.isShape(b)
        }
        // Worker scratch (v1.28.0): this allocated 13 arrays
        // per face; the caller consumes the result immediately.
        val out = aoScratch.get()
        val o1 = IntArray(3)
        val o2 = IntArray(3)
        val oc = IntArray(3)
        for (i in 0..3) {
            val c = FACES[dir][i]
            val s1 = if (c[t1] > 0.5f) 1 else -1
            val s2 = if (c[t2] > 0.5f) 1 else -1
            o1.fill(0); o1[axis] = n[axis]; o1[t1] = s1
            o2.fill(0); o2[axis] = n[axis]; o2[t2] = s2
            oc.fill(0)
            oc[axis] = n[axis]; oc[t1] = s1; oc[t2] = s2
            out[i] = aoFactor(
                occludes(o1[0], o1[1], o1[2]),
                occludes(o2[0], o2[1], o2[2]),
                occludes(oc[0], oc[1], oc[2])
            )
        }
        return out
    }

    private fun emitFace(
        out: FloatList, x: Int, y: Int, z: Int, dir: Int, tile: Int,
        light: Float, block: Byte = Blocks.AIR, topH: Float = 1f,
        ao: FloatArray? = null
    ) {
        val corners = FACES[dir]
        val uv = Textures.uv(tile)
        // Leaf species tint (v1.13.0): same tile, different canopy tone.
        val tint = when (block) {
            Blocks.LEAVES_DARK -> 0.68f
            Blocks.LEAVES_LIGHT -> 1.22f
            else -> 1f
        }
        val glow = if (
            block == Blocks.EMBER_BLOCK || block == Blocks.LAVA
        ) {
            0.9f
        } else {
            0f
        }
        val baseShade = min(2f, SHADES[dir] + light) * tint
        // Corner UVs inline (v1.28.0): was 5 arrays per face.
        for (i in ORDER) {
            val c = corners[i]
            out.add(x + c[0])
            out.add(y + if (c[1] > 0.5f) topH else c[1])
            out.add(z + c[2])
            out.add(if (i == 0 || i == 3) uv[0] else uv[2])
            out.add(if (i < 2) uv[3] else uv[1])
            out.add(baseShade * (ao?.get(i) ?: 1f) + glow)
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
                    if (block == Blocks.TORCH || block == Blocks.CAMPFIRE ||
                        Blocks.isStarGate(block)
                    ) {
                        0.9f
                    } else {
                        0f
                    }
                val corners = FACES[dir]
                for (i in ORDER) {
                    val c = corners[i]
                    out.add(x + box[0] + c[0] * (box[3] - box[0]))
                    out.add(y + box[1] + c[1] * (box[4] - box[1]))
                    out.add(z + box[2] + c[2] * (box[5] - box[2]))
                    out.add(if (i == 0 || i == 3) uv[0] else uv[2])
                    out.add(if (i < 2) uv[3] else uv[1])
                    out.add(shade)
                }
            }
        }
    }
}
