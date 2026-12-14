package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.54.0 performance round: farm-edit index (the
 * once-a-second farm scan no longer walks every edit),
 * minimap unloaded-estimate cache, native rule tables
 * validated once instead of per chunk, and stalactite
 * candidates recorded while carving caves instead of a
 * per-row underground rescan. All exact equivalents;
 * chunk goldens prove terrain froze.
 */
class V154Test {

    /** The old tickFarming scan, as the reference. */
    private fun scanFarm(w: World, cx: Int, cz: Int): Set<Int> {
        val found = HashSet<Int>()
        synchronized(w.editsLock) {
            val edits = w.editsByChunk[w.chunkKey(cx, cz)]
            if (edits != null) {
                for ((index, block) in edits) {
                    if (Blocks.isFarmland(block) ||
                        Blocks.isCrop(block)
                    ) {
                        found.add(index)
                    }
                }
            }
        }
        return found
    }

    private fun assertFarmMatches(w: World, cx: Int, cz: Int) {
        assertEquals(
            scanFarm(w, cx, cz),
            w.farmEditIndices(cx, cz).toSet()
        )
    }

    @Test
    fun farmIndexMatchesFullEditScan() {
        val w = World(4242L, 11, true, 0.3f)
        w.set(3, 40, 5, Blocks.FARMLAND_DRY)
        w.set(4, 40, 5, Blocks.FARMLAND_WET)
        w.set(4, 41, 5, Blocks.WHEAT_CROP_1)
        w.set(5, 41, 5, Blocks.WHEAT_CROP_3)
        w.set(6, 40, 5, Blocks.DIRT)
        w.set(7, 40, 5, Blocks.TORCH)
        for (i in 0 until 200) {
            w.set(i % 16, 50 + i / 16, i % 7, Blocks.PLANKS)
        }
        w.set(20, 40, 5, Blocks.FARMLAND_WET)
        w.set(-3, 40, -5, Blocks.WHEAT_CROP_2)
        assertFarmMatches(w, 0, 0)
        assertFarmMatches(w, 1, 0)
        assertFarmMatches(w, -1, -1)
        assertFarmMatches(w, 9, 9)
        assertEquals(4, w.farmEditIndices(0, 0).size)

        // Digging a crop away, tilling over farmland and
        // planting on plain dirt all move the index.
        w.set(4, 41, 5, Blocks.AIR)
        w.set(3, 40, 5, Blocks.DIRT)
        w.set(6, 40, 5, Blocks.FARMLAND_DRY)
        w.set(6, 41, 5, Blocks.WHEAT_CROP_1)
        assertFarmMatches(w, 0, 0)
        assertEquals(4, w.farmEditIndices(0, 0).size)

        // Save round trip rebuilds the index, wide ids and
        // non-farm edits included without polluting it.
        w.set(9, 43, 5, 265)
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(w.encodeEdits()))
        assertFarmMatches(restored, 0, 0)
        assertFarmMatches(restored, 1, 0)
        assertFarmMatches(restored, -1, -1)
        assertEquals(4, restored.farmEditIndices(0, 0).size)
    }

    @Test
    fun minimapEstimateCacheExact() {
        val cache = MinimapEstimateCache()
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(10, -20)
        )
        val color = Blocks.color(Blocks.GRASS)
        assertTrue(color != MinimapEstimateCache.MISS)
        cache.put(10, -20, color)
        assertEquals(color, cache.get(10, -20))
        // Neighbouring and sign-flipped points are distinct
        // keys, never a hash-only match.
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(11, -20)
        )
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(-10, 20)
        )
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(10, 20)
        )
        // Overwrite and clear (world switch) behave.
        val water = Blocks.color(Blocks.WATER)
        cache.put(10, -20, water)
        assertEquals(water, cache.get(10, -20))
        cache.clear()
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(10, -20)
        )
        // A full minimap of sample points round-trips.
        for (dz in -32..32) for (dx in -32..32) {
            cache.put(5000 + dx * 3, -5000 + dz * 3, color)
        }
        var hits = 0
        for (dz in -32..32) for (dx in -32..32) {
            if (cache.get(5000 + dx * 3, -5000 + dz * 3) ==
                color
            ) {
                hits++
            }
        }
        // Direct-mapped collisions may evict some entries;
        // the vast majority of a 4225-point refresh hits.
        assertTrue("hits=$hits", hits > 3800)
    }

    @Test
    fun cachedNativeTablesIdentity() {
        val tables = ChunkMesher.nativeTables
        assertTrue(ChunkMesher.isCachedTables(tables))
        // A freshly built, equal-content tables object is
        // not the cached instance and keeps full native
        // validation.
        val fresh = ChunkMesher.buildNativeTables()
        assertFalse(ChunkMesher.isCachedTables(fresh))
        assertEquals(tables.tiles.size, fresh.tiles.size)
        assertEquals(tables.flags.size, fresh.flags.size)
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
        // Stalactite country: exaggerated v11 chunks still
        // grow cones, and generation is deterministic
        // through the recorded-candidate pass.
        val w = World(777L, 11, true, 3.0f)
        var cones = 0
        for (cz in -2..2) for (cx in -2..2) {
            val d = w.generateChunkData(cx + 1, cz - 10)
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        if (d.getLocal(lx, y, lz) ==
                            Blocks.STALACTITE
                        ) {
                            cones++
                        }
                    }
                }
            }
            assertEquals(
                chunkHash(w, cx + 1, cz - 10),
                chunkHash(w, cx + 1, cz - 10)
            )
        }
        assertTrue("stalactites=$cones", cones > 0)
    }
}
