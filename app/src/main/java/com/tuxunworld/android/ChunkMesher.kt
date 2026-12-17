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

    /**
     * Lighting tier (v4.0.0): 0 off / 1 basic / 2 fine,
     * set from settings alongside [aoStrength]. Starts
     * off until settings load applies the saved tier, so
     * a mesh built before that keeps the old look rather
     * than guessing. When on, the dual-channel light
     * field (see Lighting) is applied to the finished
     * mesh and the meshers no longer bake the old torch
     * distance boost (the field replaces it; baking both
     * would double-count torch light).
     */
    @Volatile var lightingIndex: Int = Lighting.TIER_OFF

    // aoFactor/faceShade/faceGlow inlined
    // (v2.4.0): called per face/corner on the
    // mesher worker; same expressions expanded
    // at the call site, shading unchanged.
    /** AO factor for one face corner (pure, unit-tested). */
    inline fun aoFactor(side1: Boolean, side2: Boolean, corner: Boolean): Float {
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
     * whole 1024-tall column. Partitioning runs on the meshing
     * worker; face count is conserved exactly.
     *
     * Band arrays are indexed-ready (v1.28.0): 4 vertices per
     * face (slots 0/1/2/5 of the mesher's 6-vertex face) drawn
     * with the shared [indexPattern] 0,1,2,0,2,3, which
     * reproduces the exact same triangles in the exact same
     * order for a third less vertex data and upload.
     *
     * Vertex format (v1.29.0): 7 floats per vertex — position
     * xyz, tile-local UV in tile units (a greedily merged face
     * spans several tiles; the chunk shader wraps it back into
     * the one atlas tile), shade, atlas tile index. A mesher
     * face is 42 floats, an indexed band face 28.
     */
    class BandData(
        val minY: Float,
        val maxY: Float,
        var opaque: FloatArray,
        var trans: FloatArray,
        /** Wholly below the chunk surface (v1.82.0). */
        val deep: Boolean = false
    ) {
        /**
         * Packed vertex bytes (v1.85.0): direct buffers
         * of 8 bytes per vertex, filled by [packBands]
         * on the meshing worker, which then releases
         * the float arrays above. Null on the float
         * fallback path. GL uploads read these buffers
         * directly (zero copy); position/limit are
         * managed by the uploader per slice.
         */
        var packedOpaque: java.nio.ByteBuffer? = null
        var packedTrans: java.nio.ByteBuffer? = null
        /** Face counts, valid on both paths. */
        var opaqueFaces: Int = opaque.size / INDEXED_FACE_FLOATS
        var transFaces: Int = trans.size / INDEXED_FACE_FLOATS
        /** Packed group index and index-buffer byte
         *  offsets of each pass (v1.85.0). */
        var group: Int = 0
        var opaqueIndexOffset: Int = 0
        var transIndexOffset: Int = 0
        val packed: Boolean get() = packedOpaque != null ||
            packedTrans != null
        /**
         * Upload-budget floats: real floats on the
         * fallback path, byte-equivalent floats
         * (44 bytes = 11) when packed.
         */
        val totalFloats: Int
            get() = if (packed) {
                (opaqueFaces + transFaces) *
                    PACKED_FACE_BYTES / 4
            } else {
                opaque.size + trans.size
            }
    }

    /**
     * One packed buffer group (v1.85.0): a whole chunk
     * normally fits one group (one VBO + one u16 EBO +
     * one VAO, bands drawn by index offset); chunks
     * over 16384 faces split by band into groups of at
     * most 65536 vertices so u16 indices never wrap.
     * [indexData] is the worker-built direct index
     * buffer with segment base vertices baked in.
     */
    class PackedGroup(
        val vertexBytes: Int,
        val indexData: java.nio.ByteBuffer,
        val faces: Int
    ) {
        val indexBytes: Int get() = faces * 12
    }

    /** Packed plan for one chunk, or null = fallback. */
    class PackedPlan(val groups: List<PackedGroup>) {
        val totalBytes: Int
            get() = groups.sumOf { it.vertexBytes + it.indexBytes }
    }

    /**
     * Band height in blocks for vertical culling
     * (v1.81.0: 32 -> 128, draw-call merging). At 32
     * a typical chunk split into 4.2-4.9 opaque bands
     * (10.4 in exaggerated mountains, host count over
     * 49 generated chunks), each its own VAO bind +
     * drawElements: 5.4-10.8 draws per chunk, thousands
     * per frame at render radius 16/32. Vertical
     * culling only pays for near chunks (a distant
     * column is wholly inside the frustum), so merging
     * to 128 keeps one opaque band for most chunks
     * (draws/chunk 5.4 -> 2.5 normal, 10.8 -> 3.4
     * exaggerated in the same count) and lets greedy
     * rectangles merge four times taller, so face
     * count only falls. Near chunks draw some
     * underground faces the 32-bands culled; depth
     * rejects them and the count is small next to the
     * whole visible set. Upload/VBO/VAO counts fall
     * with the band count.
     */
    const val BAND_HEIGHT = 128

    /** Floats per chunk vertex / mesher face / indexed face. */
    const val VERTEX_FLOATS = 7
    const val FACE_FLOATS = 6 * VERTEX_FLOATS
    const val INDEXED_FACE_FLOATS = 4 * VERTEX_FLOATS

    /**
     * Packed vertices (v1.85.0): 64 bits per vertex
     * in two u32 words, 44 bytes per indexed face
     * including u16 indices, against 112 before.
     * Layout: word0 = px 11 bits (1/64 block,
     * 0..1024) | band-local py 13 bits (1/32 block,
     * 0..4096) | shade 8 bits (0..4 in 1/64 steps);
     * word1 = pz 11 bits | u span 5 bits (0..16) |
     * v span 8 bits (0..128) | tile 8 bits (atlas
     * holds 144). Shape-box coordinates are
     * hundredths, not half blocks, hence 1/64 x/z
     * (error at most 1/128 block); integer faces and
     * greedy UV spans round-trip exactly, the shader
     * re-applies the UV_EPS far-edge shave. Setting
     * [PACKED_VERTICES] false restores the float
     * path whole (one-line rollback).
     */
    @Volatile var PACKED_VERTICES: Boolean = true
    const val PACKED_VERTEX_BYTES = 8
    const val PACKED_FACE_BYTES = 44
    const val FLOAT_FACE_BYTES = 112
    /** Faces whose vertices fit one u16 index group. */
    const val PACKED_GROUP_FACES = 16384

    /**
     * Tile-local UV ceiling shave (v1.29.0): merged faces emit
     * local UV up to width/height minus this, so the shader's
     * fract() wrap never lands exactly on the tile's far edge
     * and flips to the near edge.
     */
    const val UV_EPS = 1f / 512f

    // Band of one face (member since v1.60.0: the local
    // funs in partitionBands/nearTorches allocated a
    // closure object per chunk mesh). Corners 0/1 are the
    // lowest on every emitted face (cube, shape box and
    // greedy rectangle alike: side faces start at the
    // bottom edge, top/bottom faces are flat), so two
    // reads replace the old six-vertex scan run in both
    // passes (v1.35.0). Band assignment is unchanged; the
    // expansion equivalence tests pin the corner order.
    internal inline fun bandIndex(
        data: FloatArray, faceAt: Int
    ): Int {
        val y0 = data[faceAt + 1]
        val y1 = data[faceAt + VERTEX_FLOATS + 1]
        val minY = if (y0 < y1) y0 else y1
        // BAND_HEIGHT is 128 (v1.97.0): scaling by
        // its reciprocal is exact, same band.
        return (minY * (1f / BAND_HEIGHT)).toInt()
            .coerceAtLeast(0)
    }

    /** Highest vertex y of one mesher face (v1.84.0). */
    internal inline fun faceTopY(
        data: FloatArray, faceAt: Int
    ): Float {
        var mx = data[faceAt + 1]
        for (v in 1..5) {
            val y = data[faceAt + v * VERTEX_FLOATS + 1]
            if (y > mx) mx = y
        }
        return mx
    }

    /** Any vertex above [limit] (v1.97.0): the
     *  deep verdict only asks whether the face top
     *  stays at or below the limit, so the first
     *  vertex over it settles the answer; deep
     *  faces still scan all six to confirm. */
    internal inline fun faceTopAboveLimit(
        data: FloatArray, faceAt: Int, limit: Float
    ): Boolean {
        for (v in 0..5) {
            if (data[faceAt + v * VERTEX_FLOATS + 1] >
                limit
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Partition slot of one face (v1.84.0): each
     * 128-band splits into a deep sub-band (slot
     * band*2, faces whose actual top is at or below
     * surfaceMinY-2, the v1.82.0 deep rule applied
     * per face) and the rest (slot band*2+1). The
     * surface band used to draw its buried cave /
     * mountain-interior faces whole: local count
     * 184 faces/chunk at depth 128 (12% of the faces
     * left after whole-band deep culling), 1677 at
     * exaggerated depth 256, 432 at depth 312.
     * Without a surface minimum every face is rest,
     * exactly the old partition.
     */
    internal inline fun slotIndex(
        data: FloatArray, faceAt: Int,
        maxBands: Int, surfaceMinY: Int
    ): Int {
        // Corners 0/1 read once (v2.2.0): bandIndex
        // read the pair to place the band, the deep
        // verdict read the same pair again, and
        // faceTopAboveLimit then rescanned from
        // corner 0 -- about 6669 faces a chunk at
        // depth 128. One read pair now places the
        // band (same minY, same reciprocal scale as
        // bandIndex) and seeds the deep verdict:
        // both corners at or below the limit plus
        // corners 2..5 at or below it is exactly
        // faceTopY <= limit, and the scan still
        // stops at the first vertex over it. Same
        // verdict, same slot.
        val y0 = data[faceAt + 1]
        val y1 = data[faceAt + VERTEX_FLOATS + 1]
        val minY = if (y0 < y1) y0 else y1
        val band = (minY * (1f / BAND_HEIGHT)).toInt()
            .coerceAtLeast(0)
            .coerceAtMost(maxBands - 1)
        val deep = if (surfaceMinY == Int.MIN_VALUE) {
            false
        } else {
            val limit = surfaceMinY - 2f
            val maxCorner = if (y0 > y1) y0 else y1
            if (!(minY <= limit) || maxCorner > limit) {
                false
            } else {
                var above = false
                var v = 2
                while (v <= 5) {
                    if (data[faceAt + v * VERTEX_FLOATS + 1] >
                        limit
                    ) {
                        above = true
                        break
                    }
                    v++
                }
                !above
            }
        }
        return band * 2 + if (deep) 0 else 1
    }

    // Partition slot scratch (v1.92.0): countBands used
    // to compute every face's slot and throw it away,
    // then fillBands recomputed the same slot (band
    // division + six-vertex top scan + deep verdict)
    // for every face again -- about 6669 duplicate
    // slot computations per depth-128 chunk on the
    // meshing worker. The count pass now records each
    // slot in a thread-local reusable array and the
    // fill pass reads it back; bands and face order
    // are unchanged.
    private class PartitionScratch {
        var opaqueSlots = IntArray(8192)
        var transSlots = IntArray(1024)
        // Count/cursor/band tables (v1.93.0): six
        // small arrays were allocated per chunk mesh
        // (two counts, two band tables, two fill
        // cursors, 18 slots each). Reused here; counts
        // and cursors are re-zeroed over the slot
        // range and band references cleared after
        // each partition so nothing is retained.
        var opaqueCounts = IntArray(18)
        var transCounts = IntArray(18)
        var opaqueBands = arrayOfNulls<FloatArray>(18)
        var transBands = arrayOfNulls<FloatArray>(18)
        var opaqueCursors = IntArray(18)
        var transCursors = IntArray(18)
        // nearTorches verdicts (v1.93.0), see there.
        var torchKept = BooleanArray(128)
    }
    private val partitionScratch =
        ThreadLocal.withInitial { PartitionScratch() }

    private fun countBands(
        data: FloatArray, counts: IntArray, maxBands: Int,
        surfaceMinY: Int, slots: IntArray
    ) {
        var at = 0
        var face = 0
        while (at + FACE_FLOATS <= data.size) {
            val slot =
                slotIndex(data, at, maxBands, surfaceMinY)
            slots[face++] = slot
            counts[slot]++
            at += FACE_FLOATS
        }
    }

    /**
     * Lowest surface column of a chunk snapshot
     * (v1.82.0): per column the highest opaque solid
     * block, minimum over the 16x16 columns. A cave
     * mouth, deep pit or ocean floor pulls the
     * minimum down, so deep-band culling stays
     * conservative exactly where an opening could
     * reveal the underground. Runs on the meshing
     * worker; the descending scan stops per column
     * at its surface.
     */
    fun surfaceMinY(snapshot: FlatChunkSnapshot): Int {
        // Direct stride walk (v1.92.0): every cell used
        // to go through getLocal (call + bounds check +
        // index multiply), about 6600 cells per chunk
        // at topY 90 / surface 64. The column base is
        // computed once and each layer step is a single
        // -324 stride; a minimum of 0 cannot go lower,
        // so the scan stops there. Same value.
        val blocks = snapshot.blocks
        var min = Int.MAX_VALUE
        for (lz in 0..15) {
            for (lx in 0..15) {
                var top = 0
                var y = snapshot.topY
                var idx = (y + 1) * 324 + (lz + 1) * 18 +
                    (lx + 1)
                while (y >= 0) {
                    val b = blocks[idx].toInt()
                    if (Blocks.isSolid(b) &&
                        !Blocks.isTransparent(b)
                    ) {
                        top = y
                        break
                    }
                    idx -= 324
                    y--
                }
                if (top < min) {
                    min = top
                    if (min == 0) return 0
                }
            }
        }
        return if (min == Int.MAX_VALUE) 0 else min
    }

    private fun fillBands(
        data: FloatArray,
        bands: Array<FloatArray?>,
        slots: IntArray,
        cursors: IntArray,
        slotCount: Int
    ) {
        cursors.fill(0, 0, slotCount)
        var at = 0
        var face = 0
        while (at + FACE_FLOATS <= data.size) {
            // Slot recorded by countBands (v1.92.0).
            val slot = slots[face++]
            val out = bands[slot]!!
            val dst = cursors[slot]
            // Indexed form: unique corners 0,1,2,5 (the
            // mesher emits ORDER 0,1,2,0,2,3, so slots 3
            // and 4 duplicate slots 0 and 2 exactly).
            // Slots 0-2 are contiguous in the source
            // (v1.64.0): two copies per face, not four.
            data.copyInto(
                out, dst, at, at + 3 * VERTEX_FLOATS
            )
            data.copyInto(
                out, dst + 3 * VERTEX_FLOATS,
                at + 5 * VERTEX_FLOATS,
                at + 6 * VERTEX_FLOATS
            )
            cursors[slot] = dst + INDEXED_FACE_FLOATS
            at += FACE_FLOATS
        }
    }

    fun partitionBands(
        mesh: MeshData, surfaceMinY: Int = Int.MIN_VALUE
    ): List<BandData> {
        if (mesh.isEmpty) return emptyList()
        // Two-pass exact partition (v1.31.0): the old split ran
        // a HashMap of growable lists, one intArrayOf allocation
        // per face and a copy per band on the meshing worker.
        // Count faces per slot, allocate exact arrays, fill by
        // cursor; face order inside a slot is emission order.
        // Slots are deep/rest sub-bands (v1.84.0, see
        // slotIndex): a band gains a second BandData only
        // when it holds both deep and rest faces, so the
        // far above-ground draw count is unchanged (the
        // deep sub-band is skipped, the rest draws) and
        // near/underground views pay at most one extra
        // draw per chunk for the complete interior.
        val maxBands = World.HEIGHT / BAND_HEIGHT + 1
        val slots = maxBands * 2
        val scratch = partitionScratch.get()
        if (scratch.opaqueCounts.size < slots) {
            scratch.opaqueCounts = IntArray(slots)
            scratch.transCounts = IntArray(slots)
            scratch.opaqueBands =
                arrayOfNulls<FloatArray>(slots)
            scratch.transBands =
                arrayOfNulls<FloatArray>(slots)
            scratch.opaqueCursors = IntArray(slots)
            scratch.transCursors = IntArray(slots)
        }
        val opaqueCounts = scratch.opaqueCounts
        val transCounts = scratch.transCounts
        opaqueCounts.fill(0, 0, slots)
        transCounts.fill(0, 0, slots)
        val opaqueFaces = mesh.opaque.size / FACE_FLOATS
        val transFaces = mesh.trans.size / FACE_FLOATS
        if (scratch.opaqueSlots.size < opaqueFaces) {
            scratch.opaqueSlots = IntArray(
                maxOf(opaqueFaces, scratch.opaqueSlots.size * 2)
            )
        }
        if (scratch.transSlots.size < transFaces) {
            scratch.transSlots = IntArray(
                maxOf(transFaces, scratch.transSlots.size * 2)
            )
        }
        countBands(
            mesh.opaque, opaqueCounts, maxBands,
            surfaceMinY, scratch.opaqueSlots
        )
        countBands(
            mesh.trans, transCounts, maxBands,
            surfaceMinY, scratch.transSlots
        )
        val opaqueBands = scratch.opaqueBands
        val transBands = scratch.transBands
        for (i in 0 until slots) {
            opaqueBands[i] = null
            transBands[i] = null
            if (opaqueCounts[i] > 0) {
                opaqueBands[i] =
                    FloatArray(opaqueCounts[i] * INDEXED_FACE_FLOATS)
            }
            if (transCounts[i] > 0) {
                transBands[i] =
                    FloatArray(transCounts[i] * INDEXED_FACE_FLOATS)
            }
        }
        fillBands(
            mesh.opaque, opaqueBands,
            scratch.opaqueSlots,
            scratch.opaqueCursors, slots
        )
        fillBands(
            mesh.trans, transBands,
            scratch.transSlots,
            scratch.transCursors, slots
        )
        val result = ArrayList<BandData>()
        for (i in 0 until slots) {
            if (opaqueBands[i] == null && transBands[i] == null) {
                continue
            }
            val band = i / 2
            val deep = i % 2 == 0 &&
                surfaceMinY != Int.MIN_VALUE
            val bandMinY = (band * BAND_HEIGHT).toFloat()
            val bandMaxY = ((band + 1) * BAND_HEIGHT).toFloat()
            result.add(
                BandData(
                    minY = bandMinY,
                    // Deep faces top out at surfaceMinY-2;
                    // the tighter box also frustum-culls
                    // sooner. Rest keeps the full band
                    // box (its faces may start anywhere).
                    maxY = if (deep) {
                        min(
                            bandMaxY,
                            maxOf(
                                bandMinY + 1f,
                                surfaceMinY - 1f
                            )
                        )
                    } else {
                        bandMaxY
                    },
                    opaque = opaqueBands[i] ?: FloatArray(0),
                    trans = transBands[i] ?: FloatArray(0),
                    deep = deep
                )
            )
        }
        // Drop table references (v1.93.0): the band
        // arrays live on in the result; the scratch
        // tables must not retain them between meshes.
        opaqueBands.fill(null, 0, slots)
        transBands.fill(null, 0, slots)
        return result
    }

    /**
     * Strip deep bands for delayed upload (v1.88.0,
     * worker thread): returns the surface bands to
     * pack/upload now plus the deferred deep face
     * count. Face conservation is exact: surface
     * faces + deferred faces = partitioned faces,
     * so counts, budgets and GPU accounting derived
     * from the stripped list stay honest. No deep
     * bands returns the input list itself.
     */
    class StrippedBands(
        val bands: List<BandData>,
        val deferredFaces: Int
    )

    fun stripDeepBands(bands: List<BandData>): StrippedBands {
        var deferred = 0
        for (band in bands) {
            if (band.deep) {
                deferred += band.opaqueFaces + band.transFaces
            }
        }
        if (deferred == 0) return StrippedBands(bands, 0)
        val rest = ArrayList<BandData>(bands.size)
        for (band in bands) {
            if (!band.deep) rest.add(band)
        }
        return StrippedBands(rest, deferred)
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
     * Expand indexed band data (28 floats/face) back to the
     * mesher's 6-vertex form (42 floats/face). Pure; the unit
     * tests prove expansion reproduces mesher output exactly.
     */
    fun expandIndexed(data: FloatArray): FloatArray {
        val faces = data.size / INDEXED_FACE_FLOATS
        val out = FloatArray(faces * FACE_FLOATS)
        var dst = 0
        for (f in 0 until faces) {
            val base = f * INDEXED_FACE_FLOATS
            for (slot in ORDER) {
                val src = base + slot * VERTEX_FLOATS
                for (i in 0 until VERTEX_FLOATS) {
                    out[dst++] = data[src + i]
                }
            }
        }
        return out
    }

    /**
     * Encode one vertex into two u32 words (v1.85.0),
     * written to [out] at [at]. [bandMinY] is the
     * band base the packed py is relative to; the
     * shader adds it back through a uniform. Pure;
     * the exhaustive field tests pin every range.
     */
    // Inline (v2.3.0): packPass calls this per
    // vertex (about 26k a chunk); the body uses
    // only its parameters, so it expands at the
    // call site with identical quantise/clamp/pack.
    inline fun packVertex(
        out: IntArray, at: Int, bandMinY: Float,
        px: Float, py: Float, pz: Float,
        u: Float, v: Float, shade: Float, tile: Float
    ) {
        val qx = (px * 64f + 0.5f).toInt().coerceIn(0, 1024)
        val qy = ((py - bandMinY) * 32f + 0.5f).toInt()
            .coerceIn(0, 4096)
        val qz = (pz * 64f + 0.5f).toInt().coerceIn(0, 1024)
        // UV far edge is span - UV_EPS, near edge 0:
        // the integer span is the whole information.
        val qu = (u + 0.5f).toInt().coerceIn(0, 16)
        val qv = (v + 0.5f).toInt().coerceIn(0, 128)
        val qs = (shade * 64f + 0.5f).toInt().coerceIn(0, 255)
        val qt = tile.toInt().coerceIn(0, 255)
        out[at] = qx or (qy shl 11) or (qs shl 24)
        out[at + 1] = qz or (qu shl 11) or (qv shl 16) or
            (qt shl 24)
    }

    /**
     * Decode one packed vertex back to the 7-float
     * form (v1.85.0), for tests and diagnostics. The
     * GPU shader performs the identical decode.
     */
    fun unpackVertex(
        w0: Int, w1: Int, bandMinY: Float, out: FloatArray, at: Int
    ) {
        out[at] = (w0 and 0x7FF) / 64f
        out[at + 1] = bandMinY + ((w0 ushr 11) and 0x1FFF) / 32f
        out[at + 2] = (w1 and 0x7FF) / 64f
        val qu = (w1 ushr 11) and 0x1F
        val qv = (w1 ushr 16) and 0xFF
        out[at + 3] = if (qu == 0) 0f else qu - UV_EPS
        out[at + 4] = if (qv == 0) 0f else qv - UV_EPS
        out[at + 5] = (w0 ushr 24) / 64f
        out[at + 6] = (w1 ushr 24).toFloat()
    }

    // Pack scratch (v1.92.0): packPass put every vertex
    // into the direct buffer with two bounds-checked
    // IntBuffer.put calls (about 53k per chunk) and
    // the index builder six ShortBuffer.put per face
    // (about 40k). Words/indices now land in a
    // thread-local reusable array first and cross into
    // the direct buffer in one bulk put per segment.
    // Retention is capped; a segment over the cap uses
    // a temporary array that is not kept. Packed bytes
    // are identical either way.
    internal const val PACK_SCRATCH_MAX_WORDS = 131072
    internal const val PACK_SCRATCH_MAX_SHORTS = 98304

    private class PackScratch {
        var words = IntArray(32768)
        var shorts = ShortArray(24576)
    }
    private val packScratch =
        ThreadLocal.withInitial { PackScratch() }

    private fun packPass(
        data: FloatArray, bandMinY: Float
    ): java.nio.ByteBuffer? {
        if (data.isEmpty()) return null
        val verts = data.size / VERTEX_FLOATS
        val buf = java.nio.ByteBuffer
            .allocateDirect(verts * PACKED_VERTEX_BYTES)
            .order(java.nio.ByteOrder.nativeOrder())
        val need = verts * 2
        val scratch = packScratch.get()
        val words = if (need <= PACK_SCRATCH_MAX_WORDS) {
            if (scratch.words.size < need) {
                scratch.words = IntArray(
                    minOf(
                        PACK_SCRATCH_MAX_WORDS,
                        maxOf(need, scratch.words.size * 2)
                    )
                )
            }
            scratch.words
        } else {
            IntArray(need)
        }
        var at = 0
        var wordAt = 0
        while (at < data.size) {
            packVertex(
                words, wordAt, bandMinY,
                data[at], data[at + 1], data[at + 2],
                data[at + 3], data[at + 4], data[at + 5],
                data[at + 6]
            )
            wordAt += 2
            at += VERTEX_FLOATS
        }
        buf.asIntBuffer().put(words, 0, need)
        buf.position(0)
        return buf
    }

    /** One index segment into [shorts] in bulk (v1.92.0). */
    private fun writeIndexSegment(
        shorts: java.nio.ShortBuffer, base: Int, faces: Int
    ) {
        if (faces <= 0) return
        val need = faces * 6
        val scratch = packScratch.get()
        val arr = if (need <= PACK_SCRATCH_MAX_SHORTS) {
            if (scratch.shorts.size < need) {
                scratch.shorts = ShortArray(
                    minOf(
                        PACK_SCRATCH_MAX_SHORTS,
                        maxOf(need, scratch.shorts.size * 2)
                    )
                )
            }
            scratch.shorts
        } else {
            ShortArray(need)
        }
        var at = 0
        // Index base walks (v2.3.0): base + f * 4
        // recomputed per face; the cursor visits
        // the same bases.
        var b = base
        for (f in 0 until faces) {
            arr[at++] = b.toShort()
            arr[at++] = (b + 1).toShort()
            arr[at++] = (b + 2).toShort()
            arr[at++] = b.toShort()
            arr[at++] = (b + 2).toShort()
            arr[at++] = (b + 3).toShort()
            b += 4
        }
        shorts.put(arr, 0, need)
    }

    /**
     * Pack partitioned bands (v1.85.0), worker thread.
     * Both meshers feed this same post-process, so
     * their byte-identical float output packs
     * identically. Returns the group plan and
     * releases the bands' float arrays, or null when
     * the chunk must use the float fallback:
     * [PACKED_VERTICES] off, or one band pass over
     * [PACKED_GROUP_FACES] faces (its vertices alone
     * would overflow u16 indices). Bands are assigned
     * to groups in order, opaque then translucent
     * segment per band; index buffers are built here
     * with segment base vertices baked in.
     */
    /** Direct-buffer OOM latches (v1.85.0 crash
     *  hardening): counted for the perf line. */
    @Volatile var packedOomLatches: Int = 0
        private set

    fun packBands(bands: List<BandData>): PackedPlan? {
        if (!PACKED_VERTICES || bands.isEmpty()) return null
        return try {
            packBandsInner(bands)
        } catch (e: OutOfMemoryError) {
            // Direct memory exhausted: latch packing
            // off for the session and keep this chunk
            // on the float path (arrays are released
            // only after every packed buffer exists,
            // but a half-packed band must be reset).
            PACKED_VERTICES = false
            packedOomLatches++
            for (band in bands) {
                band.packedOpaque = null
                band.packedTrans = null
            }
            null
        }
    }

    private fun packBandsInner(bands: List<BandData>): PackedPlan? {
        for (band in bands) {
            if (band.opaqueFaces > PACKED_GROUP_FACES ||
                band.transFaces > PACKED_GROUP_FACES
            ) {
                return null
            }
        }
        // Group assignment: fill each group to the
        // u16 vertex ceiling before opening the next.
        val groupFaces = ArrayList<Int>()
        var group = 0
        var groupVerts = 0
        groupFaces.add(0)
        for (band in bands) {
            val bandVerts =
                (band.opaqueFaces + band.transFaces) * 4
            if (groupVerts > 0 &&
                groupVerts + bandVerts > 65536
            ) {
                group++
                groupVerts = 0
                groupFaces.add(0)
            }
            band.group = group
            groupVerts += bandVerts
            groupFaces[group] +=
                band.opaqueFaces + band.transFaces
        }
        // Index buffers with baked segment bases, and
        // per-band draw offsets into them.
        val groups = ArrayList<PackedGroup>()
        val groupVertBase = IntArray(groupFaces.size)
        val groupIndexAt = IntArray(groupFaces.size)
        val indexBufs = Array(groupFaces.size) { g ->
            java.nio.ByteBuffer
                .allocateDirect(maxOf(2, groupFaces[g] * 12))
                .order(java.nio.ByteOrder.nativeOrder())
        }
        for (band in bands) {
            val g = band.group
            val shorts = indexBufs[g].asShortBuffer()
            shorts.position(groupIndexAt[g] / 2)
            band.opaqueIndexOffset = groupIndexAt[g]
            var base = groupVertBase[g]
            writeIndexSegment(shorts, base, band.opaqueFaces)
            groupIndexAt[g] += band.opaqueFaces * 12
            base += band.opaqueFaces * 4
            band.transIndexOffset = groupIndexAt[g]
            writeIndexSegment(shorts, base, band.transFaces)
            groupIndexAt[g] += band.transFaces * 12
            groupVertBase[g] =
                base + band.transFaces * 4
        }
        // Packed group scan hoist (v6.266.0):
        // count once, no indices range.
        val groupCount = groupFaces.size
        var g = -1
        while (++g < groupCount) {
            indexBufs[g].position(0)
            groups.add(
                PackedGroup(
                    vertexBytes = groupVertBase[g] *
                        PACKED_VERTEX_BYTES,
                    indexData = indexBufs[g],
                    faces = groupFaces[g]
                )
            )
        }
        // Vertex bytes last: only now release floats,
        // so a failure above leaves the fallback whole.
        for (band in bands) {
            band.packedOpaque = packPass(band.opaque, band.minY)
            band.packedTrans = packPass(band.trans, band.minY)
            band.opaque = FloatArray(0)
            band.trans = FloatArray(0)
        }
        return PackedPlan(groups)
    }

    /**
     * Packed upload segment table (v1.92.0): the GL
     * uploader used to rebuild this table on every
     * 64KB slice call -- six ArrayLists and six boxed
     * adds per segment, about five calls per packed
     * chunk. It is a pure function of the bands and
     * plan, so it is built once into a flat IntArray
     * (stride [SEG_STRIDE]: kind 0 vertex / 1 index,
     * group, band, pass, destination byte offset,
     * byte count) and cached by the upload result.
     * Segment order is vertex segments in band order
     * (opaque then translucent per band), then one
     * index segment per group -- exactly the old
     * rebuild order.
     */
    const val SEG_STRIDE = 6

    fun packedSegmentTable(
        bands: List<BandData>, plan: PackedPlan
    ): IntArray {
        var segCount = plan.groups.size
        for (band in bands) {
            if (band.opaqueFaces > 0) segCount++
            if (band.transFaces > 0) segCount++
        }
        val out = IntArray(segCount * SEG_STRIDE)
        val groupDst = IntArray(plan.groups.size)
        var at = 0
        // Segment table hoist (v6.244.0): counts once,
        // while steps instead of indices ranges.
        val bandCount = bands.size
        val groupCount = plan.groups.size
        var bi = 0
        while (bi < bandCount) {
            val band = bands[bi]
            bi++
            if (band.opaqueFaces > 0) {
                out[at] = 0
                out[at + 1] = band.group
                out[at + 2] = bi - 1
                out[at + 3] = 0
                out[at + 4] = groupDst[band.group]
                out[at + 5] = band.opaqueFaces * 32
                groupDst[band.group] += band.opaqueFaces * 32
                at += SEG_STRIDE
            }
            if (band.transFaces > 0) {
                out[at] = 0
                out[at + 1] = band.group
                out[at + 2] = bi - 1
                out[at + 3] = 1
                out[at + 4] = groupDst[band.group]
                out[at + 5] = band.transFaces * 32
                groupDst[band.group] += band.transFaces * 32
                at += SEG_STRIDE
            }
        }
        var g = 0
        while (g < groupCount) {
            out[at] = 1
            out[at + 1] = g
            out[at + 2] = -1
            out[at + 3] = 0
            out[at + 4] = 0
            out[at + 5] = plan.groups[g].indexBytes
            at += SEG_STRIDE
            g++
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

        /** Grow once for a whole face (v1.31.0 bulk emit). */
        inline fun ensure(extra: Int) {
            if (size + extra > arr.size) {
                var cap = arr.size * 2
                while (cap < size + extra) cap *= 2
                arr = arr.copyOf(cap)
            }
        }
        inline fun toArray(): FloatArray = arr.copyOf(size)
        inline fun reset() { size = 0 }
    }

    // Worker-thread scratch (v1.14.0): meshing runs on a small pool,
    // so per-thread lists avoid reallocating ~144KB per chunk mesh.
    private val opaqueScratch = ThreadLocal.withInitial { FloatList(32768) }
    private val transScratch = ThreadLocal.withInitial { FloatList(4096) }
    private val aoScratch = ThreadLocal.withInitial { FloatArray(4) }
    private val cornerScratch =
        ThreadLocal.withInitial { FloatArray(4) }

    // Greedy-merge scratch (v1.29.0), worker-thread local like
    // the lists above: packed face records, counting-sort order,
    // bucket counts and the per-plane occupancy grid.
    private class GreedyScratch {
        var pos = IntArray(8192)
        var key = LongArray(8192)
        var order = IntArray(8192)
        // Bucket per record, filled once in emitGreedy
        // (v1.62.0): the counting sort derived it twice.
        var bucket = IntArray(8192)
        var counts = IntArray(1088)
        val grid = IntArray(16 * World.HEIGHT) { -1 }
        var size = 0
        inline fun reset() { size = 0 }
        inline fun add(p: Int, k: Long) {
            if (size >= pos.size) {
                pos = pos.copyOf(pos.size * 2)
                key = key.copyOf(key.size * 2)
                order = order.copyOf(order.size * 2)
                bucket = bucket.copyOf(bucket.size * 2)
            }
            pos[size] = p
            key[size] = k
            size++
        }
    }
    private val greedyScratch =
        ThreadLocal.withInitial { GreedyScratch() }

    // Greedy axis tables (v1.29.0), derived from FACES: for each
    // direction, the plane axis, the axis tile-local U runs
    // along (with sign), and the axis tile-local V runs along
    // (with sign). Corner local UVs are 0:(0,1) 1:(1,1) 2:(1,0)
    // 3:(0,0); the expansion-equivalence tests pin these tables.
    private val DIR_PLANE_AXIS = intArrayOf(0, 0, 1, 1, 2, 2)
    private val DIR_PLANE_OFF = intArrayOf(1, 0, 1, 0, 1, 0)
    private val DIR_A_AXIS = intArrayOf(2, 2, 0, 0, 0, 0)
    private val DIR_A_SIGN = intArrayOf(-1, 1, 1, 1, 1, -1)
    private val DIR_B_AXIS = intArrayOf(1, 1, 2, 2, 1, 1)
    private val DIR_B_SIGN = intArrayOf(-1, -1, 1, -1, -1, -1)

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

    /**
     * AO occluder table (v1.64.0), derived once from
     * [DIRS]/[FACES]: a face's four corners read
     * side1/side2/corner each — twelve reads of only
     * eight distinct cells (the 3x3 ring in the neighbour
     * plane; each edge cell serves two corners). Per
     * direction, 36 ints: the eight cells' (dx, dy, dz)
     * offsets from the centre block (tangent1 -/+,
     * tangent2 -/+, then diagonals (-,-), (-,+), (+,-),
     * (+,+) in tangent signs), then per corner the
     * (side1, side2, corner) indices into those eight.
     * The C++ core carries the same table in snapshot
     * units; V164Test pins every entry against the old
     * twelve-read formula.
     */
    internal val AO_TABLE = IntArray(6 * 36).also { table ->
        for (dir in 0..5) {
            val n = DIRS[dir]
            val axis = when {
                n[0] != 0 -> 0
                n[1] != 0 -> 1
                else -> 2
            }
            val t1 = (axis + 1) % 3
            val t2 = (axis + 2) % 3
            val base = dir * 36
            val cells = intArrayOf(
                -1, 0, 1, 0, 0, -1, 0, 1,
                -1, -1, -1, 1, 1, -1, 1, 1
            )
            for (i in 0 until 8) {
                val off = intArrayOf(n[0], n[1], n[2])
                off[t1] += cells[i * 2]
                off[t2] += cells[i * 2 + 1]
                table[base + i * 3] = off[0]
                table[base + i * 3 + 1] = off[1]
                table[base + i * 3 + 2] = off[2]
            }
            for (i in 0..3) {
                val c = FACES[dir][i]
                val s1 = if (c[t1] > 0.5f) 1 else -1
                val s2 = if (c[t2] > 0.5f) 1 else -1
                table[base + 24 + i * 3] = if (s1 < 0) 0 else 1
                table[base + 24 + i * 3 + 1] =
                    if (s2 < 0) 2 else 3
                table[base + 24 + i * 3 + 2] =
                    4 + (if (s1 > 0) 2 else 0) +
                        (if (s2 > 0) 1 else 0)
            }
        }
    }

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
    private const val FLAG_LAVA = 128

    /** Rule tables for every block id, built once and cached. */
    val nativeTables: NativeTables by lazy { buildNativeTables() }

    /**
     * True only for the cached [nativeTables] instance
     * (v1.54.0): those arrays are built once and never
     * mutated anywhere, so the native mesher may skip
     * revalidating them on every chunk. Any other tables
     * object gets the full native validation.
     */
    inline fun isCachedTables(tables: NativeTables): Boolean =
        tables === nativeTables

    fun buildNativeTables(): NativeTables {
        val ids = Blocks.MAX_ID + 1
        val tiles = IntArray(ids * 6)
        val flags = ByteArray(ids)
        val shapeOffsets = IntArray(ids + 1)
        val boxes = ArrayList<Float>()
        for (id in 0 until ids) {
            val b = id
            for (dir in 0..5) tiles[id * 6 + dir] = Textures.tileFor(b, dir)
            var f = 0
            if (Blocks.isTransparent(b)) f = f or FLAG_TRANSPARENT
            if (Blocks.isShape(b)) f = f or FLAG_SHAPE
            if (WaterFlow.isWater(b)) f = f or FLAG_WATER
            if (Fluid.isLava(b)) f = f or FLAG_LAVA
            // Coloured glass shares the glass flag (v1.36.0):
            // transparent pass, no inner faces between glass.
            if (b == Blocks.GLASS || Building.isColoredGlass(b)) {
                f = f or FLAG_GLASS
            }
            if (b == Blocks.LEAVES_DARK) f = f or FLAG_LEAVES_DARK
            if (b == Blocks.LEAVES_LIGHT) f = f or FLAG_LEAVES_LIGHT
            if (b == Blocks.TORCH || b == Blocks.CAMPFIRE ||
                Building.isLantern(b) ||
                b == Blocks.EMBER_BLOCK || Fluid.isLava(b) ||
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
        shapeOffsets[ids] = boxes.size / 6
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
    /**
     * Flat light sources (v1.56.0): four floats per light
     * (x, y, z, scale) in one array end to end — collection
     * on the GL thread, this filter and both mesh paths.
     * The old shape built a list of per-light arrays, a
     * filtered list, then a flattened copy for the native
     * mesher on every submission. Same lights, same order,
     * same values; when every light is near, the input
     * array is returned as-is with no copy.
     */
    /** Shared empty light array (v1.56.0). */
    val EMPTY_TORCHES = FloatArray(0)

    // One light's reach test (member since v1.60.0, was
    // a per-call local fun in nearTorches).
    private inline fun torchNear(
        torches: FloatArray, at: Int,
        x0: Int, z0: Int, topY: Int
    ): Boolean {
        val reach = 7f * torches[at + 3] + 1f
        return torches[at] >= x0 - reach &&
            torches[at] <= x0 + World.CHUNK + reach &&
            torches[at + 2] >= z0 - reach &&
            torches[at + 2] <= z0 + World.CHUNK + reach &&
            torches[at + 1] >= -reach &&
            torches[at + 1] <= topY + 1 + reach
    }

    fun nearTorches(
        cx: Int, cz: Int, topY: Int, torches: FloatArray
    ): FloatArray {
        if (torches.isEmpty()) return torches
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        // Verdicts recorded once (v1.93.0): the count
        // pass judged reach and the copy pass judged
        // it again for every light. The thread-local
        // verdict scratch halves the reach tests when
        // any light is dropped; kept lights, order
        // and values are unchanged.
        val scratch = partitionScratch.get()
        val lights = torches.size / 4
        if (scratch.torchKept.size < lights) {
            scratch.torchKept = BooleanArray(
                maxOf(lights, scratch.torchKept.size * 2)
            )
        }
        val verdicts = scratch.torchKept
        var kept = 0
        var at = 0
        var li = 0
        while (at + 4 <= torches.size) {
            val near = torchNear(torches, at, x0, z0, topY)
            verdicts[li++] = near
            if (near) kept++
            at += 4
        }
        if (kept * 4 == torches.size) return torches
        val out = FloatArray(kept * 4)
        var dst = 0
        at = 0
        li = 0
        while (at + 4 <= torches.size) {
            if (verdicts[li]) {
                torches.copyInto(out, dst, at, at + 4)
                dst += 4
            }
            li++
            at += 4
        }
        return out
    }

    fun buildSnapshot(
        snapshot: ChunkSnapshot,
        torchesIn: FloatArray,
        useNative: Boolean
    ): MeshData {
        val tier = lightingIndex
        val torches = if (tier > Lighting.TIER_OFF) {
            EMPTY_TORCHES
        } else {
            nearTorches(
                snapshot.cx, snapshot.cz, snapshot.topY, torchesIn
            )
        }
        if (useNative && !nativeFailed && NativeMesher.loaded) {
            val tables = nativeTables
            val result = NativeMesher.build(
                snapshot.cx, snapshot.cz, snapshot.topY,
                snapshot.exportFlat(), torches, tables,
                aoStrength,
                tablesPrevalidated = isCachedTables(tables)
            )
            if (result != null && result.size == 2 &&
                result[0].size % FACE_FLOATS == 0 &&
                result[1].size % FACE_FLOATS == 0
            ) {
                lastUsedNative = true
                val mesh = MeshData(result[0], result[1])
                applyLighting(
                    mesh, tier,
                    { x, y, z -> snapshot.get(x, y, z) },
                    snapshot.cx, snapshot.cz, snapshot.topY,
                    torchesIn
                )
                return mesh
            }
            nativeFailed = true
        }
        lastUsedNative = false
        val mesh = build(
            snapshot.cx, snapshot.cz, snapshot.topY,
            { x, y, z -> snapshot.get(x, y, z) }, torches
        )
        applyLighting(
            mesh, tier,
            { x, y, z -> snapshot.get(x, y, z) },
            snapshot.cx, snapshot.cz, snapshot.topY, torchesIn
        )
        return mesh
    }

    /**
     * Dual-channel light field over the snapshot region,
     * applied to the finished mesh (v4.0.0). Shared by
     * the native and Kotlin mesh paths so both produce
     * the same lit result; off tier is a no-op and the
     * old torch-boost look stays byte-identical.
     */
    private fun applyLighting(
        mesh: MeshData, tier: Int,
        get: (Int, Int, Int) -> Int,
        cx: Int, cz: Int, topY: Int,
        external: FloatArray
    ) {
        if (tier <= Lighting.TIER_OFF || mesh.isEmpty) return
        val field = Lighting.compute(
            get, cx * World.CHUNK, cz * World.CHUNK,
            topY, external
        )
        Lighting.apply(mesh, field, tier)
    }

    /**
     * Mesh a flattened snapshot (v1.16.0): native when allowed and
     * healthy, Kotlin otherwise, same failure latch as
     * [buildSnapshot]. The flat array is handed to C++ as-is; the
     * Kotlin path reads it through local coordinates.
     */
    fun buildFlat(
        snapshot: FlatChunkSnapshot,
        torchesIn: FloatArray,
        useNative: Boolean
    ): MeshData {
        val tier = lightingIndex
        val torches = if (tier > Lighting.TIER_OFF) {
            EMPTY_TORCHES
        } else {
            nearTorches(
                snapshot.cx, snapshot.cz, snapshot.topY, torchesIn
            )
        }
        if (useNative && !nativeFailed && NativeMesher.loaded) {
            val tables = nativeTables
            val result = NativeMesher.build(
                snapshot.cx, snapshot.cz, snapshot.topY,
                snapshot.blocks, torches, tables, aoStrength,
                tablesPrevalidated = isCachedTables(tables)
            )
            if (result != null && result.size == 2 &&
                result[0].size % FACE_FLOATS == 0 &&
                result[1].size % FACE_FLOATS == 0
            ) {
                lastUsedNative = true
                val mesh = MeshData(result[0], result[1])
                val x0 = snapshot.cx * World.CHUNK
                val z0 = snapshot.cz * World.CHUNK
                applyLighting(
                    mesh, tier,
                    { x, y, z ->
                        snapshot.getLocal(x - x0, y, z - z0)
                    },
                    snapshot.cx, snapshot.cz, snapshot.topY,
                    torchesIn
                )
                return mesh
            }
            nativeFailed = true
        }
        lastUsedNative = false
        val x0 = snapshot.cx * World.CHUNK
        val z0 = snapshot.cz * World.CHUNK
        val mesh = build(
            snapshot.cx, snapshot.cz, snapshot.topY,
            { x, y, z -> snapshot.getLocal(x - x0, y, z - z0) },
            torches
        )
        applyLighting(
            mesh, tier,
            { x, y, z -> snapshot.getLocal(x - x0, y, z - z0) },
            snapshot.cx, snapshot.cz, snapshot.topY, torchesIn
        )
        return mesh
    }

    inline fun faceVisible(block: Int, neighbor: Int): Boolean =
        faceVisibleClass(
            WaterFlow.isWater(block),
            Fluid.isLava(block),
            block == Blocks.GLASS ||
                Building.isColoredGlass(block),
            neighbor
        )

    // Same decision with the block's water/glass class
    // precomputed (v1.62.0): the scan judged it once per
    // block instead of once per face. C++ mirrors this
    // through its flags byte.
    @PublishedApi internal inline fun faceVisibleClass(
        blockWater: Boolean, blockLava: Boolean,
        blockGlass: Boolean, neighbor: Int
    ): Boolean {
        if (neighbor == Blocks.AIR) return true
        // Same fluid hides the shared face; the opposite
        // fluid keeps it, so a water/lava meeting shows
        // both surfaces until it solidifies (v3.7.0).
        if (blockWater) {
            return !WaterFlow.isWater(neighbor) &&
                Blocks.isTransparent(neighbor)
        }
        if (blockLava) {
            return !Fluid.isLava(neighbor) &&
                Blocks.isTransparent(neighbor)
        }
        if (blockGlass) {
            return neighbor != Blocks.GLASS &&
                !Building.isColoredGlass(neighbor) &&
                Blocks.isTransparent(neighbor)
        }
        return Blocks.isTransparent(neighbor)
    }

    /**
     * Build both passes for chunk ([cx], [cz]). [get] answers world
     * block coordinates (snapshot or live world); [torches] holds
     * flat (x, y, z, scale) light sources, four floats each,
     * for the simplified torch light.
     *
     * Greedy coplanar merging (v1.29.0, [greedy] on): opaque
     * full-cube faces with uniform corner shade are registered
     * during the scan and merged into rectangles afterwards —
     * same direction, plane, block, tile and shade bits. Shape
     * boxes, the transparent pass (water/lava/glass) and faces
     * with an AO gradient emit exactly as before, in scan order.
     * [greedy] off is the reference path the equivalence tests
     * expand merged output against; production always merges.
     */
    fun build(
        cx: Int,
        cz: Int,
        topY: Int,
        get: (Int, Int, Int) -> Int,
        torches: FloatArray,
        greedy: Boolean = true
    ): MeshData {
        val opaque = opaqueScratch.get().apply { reset() }
        val trans = transScratch.get().apply { reset() }
        val records = greedyScratch.get().apply { reset() }
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        fun lightAt(x: Int, y: Int, z: Int): Float {
            if (torches.isEmpty()) return 0f
            var best = 0f
            var at = 0
            while (at + 4 <= torches.size) {
                val ddx = torches[at] - (x + 0.5f)
                val ddy = torches[at + 1] - (y + 0.5f)
                val ddz = torches[at + 2] - (z + 0.5f)
                // Component early-out (v1.28.0): distance is at
                // least any single component, and boost is zero
                // at 7*scale, so this skips only exact zeros.
                val scale = torches[at + 3]
                val reach = 7f * scale
                at += 4
                if (ddx >= reach || ddx <= -reach ||
                    ddy >= reach || ddy <= -reach ||
                    ddz >= reach || ddz <= -reach
                ) {
                    continue
                }
                val dist = sqrt(ddx * ddx + ddy * ddy + ddz * ddz)
                val boost = Blocks.torchBoost(dist / scale)
                if (boost > best) best = boost
            }
            return best
        }
        for (y in 0..topY) {
            for (z in z0 until z0 + World.CHUNK) {
                for (x in x0 until x0 + World.CHUNK) {
                    val b = get(x, y, z)
                    if (b == Blocks.AIR) continue
                    // Block class once per block (v1.62.0):
                    // target pass, face visibility, water
                    // surface and the AO gate all read it;
                    // each used to re-judge per face.
                    val blockIsWater = WaterFlow.isWater(b)
                    val blockIsLava = Fluid.isLava(b)
                    val blockWater = blockIsWater || blockIsLava
                    val blockGlass = b == Blocks.GLASS ||
                        Building.isColoredGlass(b)
                    val target = if (blockWater || blockGlass) {
                        trans
                    } else {
                        opaque
                    }
                    val aoBase = aoStrength > 0f &&
                        !Blocks.isTransparent(b)
                    // Torch light is lazy (v1.28.0): fully buried
                    // blocks emit no face and must not pay the
                    // torch scan — they are most of a chunk.
                    var light = -1f
                    if (Blocks.isShape(b)) {
                        // Chunk-local vertices (v1.81.0):
                        // emit 0..16 coordinates so half-
                        // block shape offsets stay exact
                        // at +/-10M, where absolute Float
                        // spacing is a whole block and the
                        // old x + 0.5f rounded away. The
                        // renderer adds the chunk origin
                        // back through the uOrigin uniform
                        // (Double subtraction, small result).
                        // C++ core mirrors this exactly.
                        emitShape(
                            target, x - x0, y, z - z0, b,
                            lightAt(x, y, z)
                        )
                        continue
                    }
                    // Buried ordinary block early-out
                    // (v1.70.0, mirrors the C++ core):
                    // underground most cells are ordinary
                    // blocks whose six neighbours are all
                    // opaque, so every face is invisible.
                    // Air is transparent, so a cell next to
                    // air never skips; water/glass take
                    // their own visibility rules and shapes
                    // returned above. Same faces, same
                    // order for everything not skipped.
                    // Neighbours read once (v1.98.0,
                    // mirrors the C++ core): the buried
                    // check read all six, the face loop
                    // read the same six again and the
                    // water top read the upper one a
                    // third time. Same cells, same
                    // order (DIRS order), same faces.
                    val nb0 = get(x + 1, y, z)
                    val nb1 = get(x - 1, y, z)
                    val nb2 = get(x, y + 1, z)
                    val nb3 = get(x, y - 1, z)
                    val nb4 = get(x, y, z + 1)
                    val nb5 = get(x, y, z - 1)
                    if (!blockWater && !blockGlass &&
                        !Blocks.isTransparent(nb0) &&
                        !Blocks.isTransparent(nb1) &&
                        !Blocks.isTransparent(nb2) &&
                        !Blocks.isTransparent(nb3) &&
                        !Blocks.isTransparent(nb4) &&
                        !Blocks.isTransparent(nb5)
                    ) {
                        continue
                    }
                    // Per-block glow once (v1.98.0):
                    // the greedy shade re-judged it
                    // for every face.
                    val blockGlow = faceGlow(b)
                    // Water top height and local coords
                    // once per block (v2.0.0, mirrors
                    // the C++ core): topH depends only
                    // on the block and its upper
                    // neighbour, yet every visible face
                    // re-judged both water checks and
                    // recomputed it, and the greedy
                    // branch recomputed x - x0 / z - z0
                    // per face. Same faces, same order.
                    val topH = if (
                        blockWater &&
                        Fluid.kindOf(nb2) != Fluid.kindOf(b)
                    ) {
                        WaterFlow.surfaceHeight(b)
                    } else {
                        1f
                    }
                    // Smoothed surface corners (v3.7.0):
                    // top and side upper edges share the
                    // four corner heights so a stream
                    // slopes instead of stepping. Null
                    // when submerged (full-height sides).
                    val corners = if (blockWater && topH < 1f) {
                        cornerScratch.get().also {
                            Fluid.cornerHeights(x, y, z, get, it)
                        }
                    } else {
                        null
                    }
                    val lx = x - x0
                    val lz = z - z0
                    for (dir in 0..5) {
                        val nb = when (dir) {
                            0 -> nb0
                            1 -> nb1
                            2 -> nb2
                            3 -> nb3
                            4 -> nb4
                            else -> nb5
                        }
                        if (!faceVisibleClass(
                                blockIsWater, blockIsLava,
                                blockGlass, nb
                            )
                        ) {
                            continue
                        }
                        if (light < 0f) light = lightAt(x, y, z)
                        // Water surface sits below the block top,
                        // lower for weaker flow (v1.24.0): lakes no
                        // longer read as solid cubes flush with the
                        // shore, and streams visibly thin out.
                        // topH itself is per-block (v2.0.0).
                        val ao = if (aoBase) {
                            faceAo(get, x, y, z, dir)
                        } else {
                            null
                        }
                        val tile = Textures.tileFor(b, dir)
                        // Mergeable (v1.29.0): opaque pass, full
                        // cube (shapes handled above, water/glass
                        // are in trans), uniform corner shade.
                        // AO gradients and per-block torch light
                        // keep faces unmerged: equivalence first.
                        val uniformAo = ao == null ||
                            (ao[0] == ao[1] && ao[0] == ao[2] &&
                                ao[0] == ao[3])
                        if (greedy && target === opaque && uniformAo) {
                            val shade = faceShade(dir, light, b) *
                                (ao?.get(0) ?: 1f) + blockGlow
                            val plane: Int
                            val a: Int
                            val bb: Int
                            when (dir) {
                                0, 1 -> { plane = lx; a = lz; bb = y }
                                2, 3 -> { plane = y; a = lx; bb = lz }
                                else -> { plane = lz; a = lx; bb = y }
                            }
                            // Greedy key (v1.47.0): shade bits |
                            // block id (12 bits, ids past 255) |
                            // tile (8 bits). C++ mirrors this.
                            // Packed pos (v1.75.0): dir 3 bits,
                            // plane/b 10 bits each for the
                            // 1024-tall world, a 4 bits.
                            records.add(
                                (dir shl 27) or (plane shl 17) or
                                    (a shl 13) or (bb shl 3),
                                (shade.toRawBits().toLong() shl 20) or
                                    (b.toLong() shl 8) or
                                    tile.toLong()
                            )
                        } else {
                            emitFace(
                                target, lx, y, lz, dir,
                                tile, light, b, topH, ao, corners
                            )
                        }
                    }
                }
            }
        }
        if (records.size > 0) {
            emitGreedy(opaque, records, topY)
        }
        return MeshData(opaque.toArray(), trans.toArray())
    }

    /** Direction shade x leaf tint (before AO and glow). */
    private inline fun faceShade(dir: Int, light: Float, block: Int): Float {
        val tint = when (block) {
            Blocks.LEAVES_DARK -> 0.68f
            Blocks.LEAVES_LIGHT -> 1.22f
            else -> 1f
        }
        return min(2f, SHADES[dir] + light) * tint
    }

    private inline fun faceGlow(block: Int): Float =
        if (block == Blocks.EMBER_BLOCK || Fluid.isLava(block)) {
            0.9f
        } else {
            0f
        }

    /**
     * Merge registered faces into rectangles (v1.29.0) and emit
     * them after the scan-emitted faces, in direction, plane,
     * row, column order — the C++ core mirrors this exactly, so
     * both meshers stay byte-identical. Side-face rectangles
     * never cross a [BAND_HEIGHT] boundary, or band culling
     * could hide their upper half.
     */
    private fun emitGreedy(
        out: FloatList, records: GreedyScratch,
        topY: Int
    ) {
        // Bucket by (dir, plane): side dirs have 16 planes,
        // top/bottom have topY+1. Counting sort, stable.
        fun bucketOf(pos: Int): Int {
            val dir = pos ushr 27
            val plane = (pos ushr 17) and 0x3FF
            return when (dir) {
                0 -> plane
                1 -> 16 + plane
                2 -> 32 + plane
                3 -> 32 + (topY + 1) + plane
                4 -> 32 + 2 * (topY + 1) + plane
                else -> 48 + 2 * (topY + 1) + plane
            }
        }
        val bucketCount = 64 + 2 * (topY + 1)
        if (records.counts.size < bucketCount) {
            records.counts = IntArray(bucketCount)
        }
        val counts = records.counts
        counts.fill(0, 0, bucketCount)
        // Bucket once per record (v1.62.0), reused by
        // both counting-sort passes.
        for (i in 0 until records.size) {
            val bucket = bucketOf(records.pos[i])
            records.bucket[i] = bucket
            counts[bucket]++
        }
        var sum = 0
        for (i in 0 until bucketCount) {
            val c = counts[i]
            counts[i] = sum
            sum += c
        }
        for (i in 0 until records.size) {
            records.order[counts[records.bucket[i]]++] = i
        }
        // counts[b] is now the end of bucket b; walk buckets in
        // order, tracking the start.
        var bucketStart = 0
        val grid = records.grid
        for (bucket in 0 until bucketCount) {
            val bucketEnd = counts[bucket]
            if (bucketEnd > bucketStart) {
                val firstPos = records.pos[records.order[bucketStart]]
                val dir = firstPos ushr 27
                val plane = (firstPos ushr 17) and 0x3FF
                val aSize = World.CHUNK
                var bMin = Int.MAX_VALUE
                var bMax = -1
                for (oi in bucketStart until bucketEnd) {
                    val pos = records.pos[records.order[oi]]
                    val a = (pos ushr 13) and 0xF
                    val b = (pos ushr 3) and 0x3FF
                    grid[b * aSize + a] = records.order[oi]
                    if (b < bMin) bMin = b
                    if (b > bMax) bMax = b
                }
                val bIsY = DIR_B_AXIS[dir] == 1
                for (b in bMin..bMax) {
                    var a = 0
                    while (a < aSize) {
                        val rec = grid[b * aSize + a]
                        if (rec < 0) {
                            a++
                            continue
                        }
                        val key = records.key[rec]
                        var w = 1
                        while (a + w < aSize) {
                            val n = grid[b * aSize + a + w]
                            if (n < 0 || records.key[n] != key) break
                            w++
                        }
                        val bandLimit = if (bIsY) {
                            min(bMax + 1, (b / BAND_HEIGHT + 1) * BAND_HEIGHT)
                        } else {
                            bMax + 1
                        }
                        var h = 1
                        grow@ while (b + h < bandLimit) {
                            for (da in 0 until w) {
                                val n = grid[(b + h) * aSize + a + da]
                                if (n < 0 || records.key[n] != key) {
                                    break@grow
                                }
                            }
                            h++
                        }
                        for (db in 0 until h) {
                            for (da in 0 until w) {
                                grid[(b + db) * aSize + a + da] = -1
                            }
                        }
                        emitRect(
                            out, dir, plane, a, b, w, h,
                            (key and 0xFF).toInt(),
                            Float.fromBits((key ushr 20).toInt())
                        )
                        a += w
                    }
                }
                // Reset the touched grid rows for the next bucket.
                grid.fill(-1, bMin * aSize, (bMax + 1) * aSize)
            }
            bucketStart = bucketEnd
        }
    }

    /**
     * Emit one merged rectangle (v1.29.0): [w] cells along the
     * direction's U axis, [h] along V, tile-local UV spanning
     * the rectangle so the shader tiles the one atlas tile.
     * Corner order and winding match [emitFace] exactly.
     */
    private fun emitRect(
        out: FloatList, dir: Int, plane: Int,
        a0: Int, b0: Int, w: Int, h: Int,
        tile: Int, shade: Float
    ) {
        val planeAxis = DIR_PLANE_AXIS[dir]
        val aAxis = DIR_A_AXIS[dir]
        val bAxis = DIR_B_AXIS[dir]
        val aSign = DIR_A_SIGN[dir]
        val bSign = DIR_B_SIGN[dir]
        val planeCoord = plane + DIR_PLANE_OFF[dir]
        out.ensure(FACE_FLOATS)
        val arr = out.arr
        var at = out.size
        for (i in ORDER) {
            val lu = if (i == 0 || i == 3) 0 else 1
            val lv = if (i < 2) 1 else 0
            val aCoord = if (aSign > 0) {
                a0 + lu * w
            } else {
                a0 + w - lu * w
            }
            val bCoord = if (bSign > 0) {
                b0 + lv * h
            } else {
                b0 + h - lv * h
            }
            var px = 0
            var py = 0
            var pz = 0
            when (planeAxis) {
                0 -> px = planeCoord
                1 -> py = planeCoord
                else -> pz = planeCoord
            }
            when (aAxis) {
                0 -> px = aCoord
                1 -> py = aCoord
                else -> pz = aCoord
            }
            when (bAxis) {
                0 -> px = bCoord
                1 -> py = bCoord
                else -> pz = bCoord
            }
            // Chunk-local (v1.81.0), see build().
            arr[at++] = px.toFloat()
            arr[at++] = py.toFloat()
            arr[at++] = pz.toFloat()
            arr[at++] = if (lu == 0) 0f else w - UV_EPS
            arr[at++] = if (lv == 0) 0f else h - UV_EPS
            arr[at++] = shade
            arr[at++] = tile.toFloat()
        }
        out.size = at
    }

    /**
     * Per-corner ambient occlusion for one cube face: a corner
     * darkens when the blocks beside the face plane crowd it.
     */
    private fun faceAo(
        get: (Int, Int, Int) -> Int, x: Int, y: Int, z: Int, dir: Int
    ): FloatArray {
        // Eight occluder reads (v1.64.0) instead of twelve:
        // see AO_TABLE. The bitmask keeps it allocation-free
        // on top of the worker scratch result (v1.28.0).
        val base = dir * 36
        var occ = 0
        for (i in 0 until 8) {
            val b = get(
                x + AO_TABLE[base + i * 3],
                y + AO_TABLE[base + i * 3 + 1],
                z + AO_TABLE[base + i * 3 + 2]
            )
            if (b != Blocks.AIR && !Blocks.isTransparent(b) &&
                !Blocks.isShape(b)
            ) {
                occ = occ or (1 shl i)
            }
        }
        val out = aoScratch.get()
        for (i in 0..3) {
            out[i] = aoFactor(
                occ shr AO_TABLE[base + 24 + i * 3] and 1 != 0,
                occ shr AO_TABLE[base + 24 + i * 3 + 1] and 1 != 0,
                occ shr AO_TABLE[base + 24 + i * 3 + 2] and 1 != 0
            )
        }
        return out
    }

    private fun emitFace(
        out: FloatList, x: Int, y: Int, z: Int, dir: Int, tile: Int,
        light: Float, block: Int = Blocks.AIR, topH: Float = 1f,
        ao: FloatArray? = null, cornerH: FloatArray? = null
    ) {
        val corners = FACES[dir]
        val baseShade = faceShade(dir, light, block)
        val glow = faceGlow(block)
        // Tile-local UV (v1.29.0): corner 0:(0,1) 1:(1,1)
        // 2:(1,0) 3:(0,0), far edge shaved by UV_EPS; the chunk
        // shader maps it into the atlas tile named by the last
        // float. Same sampled texels as the old atlas UVs.
        out.ensure(FACE_FLOATS)
        val arr = out.arr
        var at = out.size
        // No-AO shade is one value for all six vertices
        // (v1.62.0): baseShade * 1f + glow, once.
        val flatShade = baseShade + glow
        val tileF = tile.toFloat()
        for (i in ORDER) {
            val c = corners[i]
            arr[at++] = x + c[0]
            // Corner order (0,0) (1,0) (1,1) (0,1).
            val topYv: Float = if (c[1] > 0.5f) {
                if (cornerH != null) {
                    cornerH[
                        if (c[2] < 0.5f) {
                            c[0].toInt()
                        } else {
                            3 - c[0].toInt()
                        }
                    ]
                } else {
                    topH
                }
            } else {
                c[1]
            }
            arr[at++] = y + topYv
            arr[at++] = z + c[2]
            arr[at++] = if (i == 0 || i == 3) 0f else 1f - UV_EPS
            arr[at++] = if (i < 2) 1f - UV_EPS else 0f
            arr[at++] = if (ao != null) {
                baseShade * ao[i] + glow
            } else {
                flatShade
            }
            arr[at++] = tileF
        }
        out.size = at
    }

    /** Emit every face of a shape block's boxes (stairs/slab/fence/door). */
    private fun emitShape(
        out: FloatList, x: Int, y: Int, z: Int, block: Int, light: Float
    ) {
        // Per-face tile/shade once per block (v1.39.0): a
        // nine-box flower pot recomputed both 54 times. Output
        // order (box-major, face-minor) is unchanged.
        val glow = if (block == Blocks.TORCH ||
            block == Blocks.CAMPFIRE ||
            Building.isLantern(block) ||
            Blocks.isStarGate(block)
        ) {
            0.9f
        } else {
            0f
        }
        val tile0 = Textures.tileFor(block, 0)
        val tile1 = Textures.tileFor(block, 1)
        val tile2 = Textures.tileFor(block, 2)
        val tile3 = Textures.tileFor(block, 3)
        val tile4 = Textures.tileFor(block, 4)
        val tile5 = Textures.tileFor(block, 5)
        val shade0 = min(2f, SHADES[0] + light) + glow
        val shade1 = min(2f, SHADES[1] + light) + glow
        val shade2 = min(2f, SHADES[2] + light) + glow
        val shade3 = min(2f, SHADES[3] + light) + glow
        val shade4 = min(2f, SHADES[4] + light) + glow
        val shade5 = min(2f, SHADES[5] + light) + glow
        for (box in Blocks.shapeBoxes(block)) {
            // Box origin/size once per box (v1.62.0): the
            // same subtractions ran for every vertex of
            // every face. Same expressions, same
            // association, bit-identical.
            val boxOx = x + box[0]
            val boxOy = y + box[1]
            val boxOz = z + box[2]
            val boxW = box[3] - box[0]
            val boxH = box[4] - box[1]
            val boxD = box[5] - box[2]
            for (dir in 0..5) {
                val tile = when (dir) {
                    0 -> tile0
                    1 -> tile1
                    2 -> tile2
                    3 -> tile3
                    4 -> tile4
                    else -> tile5
                }
                val shade = when (dir) {
                    0 -> shade0
                    1 -> shade1
                    2 -> shade2
                    3 -> shade3
                    4 -> shade4
                    else -> shade5
                }
                val corners = FACES[dir]
                out.ensure(FACE_FLOATS)
                val arr = out.arr
                var at = out.size
                val tileF = tile.toFloat()
                for (i in ORDER) {
                    val c = corners[i]
                    arr[at++] = boxOx + c[0] * boxW
                    arr[at++] = boxOy + c[1] * boxH
                    arr[at++] = boxOz + c[2] * boxD
                    arr[at++] = if (i == 0 || i == 3) 0f else 1f - UV_EPS
                    arr[at++] = if (i < 2) 1f - UV_EPS else 0f
                    arr[at++] = shade
                    arr[at++] = tileF
                }
                out.size = at
            }
        }
    }
}
