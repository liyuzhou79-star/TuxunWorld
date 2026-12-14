package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

/**
 * v1.85.0 vertex-format core: 64-bit packed
 * vertices (8B) + u16 indices = 44 bytes per face
 * against 112, direct-buffer zero-copy upload,
 * one VBO/EBO/VAO per chunk with band index
 * offsets. Precision audit: shape-box x/z are
 * hundredths (not half blocks), so x/z quantize
 * at 1/64 (error <= 1/128), band-local y at 1/32
 * (error <= 1/64), shade at 1/64 steps over 0..4;
 * integer faces and greedy UV spans are exact.
 * Byte model only; never a device fps claim.
 */
class V185Test {

    private fun roundTrip(
        bandMinY: Float, px: Float, py: Float, pz: Float,
        u: Float, v: Float, shade: Float, tile: Float
    ): FloatArray {
        val words = IntArray(2)
        ChunkMesher.packVertex(
            words, 0, bandMinY, px, py, pz, u, v, shade, tile
        )
        val out = FloatArray(7)
        ChunkMesher.unpackVertex(
            words[0], words[1], bandMinY, out, 0
        )
        return out
    }

    @Test
    fun fieldRangesExhaustive() {
        // px/pz every 1/64 step 0..16 exact.
        for (q in 0..1024) {
            val out = roundTrip(
                128f, q / 64f, 128f, q / 64f,
                0f, 0f, 0f, 0f
            )
            assertEquals(q / 64f, out[0], 0f)
            assertEquals(q / 64f, out[2], 0f)
        }
        // Band-local py every 1/32 step 0..128 exact,
        // at two band bases including the top band.
        for (base in floatArrayOf(0f, 896f)) {
            for (q in 0..4096) {
                val out = roundTrip(
                    base, 0f, base + q / 32f, 0f,
                    0f, 0f, 0f, 0f
                )
                assertEquals(base + q / 32f, out[1], 0f)
            }
        }
        // UV spans: 0 and span-UV_EPS round-trip.
        for (span in 0..16) {
            val u = if (span == 0) 0f else span - ChunkMesher.UV_EPS
            assertEquals(
                u,
                roundTrip(0f, 0f, 0f, 0f, u, 0f, 0f, 0f)[3],
                0f
            )
        }
        for (span in 0..128) {
            val v = if (span == 0) 0f else span - ChunkMesher.UV_EPS
            assertEquals(
                v,
                roundTrip(0f, 0f, 0f, 0f, 0f, v, 0f, 0f)[4],
                0f
            )
        }
        // Shade every 1/64 step, tile every atlas slot.
        for (q in 0..255) {
            assertEquals(
                q / 64f,
                roundTrip(0f, 0f, 0f, 0f, 0f, 0f, q / 64f, 0f)[5],
                0f
            )
        }
        for (tile in 0 until Textures.COLS * Textures.ROWS) {
            assertEquals(
                tile.toFloat(),
                roundTrip(
                    0f, 0f, 0f, 0f, 0f, 0f, 0f, tile.toFloat()
                )[6],
                0f
            )
        }
        // Clamps: out-of-range inputs saturate, never
        // bleed into neighbouring fields.
        val hi = roundTrip(
            0f, 99f, 999f, 99f, 99f, 999f, 99f, 999f
        )
        assertEquals(16f, hi[0], 0f)
        assertEquals(128f, hi[1], 0f)
        assertEquals(16f, hi[2], 0f)
        assertEquals(16f - ChunkMesher.UV_EPS, hi[3], 0f)
        assertEquals(128f - ChunkMesher.UV_EPS, hi[4], 0f)
        assertEquals(255f / 64f, hi[5], 0f)
        assertEquals(255f, hi[6], 0f)
    }

