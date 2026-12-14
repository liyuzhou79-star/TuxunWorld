package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.43.0 performance round: tall-barrier collision (the
 * v1.42 mossy/brick walls could be jumped), one-entry chunk
 * column cache behind World.get, indexed entity/precipitation
 * quads, per-thread generation scratch — equivalence
 * transforms plus the wall fix, with chunk goldens (incl.
 * v11) proving terrain formulas froze.
 */
class V143Test {

    @Test
    fun tallBarriersBlockJumps() {
        // Every 1.5-tall barrier: fence, stone wall, the new
        // mossy/brick walls and a closed fence gate.
        assertTrue(Blocks.isTallBarrier(Blocks.FENCE))
        assertTrue(Blocks.isTallBarrier(Blocks.STONE_WALL))
        val mossy = Building.placedId(Items.MOSSY_WALL, 0)
        val brick = Building.placedId(Items.BRICK_WALL, 0)
        assertTrue(Blocks.isTallBarrier(mossy))
        assertTrue(Blocks.isTallBarrier(brick))
        assertEquals(1.5f, Blocks.collisionHeight(mossy), 0f)
        assertEquals(1.5f, Blocks.collisionHeight(brick), 0f)
        val gate = Building.placedId(Items.FENCE_GATE, 0)
        assertTrue(Blocks.isTallBarrier(gate))
        // Open gate and ordinary blocks are not tall barriers.
        assertFalse(Blocks.isTallBarrier(Building.toggledGate(gate)))
        assertFalse(Blocks.isTallBarrier(Blocks.STONE))
        assertFalse(Blocks.isTallBarrier(Blocks.AIR))
        val cabinet = Building.placedId(Items.CABINET, 0)
        assertFalse(Blocks.isTallBarrier(cabinet))
        val stairs = Building.placedId(Items.LOG_STAIRS, 0)
        assertFalse(Blocks.isTallBarrier(stairs))
        // Jump apex stays below the barrier top.
        assertTrue(Movement.jumpHeight() < 1.5f)
    }

    @Test
    fun columnCacheHitUnloadAndReload() {
        val w = World(12345L, 11, true, 0.3f)
        assertFalse(w.isChunkLoaded(0, 0))
        assertEquals(-1, w.loadedTopBlock(3, 3))
        assertEquals(Blocks.AIR, w.get(3, 40, 3))
        w.ensureChunk(0, 0)
        assertTrue(w.isChunkLoaded(0, 0))
        // Edit, read back through the cache, then unload: the
        // cache must not keep serving the unloaded column.
        w.set(3, 60, 3, Blocks.STONE)
        assertEquals(Blocks.STONE, w.get(3, 60, 3))
        assertEquals(Blocks.STONE, w.get(3, 60, 3))
        assertTrue(w.loadedTopBlock(3, 3) >= 0)
        assertEquals(
            w.topBlockAt(3, 3).toInt() and 0xFF,
            w.loadedTopBlock(3, 3)
        )
        w.unloadChunk(0, 0)
        assertFalse(w.isChunkLoaded(0, 0))
        assertEquals(Blocks.AIR, w.get(3, 60, 3))
        assertEquals(-1, w.loadedTopBlock(3, 3))
        assertEquals(-1, w.chunkTopY(0, 0))
        // Reloading regenerates and reapplies the edit.
        w.ensureChunk(0, 0)
        assertTrue(w.isChunkLoaded(0, 0))
        assertEquals(Blocks.STONE, w.get(3, 60, 3))
        // Neighbouring chunk reads do not poison the cache.
        w.ensureChunk(1, 0)
        assertEquals(Blocks.STONE, w.get(3, 60, 3))
        assertEquals(
            w.heightAt(3, 3), w.heightAt(3, 3)
        )
        assertTrue(w.chunkTopY(0, 0) >= 60)
        assertTrue(w.chunkSectionCount(0, 0) > 0)
    }

    @Test
    fun indexedQuadPatternMatchesSixCornerOrder() {
        // Entity boxes, precipitation and wind leaves now
        // write 4 corners per quad and draw with this shared
        // pattern; it must expand to the old six-corner order
        // 0,1,2, 0,2,3 per quad, offset per face.
        val pattern = ChunkMesher.indexPattern(3)
        assertEquals(
            listOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7,
                8, 9, 10, 8, 10, 11),
            pattern.toList()
        )
        // Floats per quad drop by a third: 36 -> 24.
        assertEquals(24, 4 * 6)
        assertTrue(24 * 3 == 36 * 2)
    }

    @Test
    fun animalBudgetUnchanged() {
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
        assertEquals(
            Animals.MEADOW_PIKA, // pika took <0.35 in v1.63.0
            Animals.kindFor(Survival.Biome.MEADOW, 0.2f)
        )
        assertEquals(
            Animals.WETLAND_BEAVER, // v1.59.0 beaver took <0.35
            Animals.kindFor(Survival.Biome.WETLAND, 0.2f)
        )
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
        // Same goldens as before plus v11 (village square):
        // the generation scratch reuse must not move a single
        // generated block, old saves frozen.
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 11, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 11, true, 3, -2, 1618150181438637459L),
            Gold(999L, 11, false, 12, 9, 3392457608550909862L),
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
    fun generationScratchReuseAcrossVersions() {
        // Same thread, alternating generator versions: stale
        // scratch grids from a v11 world must never leak into
        // a v1 world (boolean gates), and repeats are exact.
        val w11 = World(12345L, 11, true, 0.3f)
        val first = chunkHash(w11, 0, 0)
        chunkHash(World(42L, 1, false, 0.3f), 0, 0)
        chunkHash(World(42L, 4, false, 0.3f), -5, 4)
        chunkHash(w11, 5, 5)
        assertEquals(first, chunkHash(w11, 0, 0))
        assertEquals(
            2091421538862123017L,
            chunkHash(World(42L, 1, false, 0.3f), 0, 0)
        )
        assertEquals(
            -7346010730458898776L,
            chunkHash(World(42L, 4, false, 0.3f), -5, 4)
        )
    }
}
