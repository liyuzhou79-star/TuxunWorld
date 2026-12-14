package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * v1.81.0 frame-rate/stability round: worker scaling,
 * mesh-upload backpressure, 128-block draw bands,
 * chunk-local vertices, and the far-coordinate chain
 * (origin distance, terrain, saves, LAN, map) at
 * +/-10,000,000 blocks in all four quadrants.
 * Host counts only; never a device fps claim.
 */
class V181Test {

    @Test
    fun workerCountScalesWithCores() {
        assertEquals(2, ChunkPipeline.workerCount(1))
        assertEquals(2, ChunkPipeline.workerCount(4))
        assertEquals(3, ChunkPipeline.workerCount(6))
        assertEquals(4, ChunkPipeline.workerCount(7))
        assertEquals(4, ChunkPipeline.workerCount(8))
        assertEquals(4, ChunkPipeline.workerCount(16))
    }

    @Test
    fun meshBackpressurePausesNonUrgentOnly() {
        assertEquals(16, ChunkPipeline.pendingMeshCap(8))
        assertEquals(24, ChunkPipeline.pendingMeshCap(16))
        assertEquals(32, ChunkPipeline.pendingMeshCap(32))
        // Below cap: submit. At cap: pause (missing scan
        // revisits later, target radius never shrinks).
        assertTrue(ChunkPipeline.canSubmitMesh(10, 5, false, 8))
        assertFalse(ChunkPipeline.canSubmitMesh(11, 5, false, 8))
        assertFalse(ChunkPipeline.canSubmitMesh(32, 0, false, 32))
        assertTrue(ChunkPipeline.canSubmitMesh(31, 0, false, 32))
        // Urgent edit remesh always bypasses.
        assertTrue(ChunkPipeline.canSubmitMesh(999, 999, true, 8))
        // Render-distance promise untouched by pressure.
        assertEquals(
            32, DetailScale.targetRadius(32, 32, 1000f, 1f, true)
        )
    }

    @Test
    fun chunkOriginUniformPreciseAt10M() {
        // Render origin near player at +/-10M, chunk a few
        // hundred blocks away: uniform stays small/exact.
        for (sx in listOf(1, -1)) for (sz in listOf(1, -1)) {
            val ox = sx * 10_000_000.5
            val oz = sz * 10_000_000.25
            val cx = sx * 625_000 + 3
            val cz = sz * 625_000 - 2
            val ux = ChunkPipeline.chunkOriginUniform(ox, cx)
            val uz = ChunkPipeline.chunkOriginUniform(oz, cz)
            assertTrue(abs(ux) < 1000f)
            assertTrue(abs(uz) < 1000f)
            // Local vertex 8.5 reconstructs world position:
            // (local - uOrigin) + renderOrigin == chunk+8.5
            val wx = (8.5f - ux).toDouble() + ox
            val wz = (8.5f - uz).toDouble() + oz
            assertTrue(abs(wx - (cx * 16.0 + 8.5)) < 0.001)
            assertTrue(abs(wz - (cz * 16.0 + 8.5)) < 0.001)
        }
    }