    @Test
    fun combinedRandomWithinQuantization() {
        val rnd = Random(185)
        repeat(20000) {
            val base = (rnd.nextInt(0, 8) * 128).toFloat()
            val px = rnd.nextFloat() * 16f
            val py = base + rnd.nextFloat() * 128f
            val pz = rnd.nextFloat() * 16f
            val shade = rnd.nextFloat() * 3f
            val out = roundTrip(
                base, px, py, pz, 0f, 0f, shade, 7f
            )
            assertTrue(abs(out[0] - px) <= 1f / 128f + 1e-6f)
            assertTrue(abs(out[1] - py) <= 1f / 64f + 1e-6f)
            assertTrue(abs(out[2] - pz) <= 1f / 128f + 1e-6f)
            assertTrue(abs(out[5] - shade) <= 1f / 128f + 1e-6f)
            assertEquals(7f, out[6], 0f)
        }
        // Shape-box hundredths survive: fence post
        // 0.38/0.62 moves at most 1/128 block.
        val fence = roundTrip(
            0f, 0.38f, 0.62f, 0.44f, 0f, 0f, 1f, 3f
        )
        assertTrue(abs(fence[0] - 0.38f) <= 1f / 128f)
        assertTrue(abs(fence[2] - 0.44f) <= 1f / 128f)
    }

    private fun generatedBands(
        seed: Long, depth: Int, exaggerated: Boolean
    ): Pair<ChunkMesher.MeshData, List<ChunkMesher.BandData>> {
        val w = World(seed, depth, exaggerated)
        w.ensureChunk(3, 3)
        val snap = w.chunkFlatSnapshot(3, 3)!!
        val mesh = ChunkMesher.buildFlat(
            snap, ChunkMesher.EMPTY_TORCHES, false
        )
        val bands = ChunkMesher.partitionBands(
            mesh, ChunkMesher.surfaceMinY(snap)
        )
        return mesh to bands
    }

    @Test
    fun generatedChunkPackedMatchesFloatGolden() {
        for ((seed, depth, ex) in listOf(
            Triple(424242L, 11, false),
            Triple(777L, 13, true),
            Triple(987654321L, 10, false)
        )) {
            val (mesh, bands) = generatedBands(seed, depth, ex)
            // Float reference copies before packing
            // releases the band arrays.
            val refOpaque = bands.map { it.opaque.copyOf() }
            val refTrans = bands.map { it.trans.copyOf() }
            val plan = ChunkMesher.packBands(bands)
            assertNotNull("seed $seed must pack", plan)
            plan!!
            val faces = (mesh.opaque.size + mesh.trans.size) /
                ChunkMesher.FACE_FLOATS
            assertEquals(faces, bands.sumOf {
                it.opaqueFaces + it.transFaces
            })
            assertEquals(faces, plan.groups.sumOf { it.faces })
            // Byte account: 44 per face exactly.
            assertEquals(
                faces * ChunkMesher.PACKED_FACE_BYTES,
                plan.totalBytes
            )
            assertEquals(44, ChunkMesher.PACKED_FACE_BYTES)
            assertEquals(112, ChunkMesher.FLOAT_FACE_BYTES)
            val out = FloatArray(7)
            for (bi in bands.indices) {
                val band = bands[bi]
                assertTrue(band.packed)
                assertEquals(0, band.opaque.size)
                assertEquals(0, band.trans.size)
                for ((ref, buf) in listOf(
                    refOpaque[bi] to band.packedOpaque,
                    refTrans[bi] to band.packedTrans
                )) {
                    if (ref.isEmpty()) {
                        assertNull(buf)
                        continue
                    }
                    assertNotNull(buf)
                    val words = buf!!.duplicate()
                        .order(java.nio.ByteOrder.nativeOrder())
                        .asIntBuffer()
                    assertEquals(
                        ref.size / ChunkMesher.VERTEX_FLOATS * 2,
                        words.remaining()
                    )
                    var at = 0
                    var wi = 0
                    while (at < ref.size) {
                        ChunkMesher.unpackVertex(
                            words.get(wi), words.get(wi + 1),
                            band.minY, out, 0
                        )
                        assertTrue(
                            abs(out[0] - ref[at]) <=
                                1f / 128f + 1e-6f
                        )
                        assertTrue(
                            abs(out[1] - ref[at + 1]) <=
                                1f / 64f + 1e-6f
                        )
                        assertTrue(
                            abs(out[2] - ref[at + 2]) <=
                                1f / 128f + 1e-6f
                        )
                        assertEquals(ref[at + 3], out[3], 0f)
                        assertEquals(ref[at + 4], out[4], 0f)
                        assertTrue(
                            abs(out[5] - ref[at + 5]) <=
                                1f / 128f + 1e-6f
                        )
                        assertEquals(ref[at + 6], out[6], 0f)
                        at += ChunkMesher.VERTEX_FLOATS
                        wi += 2
                    }
                }
            }
            // Index buffers: u16, quad pattern with
            // baked segment bases, offsets in range.
            for (group in plan.groups) {
                val shorts = group.indexData.duplicate()
                    .order(java.nio.ByteOrder.nativeOrder())
                    .asShortBuffer()
                assertEquals(group.faces * 6, shorts.remaining())
                var maxIndex = 0
                for (i in 0 until shorts.remaining()) {
                    val v = shorts.get(i).toInt() and 0xFFFF
                    if (v > maxIndex) maxIndex = v
                }
                assertTrue(maxIndex < 65536)
                assertEquals(
                    group.faces * 4 *
                        ChunkMesher.PACKED_VERTEX_BYTES,
                    group.vertexBytes
                )
            }
        }
    }

