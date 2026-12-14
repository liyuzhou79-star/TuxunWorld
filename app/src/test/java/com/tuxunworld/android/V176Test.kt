package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.76.0 long-session frame-rate decay: overlap
 * double-draw ring beyond detail, voxel chunks with no
 * mesh record never unloading, stale far tasks, clear-all
 * caches/explored set, and late high-radius LOD tiers.
 * Terrain formulas, saves and LAN are untouched; chunk
 * goldens prove it.
 */
class V176Test {

    @Test
    fun overlapSkipOnlyWhenFarUsableLive() {
        // Inside detail the full mesh always draws.
        assertFalse(ChunkPipeline.fullDrawSkipped(8, 8, true))
        assertFalse(ChunkPipeline.fullDrawSkipped(3, 8, true))
        // Beyond detail with a usable far mesh: skip the
        // double draw.
        assertTrue(ChunkPipeline.fullDrawSkipped(9, 8, true))
        assertTrue(ChunkPipeline.fullDrawSkipped(17, 16, true))
        // Far missing/unusable: full mesh stays, no void.
        assertFalse(ChunkPipeline.fullDrawSkipped(9, 8, false))
        assertFalse(ChunkPipeline.fullDrawSkipped(30, 8, false))
        // Usability is the live count+VAO judgement.
        assertTrue(ChunkPipeline.farUsable(600, 7))
        assertFalse(ChunkPipeline.farUsable(0, 7))
        assertFalse(ChunkPipeline.farUsable(600, 0))
    }

    @Test
    fun unloadCircleTighterButStillHysteresis() {
        for (r in intArrayOf(4, 8, 17, 32)) {
            // Everything streamed is kept.
            for (dz in -r..r) for (dx in -r..r) {
                if (ChunkPipeline.inStreamCircle(dx, dz, r)) {
                    assertFalse(
                        ChunkPipeline.shouldUnloadCircle(dx, dz, r)
                    )
                }
            }
            // One ring of hysteresis past the stream edge,
            // then unload (was two rings before v1.76.0).
            assertFalse(
                ChunkPipeline.shouldUnloadCircle(r + 1, 0, r)
            )
            assertTrue(
                ChunkPipeline.shouldUnloadCircle(r + 2, 0, r)
            )
        }
        // Resident shell at detail 16 (radius 17) shrinks
        // from the old 1225 to 1101 by the same counting.
        var resident = 0
        for (dz in -24..24) for (dx in -24..24) {
            if (!ChunkPipeline.shouldUnloadCircle(dx, dz, 17)) {
                resident++
            }
        }
        assertEquals(1101, resident)
    }

    @Test
    fun voxelOrphansSweptEditsKept() {
        val w = World(42L, 11, true, 0.3f)
        // Install a line of chunks with no mesh records,
        // as a fast flight past the pending-upload cap
        // leaves behind.
        for (cx in 0..20) {
            w.installChunk(cx, 0, w.generateChunkData(cx, 0))
        }
        assertEquals(21, w.loadedChunkCount())
        // Player edit in a far chunk survives the sweep.
        val ex = 20 * World.CHUNK + 3
        val ey = w.seaLevel + 30
        w.set(ex, ey, 3, Blocks.STONE)
        val dropped = w.unloadChunksOutside(0, 0, 9)
        assertTrue(dropped > 0)
        // Near chunks stay, far orphans go.
        assertTrue(w.isChunkLoaded(0, 0))
        assertTrue(w.isChunkLoaded(9, 0))
        assertFalse(w.isChunkLoaded(20, 0))
        assertEquals(21 - dropped, w.loadedChunkCount())
        // Regeneration reapplies the edit identically.
        w.installChunk(20, 0, w.generateChunkData(20, 0))
        assertEquals(Blocks.STONE, w.get(ex, ey, 3))
        // Sweeping again at the original centre drops
        // only the reinstalled far chunk, then nothing.
        assertEquals(1, w.unloadChunksOutside(0, 0, 9))
        assertEquals(0, w.unloadChunksOutside(0, 0, 9))
    }

