package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * v1.16.0: native meshing equivalence, frame-rate budget, dig flash
 * fix contracts, 32-chunk view distance, slider gesture rule.
 * Golden numbers come from tools/native_mesher_test.cpp (same
 * fixture); the C++ core must produce identical counts/checksums.
 */
class V116Test {

    private fun setBlock(
        flat: ShortArray, lx: Int, y: Int, lz: Int, b: Int
    ) {
        flat[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)] = b.toShort()
    }

    private fun goldenFlat(): ShortArray {
        val flat = ShortArray(18 * 6 * 18)
        for (z in 0 until 16) {
            for (x in 0 until 16) {
                setBlock(flat, x, 0, z, Blocks.STONE)
                setBlock(
                    flat, x, 1, z,
                    if ((x + z) % 3 == 0) Blocks.DIRT else Blocks.GRASS
                )
            }
            setBlock(flat, -1, 1, z, Blocks.STONE)
            setBlock(flat, z, 1, -1, Blocks.DIRT)
        }
        for (z in 0 until 16) {
            for (x in 0 until 4) setBlock(flat, x, 2, z, Blocks.WATER)
        }
        for (z in 0 until 4) {
            for (x in 4 until 6) setBlock(flat, x, 2, z, Blocks.GLASS)
        }
        setBlock(flat, 8, 2, 8, Blocks.LEAVES_DARK)
        setBlock(flat, 9, 2, 8, Blocks.LEAVES_LIGHT)
        setBlock(flat, 10, 2, 10, Blocks.STAIRS)
        setBlock(flat, 11, 2, 11, Blocks.TORCH)
        setBlock(flat, 8, 3, 8, Blocks.LOG)
        return flat
    }

    private fun checksum(v: FloatArray): Double {
        var sum = 0.0
        var i = 0
        while (i + 6 < v.size) {
            sum += v[i] + v[i + 1] * 3.0 + v[i + 2] * 7.0 +
                v[i + 5] * 11.0
            i += 7
        }
        return sum
    }

    @Test
    fun goldenFixtureMatchesNativeCore() {
        // Golden fixture is the AO-off mesh (v1.24.0 lighting).
        ChunkMesher.aoStrength = 0f
        val snapshot = FlatChunkSnapshot(0, 0, 3, goldenFlat())
        val torches = floatArrayOf(11.5f, 2.5f, 11.5f, 1f)
        val mesh = ChunkMesher.buildFlat(snapshot, torches, false)
        // Same numbers as tools/native_mesher_test.cpp GOLDEN
        // line (v1.29.0 greedy merging: 414 opaque faces where
        // the unmerged mesh had 642; trans faces unchanged).
        assertEquals(17388, mesh.opaque.size)
        assertEquals(5208, mesh.trans.size)
        val sum = checksum(mesh.opaque) + checksum(mesh.trans)
        assertTrue(
            "checksum $sum",
            abs(sum - 287135.4026) < 1.0
        )
    }

    @Test
    fun bigFixtureMatchesNativeAndBenchmarks() {
        ChunkMesher.aoStrength = 0f
        val topY = 63
        val flat = ShortArray(18 * (topY + 3) * 18)
        for (z in 0 until 16) {
            for (x in 0 until 16) {
                val h = 20 + ((x * 7 + z * 13) % 17)
                for (y in 0 until h - 2) {
                    setBlock(flat, x, y, z, Blocks.STONE)
                }
                setBlock(flat, x, h - 2, z, Blocks.DIRT)
                setBlock(flat, x, h - 1, z, Blocks.DIRT)
                setBlock(flat, x, h, z, Blocks.GRASS)
                if (h < 24) setBlock(flat, x, 24, z, Blocks.WATER)
                if ((x + z) % 11 == 0) {
                    setBlock(flat, x, h + 1, z, Blocks.LEAVES_DARK)
                }
                if ((x * z) % 37 == 0 && x > 0 && z > 0) {
                    setBlock(flat, x, h + 1, z, Blocks.STAIRS)
                }
            }
        }
        val snapshot = FlatChunkSnapshot(2, -3, topY, flat)
        val torches = floatArrayOf(4.5f, 30.5f, 4.5f, 1f, 12.5f, 30.5f, 12.5f, 1f)
        val mesh = ChunkMesher.buildFlat(snapshot, torches, false)
        // v1.29.0 merged: 2072 opaque faces (was 5834).
        // v1.81.0: 128-block bands let greedy rectangles
        // merge taller (1920 faces) and vertices are
        // chunk-local, so the checksum is the local-
        // coordinate sum. Same numbers as the native
        // BIG line; both cores must agree.
        assertEquals(80640, mesh.opaque.size)
        assertEquals(5040, mesh.trans.size)
        val sum = checksum(mesh.opaque) + checksum(mesh.trans)
        assertTrue("checksum $sum", abs(sum - 1972908.4648) < 2.0)
        // Kotlin-side benchmark, printed for the CI log next to the
        // native MESH_BENCH_NATIVE_MS line. Self-test environment
        // only; never a device frame-rate claim.
        val iterations = 50
        val start = System.nanoTime()
        repeat(iterations) {
            ChunkMesher.buildFlat(snapshot, torches, false)
        }
        val ms = (System.nanoTime() - start) / 1e6 / iterations
        println("MESH_BENCH_KOTLIN_MS=$ms per chunk ($iterations iterations)")
    }

    @Test
    fun nativeTablesAreConsistent() {
        val tables = ChunkMesher.buildNativeTables()
        // v1.47.0: tables cover every id 0..MAX_ID.
        val ids = Blocks.MAX_ID + 1
        assertEquals(ids * 6, tables.tiles.size)
        assertEquals(ids, tables.flags.size)
        assertEquals(ids + 1, tables.shapeOffsets.size)
        assertEquals(0, tables.shapeOffsets[0])
        for (i in 0 until ids) {
            assertTrue(
                tables.shapeOffsets[i + 1] >= tables.shapeOffsets[i]
            )
        }
        assertEquals(
            tables.shapeOffsets[ids] * 6, tables.shapeBoxes.size
        )
        assertEquals(
            Textures.COLS * Textures.ROWS * 4, tables.uv.size
        )
        for (tile in tables.tiles) {
            assertTrue(tile in 0 until Textures.COLS * Textures.ROWS)
        }
    }

    @Test
    fun flatSnapshotMatchesOldSnapshot() {
        val w = World(4242L, generatorVersion = 5)
        w.ensureChunk(0, 0)
        w.ensureChunk(1, 0)
        w.ensureChunk(-1, 0)
        w.ensureChunk(0, 1)
        w.ensureChunk(0, -1)
        w.set(0, 40, 0, Blocks.STONE)
        w.set(15, 41, 15, Blocks.GLASS)
        val flat = w.chunkFlatSnapshot(0, 0)!!
        val old = w.chunkSnapshot(0, 0)!!.exportFlat()
        assertEquals(old.size, flat.blocks.size)
        assertTrue(old.contentEquals(flat.blocks))
        assertEquals(Blocks.STONE, flat.getLocal(0, 40, 0))
        assertEquals(Blocks.AIR, flat.getLocal(0, 500, 0))
    }

    @Test
    fun budgetSliceNeverLocksFrameRate() {
        // Even at 35 fps against a 144 cap the slice stays positive
        // and work keeps flowing; the next frame re-judges.
        val min = ChunkPipeline.budgetFor(35f, 144)
        assertEquals(ChunkPipeline.BUDGET_MIN, min)
        assertTrue(min.sliceMs > 0f)
        assertTrue(min.submits >= 6)
        assertTrue(min.uploads >= 2)
        val full = ChunkPipeline.budgetFor(140f, 144)
        assertTrue(full.sliceMs > min.sliceMs)
        assertTrue(full.submits > min.submits)
    }

    @Test
    fun viewDistanceReaches32WithSyncedFog() {
        assertEquals(32, ChunkPipeline.MAX_VIEW_CHUNKS)
        assertEquals(4, ChunkPipeline.DEFAULT_VIEW_CHUNKS)
        assertEquals(8, ChunkPipeline.fullDetailRadius(32))
        assertEquals(4, ChunkPipeline.fullDetailRadius(4))
        assertTrue(
            ChunkPipeline.fogEnd(32) > ChunkPipeline.fogEnd(4)
        )
        assertTrue(
            ChunkPipeline.fogStart(32) < ChunkPipeline.fogEnd(32)
        )
        assertTrue(ChunkPipeline.farPlane(32) >= 32 * 16f)
        assertTrue(ChunkPipeline.farPlane(4) >= 220f)
    }

    @Test
    fun farTerrainBuildsHeightfield() {
        val w = World(777L, generatorVersion = 5)
        val far = FarTerrain.build(w, 12, -9)
        assertEquals(8 * 8 * 24, far.vertices.size) // indexed quads v1.28.0
        assertTrue(far.minY <= far.maxY)
        assertTrue(far.vertices.all { it.isFinite() })
        // Material geography over a wide scan: water below sea
        // level, snow on high ground, and sand never on high
        // non-desert ground (plateaus stay clean).
        var sawWater = false
        var sawSnow = false
        for (z in -800..800 step 16) {
            for (x in -800..800 step 16) {
                val est = w.surfaceEstimate(x, z)
                if (est[1] == Blocks.WATER.toInt()) {
                    sawWater = true
                    assertTrue(est[0] < World.SEA)
                }
                if (est[1] == Blocks.SNOW.toInt()) sawSnow = true
                if (est[1] == Blocks.SAND.toInt() &&
                    est[0] > World.SEA + 4
                ) {
                    assertEquals(
                        Survival.Biome.DESERT, w.biomeAt(x, z)
                    )
                }
            }
        }
        assertTrue(sawWater)
        assertTrue(sawSnow)
    }

    @Test
    fun frustumCullsBehindAndBeside() {
        val identity = FloatArray(16)
        identity[0] = 1f; identity[5] = 1f
        identity[10] = 1f; identity[15] = 1f
        val planes = FloatArray(24)
        Perf.frustumPlanes(identity, planes)
        assertTrue(
            Perf.aabbVisible(planes, -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f)
        )
        assertFalse(
            Perf.aabbVisible(planes, 5f, -0.5f, -0.5f, 6f, 0.5f, 0.5f)
        )
        assertFalse(
            Perf.aabbVisible(planes, -0.5f, 5f, -0.5f, 0.5f, 6f, 0.5f)
        )
        assertFalse(
            Perf.aabbVisible(planes, -0.5f, -0.5f, 5f, 0.5f, 0.5f, 6f)
        )
    }

    @Test
    fun sliderGestureRule() {
        assertEquals(
            GestureLogic.Intent.UNDECIDED,
            GestureLogic.decide(2f, 2f, 10f)
        )
        assertEquals(
            GestureLogic.Intent.SLIDER,
            GestureLogic.decide(40f, 5f, 10f)
        )
        assertEquals(
            GestureLogic.Intent.SCROLL,
            GestureLogic.decide(5f, 40f, 10f)
        )
        // Diagonal: scroll wins unless horizontal beats 1.4x.
        assertEquals(
            GestureLogic.Intent.SCROLL,
            GestureLogic.decide(20f, 20f, 10f)
        )
        assertEquals(
            GestureLogic.Intent.SLIDER,
            GestureLogic.decide(-40f, 5f, 10f)
        )
    }

    @Test
    fun digCracksGrowWithProgressOnly() {
        assertEquals(0, DigCracks.segmentCount(0f))
        assertTrue(DigCracks.segmentCount(0.3f) >= 3)
        assertTrue(
            DigCracks.segmentCount(0.9f) >
                DigCracks.segmentCount(0.3f)
        )
        for (i in 0 until DigCracks.segmentCount(1f)) {
            val seg = DigCracks.segment(i)
            assertTrue(seg.all { it in 0f..1f })
        }
    }
}