    private fun syntheticBand(
        minY: Float, opaqueFaces: Int, transFaces: Int
    ): ChunkMesher.BandData {
        fun data(faces: Int): FloatArray {
            val out = FloatArray(
                faces * ChunkMesher.INDEXED_FACE_FLOATS
            )
            for (f in 0 until faces) {
                for (v in 0..3) {
                    val at = f * ChunkMesher.INDEXED_FACE_FLOATS +
                        v * ChunkMesher.VERTEX_FLOATS
                    out[at] = (v % 2).toFloat()
                    out[at + 1] = minY + (v / 2).toFloat()
                    out[at + 2] = 1f
                    out[at + 3] =
                        if (v % 2 == 0) 0f
                        else 1f - ChunkMesher.UV_EPS
                    out[at + 4] =
                        if (v < 2) 1f - ChunkMesher.UV_EPS
                        else 0f
                    out[at + 5] = 1f
                    out[at + 6] = 5f
                }
            }
            return out
        }
        return ChunkMesher.BandData(
            minY, minY + 128f, data(opaqueFaces),
            data(transFaces)
        )
    }

    @Test
    fun groupSplitAndIndexOffsets() {
        // Three bands of 10000 faces: two groups,
        // no group over the u16 vertex ceiling.
        val bands = listOf(
            syntheticBand(0f, 7000, 1000),
            syntheticBand(128f, 8000, 0),
            syntheticBand(256f, 5000, 5000)
        )
        val plan = ChunkMesher.packBands(bands)
        assertNotNull(plan)
        plan!!
        assertEquals(2, plan.groups.size)
        assertEquals(26000, plan.groups.sumOf { it.faces })
        for (group in plan.groups) {
            assertTrue(group.faces <= 16384)
        }
        // First band starts at index offset 0; the
        // second band continues the same group; the
        // third opens group 1 at offset 0.
        assertEquals(0, bands[0].group)
        assertEquals(0, bands[0].opaqueIndexOffset)
        assertEquals(7000 * 12, bands[0].transIndexOffset)
        assertEquals(0, bands[1].group)
        assertEquals(8000 * 12, bands[1].opaqueIndexOffset)
        assertEquals(1, bands[2].group)
        assertEquals(0, bands[2].opaqueIndexOffset)
        // Baked bases: band 1 first index is vertex
        // 32000 (8000 faces before it in group 0).
        val shorts = plan.groups[0].indexData.duplicate()
            .order(java.nio.ByteOrder.nativeOrder())
            .asShortBuffer()
        val at = bands[1].opaqueIndexOffset / 2
        assertEquals(32000, shorts.get(at).toInt() and 0xFFFF)
        assertEquals(
            32001, shorts.get(at + 1).toInt() and 0xFFFF
        )
        assertEquals(
            32002, shorts.get(at + 2).toInt() and 0xFFFF
        )
        assertEquals(
            32003, shorts.get(at + 5).toInt() and 0xFFFF
        )
        // Single chunk under the ceiling: one group.
        val one = ChunkMesher.packBands(
            listOf(syntheticBand(0f, 100, 50))
        )
        assertEquals(1, one!!.groups.size)
        assertEquals(150 * 44, one.totalBytes)
    }

