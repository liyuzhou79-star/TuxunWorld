package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.45.0 performance round: stamp-pass hash early-rejects
 * and direct grid reads in generation, farm scan without
 * the per-second deep copy of
 * the whole edit table, moisture exposure scan only when it
 * can matter, far-terrain candidate scan amortised by cursor.
 * Equivalence transforms only — chunk goldens (incl. v11 and
 * same-thread interleaved worlds) prove terrain froze, and
 * the remaining block ids 250..255 stayed unused while
 * the id-widening plan was only designed, not built
 * (v1.46.0 later took 250; see the headroom test).
 */
class V145Test {

    private fun chunkHash(w: World, cx: Int, cz: Int): Long {
        val d = w.generateChunkData(cx, cz)
        var h = 1469598103934665603L
        for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
            for (lz in 0 until World.CHUNK) {
                for (lx in 0 until World.CHUNK) {
                    val b = d[(y * World.CHUNK + lz) *
                        World.CHUNK + lx].toLong() and 0xFF
                    h = (h xor b) * 1099511628211L
                }
            }
        }
        return h
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        // Same goldens as V144Test: stamp early-rejects and
        // direct grid reads must not move one generated
        // block in any version.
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

    @Test
    fun generationNeverLeaksAcrossWorldsOnOneThread() {
        // Generation scratch is per-thread and shared by
        // every world generated on this thread. Interleave
        // seeds and versions, then repeat: every chunk must
        // stay bit-identical to its golden, and regenerating
        // the same chunk must be stable.
        val a = World(12345L, 10, true, 0.3f)
        val b = World(999L, 10, true, 0.3f)
        val old = World(42L, 4, false, 0.3f)
        assertEquals(
            -4260105755584580075L, chunkHash(a, 0, 0)
        )
        assertEquals(
            -6828419324046044977L, chunkHash(b, 12, 9)
        )
        assertEquals(
            -7346010730458898776L, chunkHash(old, -5, 4)
        )
        assertEquals(
            -4260105755584580075L, chunkHash(a, 0, 0)
        )
        assertEquals(
            1618150181438637459L, chunkHash(a, 3, -2)
        )
        assertEquals(
            -6828419324046044977L, chunkHash(b, 12, 9)
        )
        // Neighbouring chunks back to back share the thread
        // scratch; each must still equal a fresh world's.
        val fresh = World(12345L, 10, true, 0.3f)
        for (cx in -2..2) {
            assertEquals(
                chunkHash(fresh, cx, 1), chunkHash(a, cx, 1)
            )
        }
    }

    @Test
    fun farScanCursorCoversEveryCandidateOnce() {
        // View radius 32 beyond detail 8: the far ring the
        // cursor amortises. One pass must visit every
        // candidate exactly once, in array order, never more
        // than FAR_SCAN_PER_FRAME per frame.
        val candidates = ChunkPipeline.streamCandidates(
            32, minChebyshev = 8
        )
        assertTrue(candidates.size > ChunkPipeline.FAR_SCAN_PER_FRAME * 4)
        var cursor = 0
        var frames = 0
        var visited = 0
        var last = Int.MIN_VALUE
        while (cursor < candidates.size) {
            val end = ChunkPipeline.farScanEnd(
                candidates.size, cursor
            )
            assertTrue(end > cursor)
            assertTrue(
                end - cursor <= ChunkPipeline.FAR_SCAN_PER_FRAME
            )
            for (i in cursor until end) {
                // Nearest-first: packed sort key never drops.
                assertTrue(candidates[i] >= last)
                last = candidates[i]
                visited++
            }
            cursor = end
            frames++
        }
        assertEquals(candidates.size, visited)
        assertTrue(frames >= 5)
        // Slice edges: empty ring and a cursor at the end.
        assertEquals(0, ChunkPipeline.farScanEnd(0, 0))
        assertEquals(10, ChunkPipeline.farScanEnd(10, 10))
        assertEquals(
            ChunkPipeline.FAR_SCAN_PER_FRAME,
            ChunkPipeline.farScanEnd(100000, 0)
        )
    }

    @Test
    fun farmTargetIndexMathMatchesOldFormula() {
        // tickFarming now decomposes the edit index with
        // shifts/masks instead of division/remainder; every
        // cell in a chunk must land on the same coordinates
        // the old formula produced.
        for (y in intArrayOf(0, 1, 15, 16, 63, 200, 511)) {
            for (lz in 0 until World.CHUNK) {
                for (lx in 0 until World.CHUNK) {
                    val index = (y shl 8) or (lz shl 4) or lx
                    assertEquals(lx, index and 15)
                    assertEquals(lz, (index shr 4) and 15)
                    assertEquals(y, index shr 8)
                    assertEquals(
                        y, index / (World.CHUNK * World.CHUNK)
                    )
                    val rem = index % (World.CHUNK * World.CHUNK)
                    assertEquals(lx, rem % World.CHUNK)
                    assertEquals(lz, rem / World.CHUNK)
                }
            }
        }
    }

    @Test
    fun moistureExposureSkipKeepsRule() {
        // farmlandMoist skips the exposure scan when water is
        // nearby or it is not raining; the rule must give the
        // same answer for every combination.
        for (hasWater in booleanArrayOf(false, true)) {
            for (raining in booleanArrayOf(false, true)) {
                for (exposed in booleanArrayOf(false, true)) {
                    val full = Farming.isMoist(
                        hasWater, raining, exposed
                    )
                    val skipped = if (hasWater || !raining) {
                        Farming.isMoist(hasWater, raining, true)
                    } else {
                        Farming.isMoist(false, true, exposed)
                    }
                    assertEquals(full, skipped)
                }
            }
        }
    }

    @Test
    fun blockIdHeadroomUntouched() {
        // v1.47.0 update: step two landed, wide ids start at
        // 256 (blue-pattern brick); 251..255 stay free.
        assertEquals(110, Building.COUNT) // v1.53.0 // v1.49.0
        val maxId = Building.allIds().max()
        assertEquals(308, maxId) // v1.63.0 blue-pattern stairs
        for (id in 251..255) {
            assertFalse(Building.isAny(id))
        }
        // Entity budgets unchanged by the performance round.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
    }
}