    @Test
    fun lodTiersEarlierClassicUntouched() {
        // base 16: 100fps boundary, then 14/12/8 tiers.
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 100f, true)
        )
        assertEquals(
            14, DetailScale.targetRadius(16, 16, 0f, 99f, true)
        )
        assertEquals(
            14, DetailScale.targetRadius(16, 16, 0f, 75f, true)
        )
        assertEquals(
            12, DetailScale.targetRadius(16, 16, 0f, 61f, true)
        )
        assertEquals(
            8, DetailScale.targetRadius(16, 16, 0f, 40f, true)
        )
        // base 32 sheds two rings, not half the radius.
        assertEquals(
            30, DetailScale.targetRadius(32, 32, 0f, 90f, true)
        )
        // base 12 gets a real cap below 60.
        assertEquals(
            12, DetailScale.targetRadius(16, 12, 0f, 60f, true)
        )
        assertEquals(
            10, DetailScale.targetRadius(16, 12, 0f, 59f, true)
        )
        assertEquals(
            8, DetailScale.targetRadius(16, 12, 0f, 40f, true)
        )
        // Classic radius and auto-simplify off unchanged.
        assertEquals(
            8, DetailScale.targetRadius(8, 8, 0f, 40f, true)
        )
        assertEquals(
            8, DetailScale.targetRadius(8, 8, 0f, 90f, true)
        )
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 40f, false)
        )
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 0f, true)
        )
    }

    @Test
    fun staleFarAndTrimCounts() {
        assertFalse(ChunkPipeline.staleFarTask(18, 16))
        assertTrue(ChunkPipeline.staleFarTask(19, 16))
        assertFalse(ChunkPipeline.staleFarTask(0, 3))
        // Explored: trim oldest tenth only past the cap.
        assertEquals(0, ChunkPipeline.exploredTrimCount(40000))
        assertEquals(4000, ChunkPipeline.exploredTrimCount(40001))
        assertEquals(4000, ChunkPipeline.exploredTrimCount(99999))
        // Caches: trim half only past the cap.
        assertEquals(0, ChunkPipeline.cacheTrimCount(512))
        assertEquals(256, ChunkPipeline.cacheTrimCount(513))
        assertEquals(300, ChunkPipeline.cacheTrimCount(600))
        // Insertion-order trim keeps the newest explored.
        val explored = java.util.LinkedHashSet<Long>()
        for (i in 0 until 40005) explored.add(i.toLong())
        var trim = ChunkPipeline.exploredTrimCount(explored.size)
        val it = explored.iterator()
        while (trim > 0 && it.hasNext()) {
            it.next(); it.remove(); trim--
        }
        assertEquals(36005, explored.size)
        assertFalse(explored.contains(0L))
        assertTrue(explored.contains(40004L))
        assertTrue(explored.contains(4000L))
    }

    @Test
    fun budgetThroughputStaysAboveFlightDemand() {
        // Quantified in the design card: even the minimum
        // budget installs/uploads far more chunks per
        // second than flight at 20 blocks/s creates
        // (detail 16 ring demand ~43/s), so budget values
        // stay; protection comes from LOD + no double draw.
        val low = ChunkPipeline.budgetFor(61f, 144)
        assertTrue(low.installs * 61 > 100)
        assertTrue(low.uploads * 61 > 100)
        val min = ChunkPipeline.budgetFor(30f, 144)
        assertTrue(min.installs * 30 >= 43)
        assertTrue(min.sliceMs > 0f)
        // First upload always progresses (no deadlock).
        assertTrue(
            ChunkPipeline.canUpload(min, 0, 0, 10_000_000)
        )
    }

    @Test
    fun wiringGuards() {
        fun src(name: String): String {
            val candidates = listOf(
                java.io.File(
                    "src/main/java/com/tuxunworld/android/$name"
                ),
                java.io.File(
                    "app/src/main/java/com/tuxunworld/android/$name"
                ),
                java.io.File(
                    "repo/app/src/main/java/com/tuxunworld/android/$name"
                )
            )
            return candidates.firstOrNull { it.isFile }
                ?.readText() ?: ""
        }
        val renderer = src("Renderer.kt")
        if (renderer.isNotEmpty()) {
            assertTrue(renderer.contains("fullDrawSkipped"))
            assertTrue(renderer.contains("unloadChunksOutside"))
            assertTrue(renderer.contains("staleFarTask"))
            assertTrue(renderer.contains("exploredTrimCount"))
            assertTrue(renderer.contains("LinkedHashSet"))
            assertFalse(
                renderer.contains("exploredChunks.clear()")
            )
        }
        val world = src("World.kt")
        if (world.isNotEmpty()) {
            assertTrue(world.contains("unloadChunksOutside"))
            assertTrue(world.contains("trimCacheHalf"))
        }
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var h = 1469598103934665603L
            for (y in 0 until 512) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        h = (h xor b) * 1099511628211L
                    }
                }
            }
            return h
        }
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