    @Test
    fun oversizeBandAndSwitchFallBack() {
        // One band pass over 16384 faces: whole chunk
        // stays float, arrays untouched.
        val big = listOf(
            syntheticBand(0f, 16385, 0),
            syntheticBand(128f, 10, 0)
        )
        assertNull(ChunkMesher.packBands(big))
        assertFalse(big[0].packed)
        assertEquals(
            16385 * ChunkMesher.INDEXED_FACE_FLOATS,
            big[0].opaque.size
        )
        // Exactly at the ceiling packs.
        val edge = listOf(syntheticBand(0f, 16384, 0))
        assertNotNull(ChunkMesher.packBands(edge))
        // Global switch off: float path whole.
        ChunkMesher.PACKED_VERTICES = false
        try {
            val bands = listOf(syntheticBand(0f, 10, 5))
            assertNull(ChunkMesher.packBands(bands))
            assertFalse(bands[0].packed)
            assertTrue(bands[0].opaque.isNotEmpty())
        } finally {
            ChunkMesher.PACKED_VERTICES = true
        }
        // Empty bands: no plan, nothing to upload.
        assertNull(ChunkMesher.packBands(emptyList()))
    }

    @Test
    fun crashGuardsBoundGrowth() {
        // Heap guard: only above 92%.
        assertFalse(ChunkPipeline.heapGuardBlocks(0.85f))
        assertFalse(ChunkPipeline.heapGuardBlocks(0.92f))
        assertTrue(ChunkPipeline.heapGuardBlocks(0.93f))
        // GPU guard: non-urgent waits over the cap,
        // urgent edit remesh always proceeds, target
        // radius itself is never touched.
        val cap = ChunkPipeline.GPU_MESH_CAP_BYTES
        assertFalse(ChunkPipeline.gpuGuardBlocks(cap, false))
        assertTrue(ChunkPipeline.gpuGuardBlocks(cap + 1, false))
        assertFalse(ChunkPipeline.gpuGuardBlocks(cap + 1, true))
        // Resident model: radius 32 full circle at
        // the depth-128 local face count exceeds the
        // cap (guard is reachable, not decoration),
        // radius 16 stays well under it.
        val facesPerChunk = 6669L
        val r32 = 3217L * facesPerChunk * 44L
        val r16 = 841L * facesPerChunk * 44L
        assertTrue(r32 > cap)
        assertTrue(r16 < cap)
    }

    @Test
    fun rendererWiringGuard() {
        val root = listOf(
            File("app/src/main/java/com/tuxunworld/android"),
            File(
                "repo/app/src/main/java/com/tuxunworld/android"
            )
        ).firstOrNull { it.isDirectory }
        if (root == null) return
        val renderer = File(root, "Renderer.kt").readText()
        for (needle in listOf(
            "VERT_CHUNK_PACKED", "glVertexAttribIPointer",
            "GL_UNSIGNED_SHORT", "uploadPackedSlice",
            "packBands(bands)", "uBandBaseY",
            "cntPackedFallback", "gpuMeshBytes",
            "cntGuardHits"
        )) {
            assertTrue("Renderer missing $needle", needle in renderer)
        }
        val diag = File(root, "DiagLog.kt").readText()
        for (needle in listOf(
            "faceBytes=", "packedPath=", "vaoBinds=",
            "meshAllocMB=", "packedFallback=",
            "gpuMeshMB=", "guardHits=", "packedOom=",
            "directMeshMB="
        )) {
            assertTrue("DiagLog missing $needle", needle in diag)
        }
    }
}