    private fun flatWithStoneAndTorch(): ShortArray {
        val flat = ShortArray(18 * 8 * 18)
        fun set(lx: Int, y: Int, lz: Int, b: Int) {
            flat[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)] =
                b.toShort()
        }
        for (z in 0 until 16) for (x in 0 until 16) {
            set(x, 0, z, Blocks.STONE)
            set(x, 1, z, Blocks.GRASS)
        }
        set(8, 2, 8, Blocks.TORCH)
        set(10, 2, 10, Blocks.STAIRS)
        return flat
    }

    @Test
    fun mesherVerticesAreChunkLocalAt10M() {
        ChunkMesher.aoStrength = 0f
        for (sx in listOf(1, -1)) for (sz in listOf(1, -1)) {
            val cx = sx * 625_000
            val cz = sz * 625_000
            val mesh = ChunkMesher.buildFlat(
                FlatChunkSnapshot(cx, cz, 5, flatWithStoneAndTorch()),
                FloatArray(0), false
            )
            assertTrue(mesh.opaque.isNotEmpty())
            var sawHalf = false
            for (arr in listOf(mesh.opaque, mesh.trans)) {
                var i = 0
                while (i + 2 < arr.size) {
                    val x = arr[i]
                    val z = arr[i + 2]
                    // Local 0..16 (shape geometry may inset,
                    // never reach world magnitude).
                    assertTrue("x=$x", x in -1f..17f)
                    assertTrue("z=$z", z in -1f..17f)
                    if (abs(x % 1f) == 0.5f || abs(z % 1f) == 0.5f) {
                        sawHalf = true
                    }
                    i += ChunkMesher.VERTEX_FLOATS
                }
            }
            // Half-block shape offsets survive at 10M
            // (absolute Float emission would snap them).
            assertTrue("half offset lost sx=$sx sz=$sz", sawHalf)
            // Same local mesh as at origin.
            val home = ChunkMesher.buildFlat(
                FlatChunkSnapshot(0, 0, 5, flatWithStoneAndTorch()),
                FloatArray(0), false
            )
            assertTrue(mesh.opaque.contentEquals(home.opaque))
            assertTrue(mesh.trans.contentEquals(home.trans))
        }
    }

    @Test
    fun bandHeight128ConservesFaces() {
        assertEquals(128, ChunkMesher.BAND_HEIGHT)
        ChunkMesher.aoStrength = 0f
        // Tall column stack spanning 300 blocks.
        val topY = 300
        val flat = ShortArray(18 * (topY + 3) * 18)
        fun set(lx: Int, y: Int, lz: Int, b: Int) {
            flat[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)] =
                b.toShort()
        }
        for (z in 0 until 16) for (x in 0 until 16) {
            for (y in 0 until 290) set(x, y, z, Blocks.STONE)
            set(x, 290, z, Blocks.GRASS)
        }
        val mesh = ChunkMesher.buildFlat(
            FlatChunkSnapshot(625_000, -625_000, topY, flat),
            FloatArray(0), false
        )
        val bands = ChunkMesher.partitionBands(mesh)
        // 128-bands: at most 3 for a 0..291 column
        // (32-bands would give up to 10).
        assertTrue("bands=${bands.size}", bands.size in 1..3)
        val bandFloats = bands.sumOf { it.opaque.size }
        val meshFaces = mesh.opaque.size / ChunkMesher.FACE_FLOATS
        assertEquals(
            meshFaces * ChunkMesher.INDEXED_FACE_FLOATS, bandFloats
        )
    }

    @Test
    fun farTerrainVerticesLocalAt10M() {
        val w = World(12345L, generatorVersion = 13)
        for (sx in listOf(1, -1)) for (sz in listOf(1, -1)) {
            val far = FarTerrain.build(
                w, sx * 625_000, sz * 625_000, 2
            )
            assertTrue(far.vertices.isNotEmpty())
            var i = 0
            while (i + 2 < far.vertices.size) {
                assertTrue(far.vertices[i] in 0f..16f)
                assertTrue(far.vertices[i + 2] in 0f..16f)
                assertTrue(far.vertices[i + 1].isFinite())
                i += 6
            }
        }
    }

    @Test
    fun originDistNoOverflowAt10M() {
        // Near origin: identical to the old Int formula.
        for ((x, z) in listOf(0 to 0, 3 to 4, -30 to 40, 1000 to -7)) {
            assertEquals(
                sqrt((x * x + z * z).toFloat()),
                World(1L).originDist(x, z), 0f
            )
        }
        // Past Int-overflow (~46341) and at 10M quadrants:
        // finite, never NaN, right magnitude.
        for (sx in listOf(1, -1)) for (sz in listOf(1, -1)) {
            val d = World(1L).originDist(sx * 10_000_000, sz * 10_000_000)
            assertTrue(d.isFinite())
            assertTrue(abs(d - 14_142_135.6f) < 4f)
            val d2 = World(1L).originDist(sx * 100_000, sz * 100_000)
            assertTrue(d2.isFinite() && d2 > 141_000f)
        }
    }

    @Test
    fun terrainFiniteAt10MQuadrants() {
        for (gen in listOf(1, 2, 13)) {
            val w = World(
                777L, generatorVersion = gen,
                exaggerated = gen == 2
            )
            for (sx in listOf(1, -1)) for (sz in listOf(1, -1)) {
                for (off in listOf(0, 5, 37, 160)) {
                    val h = w.terrainHeight(
                        sx * 10_000_000 + off,
                        sz * 10_000_000 - off
                    )
                    assertTrue(
                        "gen=$gen h=$h", h in -64..1024
                    )
                }
            }
        }
    }

    @Test
    fun saveDoublePositionRoundTrip() {
        val meta = SaveMeta()
        meta.px = 10_000_000f
        meta.pz = -10_000_000f
        meta.pxD = 10_000_000.375
        meta.pzD = -9_999_999.625
        meta.mainXD = -10_000_000.5
        meta.mainZD = 10_000_000.125
        val back = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(10_000_000.375, back.pxD, 0.0)
        assertEquals(-9_999_999.625, back.pzD, 0.0)
        assertEquals(-10_000_000.5, back.mainXD, 0.0)
        assertEquals(10_000_000.125, back.mainZD, 0.0)
        // Old save without Double keys: NaN -> Float fallback.
        val old = SaveStore.decodeMeta(
            "name=old\npx=10000000.0\npz=-10000000.0\n"
        )
        assertTrue(old.pxD.isNaN() && old.pzD.isNaN())
        assertEquals(10_000_000f, old.px, 0f)
        // Corrupt Double: NaN, never a stranded player.
        val bad = SaveStore.decodeMeta(
            "pxD=NaN\npzD=Infinity\nmainXD=999999999\n"
        )
        assertTrue(bad.pxD.isNaN() && bad.pzD.isNaN())
        assertTrue(abs(bad.mainXD) <= 2e7)
        // NaN fields are omitted on encode (old readers
        // see exactly the old file shape).
        val plain = SaveStore.encodeMeta(SaveMeta())
        assertFalse(plain.contains("pxD="))
    }

    @Test
    fun lanDoubleTailCompatible() {
        val pos = LanProtocol.Msg.Pos(
            2, 0, 10_000_000f, 70f, -10_000_000f, 1f,
            10_000_000.375, -9_999_999.625
        )
        val line = LanProtocol.encode(pos)
        val back = LanProtocol.decode(line)
            as LanProtocol.Msg.Pos
        assertEquals(10_000_000.375, back.xD, 0.0)
        assertEquals(-9_999_999.625, back.zD, 0.0)
        // Old-format line (no tail): decodes, NaN fallback.
        val old = LanProtocol.decode(
            "TW1 POS 2 0 10000000.0 70.0 -10000000.0 1.0"
        ) as LanProtocol.Msg.Pos
        assertTrue(old.xD.isNaN() && old.zD.isNaN())
        assertEquals(10_000_000f, old.x, 0f)
        // WorldMsg tail after depth; old line still works.
        val world = LanProtocol.Msg.WorldMsg(
            42L, 13, false, 0,
            10_000_000f, 70f, 10_000_000f, "", "",
            pxD = 10_000_000.5, pzD = -10_000_000.25
        )
        val wback = LanProtocol.decode(LanProtocol.encode(world))
            as LanProtocol.Msg.WorldMsg
        assertEquals(10_000_000.5, wback.pxD, 0.0)
        assertEquals(-10_000_000.25, wback.pzD, 0.0)
        val wold = LanProtocol.decode(
            "TW1 WORLD 42 13 0 0 100.0 70.0 100.0 - - 0.3 128"
        ) as? LanProtocol.Msg.WorldMsg
        if (wold != null) {
            assertTrue(wold.pxD.isNaN())
        }
        // RemotePlayer Double backing + Float views.
        val rp = RemotePlayer(2, "p")
        rp.xD = 10_000_000.375
        rp.xD += 0.001
        assertTrue(abs(rp.xD - 10_000_000.376) < 1e-9)
        rp.x = 5f
        assertEquals(5.0, rp.xD, 0.0)
    }

    @Test
    fun mapZoomDoubleAnchorAt10M() {
        val c = MapZoom.anchoredCenter(
            10_000_000.375, -10_000_000.625,
            0.5f, 1.0f, 600f, 400f, 1000f, 800f
        )
        // Focus world point stays under focus exactly.
        val worldX = 10_000_000.375 + (600f - 500f) / 0.5f
        val worldZ = -10_000_000.625 + (400f - 400f) / 0.5f
        assertEquals(worldX - (600f - 500f) / 1.0f, c[0], 1e-9)
        assertEquals(worldZ, c[1], 1e-9)
        // Sub-block centre preserved (Float would snap).
        val same = MapZoom.anchoredCenter(
            10_000_000.375, -10_000_000.625,
            1f, 1f, 500f, 400f, 1000f, 800f
        )
        assertEquals(10_000_000.375, same[0], 0.0)
        assertEquals(-10_000_000.625, same[1], 0.0)
    }

    @Test
    fun neighbourRemeshCoalescingWindow() {
        // Near neighbours remesh at once; farther ones
        // wait out the window so a burst of installs
        // around a chunk costs one remesh, not four
        // (v1.80 log duplicate meshUpload).
        assertEquals(0L, ChunkPipeline.neighbourRemeshDue(1000L, 0))
        assertEquals(0L, ChunkPipeline.neighbourRemeshDue(1000L, 2))
        assertEquals(
            1000L + ChunkPipeline.NEIGHBOUR_REMESH_DELAY_MS,
            ChunkPipeline.neighbourRemeshDue(1000L, 3)
        )
        assertEquals(
            1000L + ChunkPipeline.NEIGHBOUR_REMESH_DELAY_MS,
            ChunkPipeline.neighbourRemeshDue(1000L, 26)
        )
        // Model: 4 neighbour installs inside one window
        // -> 1 due entry (map put), not 4 remeshes.
        val due = HashMap<Long, Long>()
        var coalesced = 0
        for (t in listOf(0L, 100L, 200L, 300L)) {
            if (due.put(
                    42L,
                    ChunkPipeline.neighbourRemeshDue(t, 10)
                ) != null
            ) {
                coalesced++
            }
        }
        assertEquals(1, due.size)
        assertEquals(3, coalesced)
    }

    @Test
    fun uploadSlicingHardCap() {
        // A 1M-float mesh at the radius-26 low budget
        // (128k x2) spans 4 frames, never one spike;
        // every slice respects the remaining cap.
        val perFrame = ChunkPipeline.budgetForRadius(
            20f, 144, 26
        ).uploadFloats
        assertTrue(perFrame in 1..256_000)
        assertEquals(
            4, ChunkPipeline.uploadFramesNeeded(1_000_000, 256_000)
        )
        var remaining = 1_000_000
        var frames = 0
        while (remaining > 0) {
            val slice = ChunkPipeline.uploadSlice(
                remaining, perFrame
            )
            assertTrue(slice in 1..perFrame)
            remaining -= slice
            frames++
        }
        assertEquals(
            ChunkPipeline.uploadFramesNeeded(1_000_000, perFrame),
            frames
        )
        assertEquals(0, ChunkPipeline.uploadSlice(100, 0))
        assertEquals(0, ChunkPipeline.uploadFramesNeeded(0, 100))
    }

    @Test
    fun worstPendingResidentBounded() {
        // Heap backpressure model: pending cap + mesh
        // gate at a large average mesh (200k floats =
        // 0.8MB) stays bounded and grows sub-linearly
        // with radius; submission pauses at the cap.
        val avg = 200_000
        val small = ChunkPipeline.worstPendingFloats(8, avg)
        val large = ChunkPipeline.worstPendingFloats(26, avg)
        assertEquals((16L + 12) * avg, small)
        assertEquals((32L + 12) * avg, large)
        // 44 meshes x 0.8MB = 35.2MB worst vertex
        // arrays waiting, inside a 256MB heap with
        // resident chunks; old uncapped pending could
        // hold every finished mesh in the ring.
        assertTrue(large * 4 < 40_000_000L)
    }

    @Test
    fun farMinimumQuotaAndPriority() {
        assertEquals(2, ChunkPipeline.FAR_MIN_PER_FRAME)
        // Placeholders inside the render radius queue
        // ahead of the horizon ring and ahead of far
        // detail work, so they can land before the
        // concrete chunk they cover for.
        assertTrue(
            ChunkPipeline.farPriority(10, 26) <
                ChunkPipeline.farPriority(27, 26)
        )
        assertTrue(
            ChunkPipeline.farPriority(26, 26) <
                ChunkPipeline.priority(26, false)
        )
    }

    @Test
    fun perfLineCarriesWorkersAndPending() {
        val stats = FrameStats()
        val line = stats.perfLine(
            100, 100, 500, 20000, 1, 2, 3, 100, 512,
            workers = 4, pendingUploads = 7
        )
        assertTrue(line.contains("workers=4"))
        assertTrue(line.contains("pending=7"))
        assertTrue(line.contains("draws=500"))
        assertTrue(line.contains("steady"))
        val sub = FrameStats().perfLine(
            908, 2241, 2040, 3_650_000, 12, 12, 24,
            240, 256, workers = 4, pendingUploads = 9,
            genInstalls = 40, meshUploads = 55,
            uploadFloatsK = 3200, dupSkip = 30,
            coalesced = 80, farSubmits = 120,
            farUploads = 110, farSkips = 5,
            scanned = 9000, unloaded = 3
        )
        for (field in listOf(
            "genInstall=40", "meshUpload=55",
            "upFloatsK=3200", "dupSkip=30",
            "coalesced=80", "farSub=120", "farUp=110",
            "farSkip=5", "scanned=9000", "unloaded=3",
            "loaded=908/2241"
        )) {
            assertTrue(field, sub.contains(field))
        }
    }
}
