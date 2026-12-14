package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.39.0 performance round: shape-box cache, column fill,
 * packed stream candidates, drop-shadow circle table and the
 * spawn fast path — all equivalence transforms, with chunk
 * goldens proving the terrain formulas froze.
 */
class V139Test {

    @Test
    fun shapeBoxesCachedAndUnchanged() {
        // Same instance every call (no per-call allocation).
        for (id in 0..255) {
            val b = id
            assertSame(Blocks.shapeBoxes(b), Blocks.shapeBoxes(b))
        }
        // Values still match the building definitions.
        val pot = Building.placedId(Items.FLOWER_POT, 0)
        assertEquals(9, Blocks.shapeBoxes(pot).size)
        val frame = Building.placedId(Items.FRAME, 1)
        assertEquals(7, Blocks.shapeBoxes(frame).size)
        // Rotated stairs still differ by facing.
        val s0 = Blocks.shapeBoxes(Building.placedId(Items.BRICK_STAIRS, 0))
        val s1 = Blocks.shapeBoxes(Building.placedId(Items.BRICK_STAIRS, 1))
        assertTrue(
            s0[1][2] != s1[1][2] || s0[1][0] != s1[1][0]
        )
    }

    @Test
    fun fillColumnMatchesRepeatedSet() {
        fun columnViaSet(): ChunkColumn {
            val c = ChunkColumn()
            for (y in 0..40) {
                c[(y * 16 + 3) * 16 + 5] = Blocks.STONE
            }
            for (y in 41..44) {
                c[(y * 16 + 3) * 16 + 5] = Blocks.WATER
            }
            c[(60 * 16 + 3) * 16 + 5] = Blocks.TORCH
            return c
        }
        val a = columnViaSet()
        val b = ChunkColumn()
        b.fillColumn(5, 3, 0, 40, Blocks.STONE)
        b.fillColumn(5, 3, 41, 44, Blocks.WATER)
        b.setLocal(5, 60, 3, Blocks.TORCH)
        assertTrue(a.snapshot().contentEquals(b.snapshot()))
        assertEquals(a.sectionCount(), b.sectionCount())
        assertEquals(a.topY(), b.topY())
        assertEquals(a.columnTopY(5, 3), b.columnTopY(5, 3))
        // Filling with air frees sections and drops the top,
        // exactly like digging cell by cell.
        val c = ChunkColumn()
        c.fillColumn(2, 2, 0, 31, Blocks.STONE)
        assertEquals(2, c.sectionCount())
        assertEquals(31, c.columnTopY(2, 2))
        c.fillColumn(2, 2, 16, 31, Blocks.AIR)
        assertEquals(1, c.sectionCount())
        assertEquals(15, c.columnTopY(2, 2))
        c.fillColumn(2, 2, 0, 15, Blocks.AIR)
        assertEquals(0, c.sectionCount())
        assertEquals(-1, c.columnTopY(2, 2))
        assertEquals(-1, c.topY())
        // Empty / out-of-range ranges are no-ops.
        c.fillColumn(2, 2, 10, 5, Blocks.STONE)
        assertEquals(0, c.sectionCount())
        // getLocal reads the same cell as the index operator.
        val d = ChunkColumn()
        d.setLocal(7, 100, 9, Blocks.GOLD)
        assertEquals(Blocks.GOLD, d.getLocal(7, 100, 9))
        assertEquals(Blocks.GOLD, d[(100 * 16 + 9) * 16 + 7])
        assertEquals(Blocks.AIR, d.getLocal(7, 101, 9))
    }

    @Test
    fun packedCandidatesMatchOldScan() {
        for (radius in listOf(1, 3, 4, 8, 9, 32, 33)) {
            for (minCheb in listOf(0, 4, 8)) {
                if (minCheb >= radius) continue
                val packed = ChunkPipeline.streamCandidates(
                    radius, minCheb
                )
                val expected = HashSet<Pair<Int, Int>>()
                for (dz in -radius..radius) {
                    for (dx in -radius..radius) {
                        if (maxOf(kotlin.math.abs(dx),
                                kotlin.math.abs(dz)) > minCheb &&
                            ChunkPipeline.inStreamCircle(dx, dz, radius)
                        ) {
                            expected.add(dx to dz)
                        }
                    }
                }
                assertEquals(expected.size, packed.size)
                var lastDist = -1
                for (p in packed) {
                    val dx = ChunkPipeline.candidateDx(p)
                    val dz = ChunkPipeline.candidateDz(p)
                    assertTrue(expected.remove(dx to dz))
                    val dist = dx * dx + dz * dz
                    assertTrue(dist >= lastDist)
                    lastDist = dist
                }
                assertTrue(expected.isEmpty())
            }
        }
        // Radius 32 count matches the v1.31.0 circle figure,
        // and the centre chunk itself is a candidate.
        assertEquals(3365, ChunkPipeline.streamCandidates(32).size)
        assertTrue(
            ChunkPipeline.streamCandidates(4).any {
                ChunkPipeline.candidateDx(it) == 0 &&
                    ChunkPipeline.candidateDz(it) == 0
            }
        )
    }

    @Test
    fun shadowTableMatchesOriginalFormula() {
        for (seg in 0..12) {
            val a = seg * Math.PI.toFloat() * 2f / 12f
            assertEquals(
                kotlin.math.cos(a), Perf.SHADOW_COS[seg], 0f
            )
            assertEquals(
                kotlin.math.sin(a), Perf.SHADOW_SIN[seg], 0f
            )
        }
    }

    @Test
    fun spawnBlockStableAcrossCalls() {
        val w = World(12345L, 11, true, 0.3f)
        val first = w.spawnBlock()
        repeat(10) {
            assertSame(first, w.spawnBlock())
        }
        assertEquals(first[0] + 0.5f, w.spawnX(), 0f)
        assertEquals(first[2] + 0.5f, w.spawnZ(), 0f)
    }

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
        // Same goldens as V133Test..V138Test: the column fill
        // and local-coordinate writes must not move a block.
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
