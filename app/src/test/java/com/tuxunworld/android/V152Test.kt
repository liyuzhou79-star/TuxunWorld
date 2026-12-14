package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.52.0 performance round: light-edit index (mesh
 * submission no longer scans every edit around a chunk),
 * missing-chunk scan amortization, star-dimension height
 * grid and flat-snapshot border copies. All four are exact
 * equivalents; chunk goldens prove terrain froze.
 */
class V152Test {

    /** The old collectTorches scan, as the reference. */
    private fun scanLights(w: World, cx: Int, cz: Int): Set<Int> {
        val found = HashSet<Int>()
        synchronized(w.editsLock) {
            val edits = w.editsByChunk[w.chunkKey(cx, cz)]
            if (edits != null) {
                for ((index, block) in edits) {
                    if (block == Blocks.TORCH ||
                        Building.isLantern(block) ||
                        block == Blocks.EMBER_BLOCK ||
                        block == Blocks.SIGNAL_LAMP_ON
                    ) {
                        found.add(index)
                    }
                }
            }
        }
        return found
    }

    private fun assertIndexMatches(w: World, cx: Int, cz: Int) {
        assertEquals(
            scanLights(w, cx, cz),
            w.lightEditIndices(cx, cz).toSet()
        )
    }

    @Test
    fun lightIndexMatchesFullEditScan() {
        val w = World(4242L, 11, true, 0.3f)
        // Mixed edits in two chunks, including every light
        // kind and plenty of non-lights.
        w.set(3, 40, 5, Blocks.TORCH)
        w.set(4, 40, 5, Building.placedId(Items.LANTERN, 0))
        w.set(5, 41, 5, Blocks.EMBER_BLOCK)
        w.set(6, 42, 5, Blocks.SIGNAL_LAMP_ON)
        w.set(7, 42, 5, Blocks.SIGNAL_LAMP)
        w.set(8, 42, 5, Blocks.CAMPFIRE)
        for (i in 0 until 200) {
            w.set(i % 16, 50 + i / 16, i % 7, Blocks.PLANKS)
        }
        w.set(20, 40, 5, Blocks.TORCH)
        w.set(-3, 40, -5, Blocks.TORCH)
        assertIndexMatches(w, 0, 0)
        assertIndexMatches(w, 1, 0)
        assertIndexMatches(w, -1, -1)
        assertIndexMatches(w, 9, 9)
        assertEquals(4, w.lightEditIndices(0, 0).size)

        // Digging a light away and replacing one with a
        // plain block both drop it from the index; replacing
        // a plain block with a light adds it.
        w.set(3, 40, 5, Blocks.AIR)
        w.set(5, 41, 5, Blocks.STONE)
        w.set(7, 42, 5, Blocks.TORCH)
        assertIndexMatches(w, 0, 0)
        assertEquals(3, w.lightEditIndices(0, 0).size)

        // Save round trip: the index rebuilds from the
        // encoded edits, wide ids included.
        w.set(9, 43, 5, 261)
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(w.encodeEdits()))
        assertIndexMatches(restored, 0, 0)
        assertIndexMatches(restored, 1, 0)
        assertIndexMatches(restored, -1, -1)
        assertEquals(
            w.lightEditIndices(0, 0).toSet(),
            restored.lightEditIndices(0, 0).toSet()
        )
    }

    @Test
    fun missingScanAmortizationCoversPass() {
        val total = ChunkPipeline.streamCandidates(33).size
        assertTrue(total > ChunkPipeline.MISSING_SCAN_PER_FRAME)
        var cursor = 0
        var frames = 0
        val seen = BooleanArray(total)
        while (cursor < total) {
            val end = ChunkPipeline.missingScanEnd(total, cursor)
            assertTrue(
                end - cursor <=
                    ChunkPipeline.MISSING_SCAN_PER_FRAME
            )
            assertTrue(end > cursor)
            for (i in cursor until end) {
                assertTrue(!seen[i])
                seen[i] = true
            }
            cursor = end
            frames++
        }
        assertTrue(seen.all { it })
        assertEquals(
            (total + ChunkPipeline.MISSING_SCAN_PER_FRAME - 1) /
                ChunkPipeline.MISSING_SCAN_PER_FRAME,
            frames
        )
        // Small lists still finish in one frame.
        assertEquals(101, ChunkPipeline.missingScanEnd(101, 0))
        assertEquals(0, ChunkPipeline.missingScanEnd(0, 0))
    }

    @Test
    fun starDimensionTerrainUnchanged() {
        // Checksum over 441 star chunks captured before the
        // height-grid change (seed 777, chunks -10..10).
        val w = World(777L, 11, false, 0.3f, 1)
        var s = 0L
        for (cz in -10..10) {
            for (cx in -10..10) {
                val d = w.generateChunkData(cx, cz)
                // Packed sections (v1.89.0): snapshot()
                // walks the same non-empty sections in
                // the same order, decoding packed ones,
                // so the checksum sequence is identical.
                for (v in d.snapshot()) {
                    s = s * 31 + v.toInt()
                }
            }
        }
        assertEquals(-2674976803669392740L, s)
    }

    @Test
    fun flatSnapshotBordersMatchExportFlat() {
        val w = World(4242L, 11, true, 0.3f)
        for (dz in -1..1) {
            for (dx in -1..1) w.ensureChunk(dx, dz)
        }
        // Tall neighbours above the centre top exercise the
        // border layer at topY + 1 on all four sides.
        val centreTop = w.chunkFlatSnapshot(0, 0)!!.also {
            it.release()
        }.topY
        w.set(-1, centreTop + 1, 3, Blocks.STONE)
        w.set(16, centreTop + 1, 9, Blocks.BRICK)
        w.set(4, centreTop + 1, -1, Blocks.GLASS)
        w.set(11, centreTop + 1, 16, Blocks.LOG)
        val flat = w.chunkFlatSnapshot(0, 0)!!
        try {
            val exported = w.chunkSnapshot(0, 0)!!.exportFlat()
            assertEquals(exported.size, flat.blocks.size)
            for (i in exported.indices) {
                assertEquals(
                    "cell $i",
                    exported[i].toInt(), flat.blocks[i].toInt()
                )
            }
        } finally {
            flat.release()
        }
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var h = 1469598103934665603L
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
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
