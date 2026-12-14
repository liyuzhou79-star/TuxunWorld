package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.96.0 performance round: cave-noise lattice
 * cache (valueNoiseAbove shares the corner table),
 * noise cache 128 -> 512 slots, deep per-y layer
 * flags and shallow cave y-term table. Terrain,
 * caves, deep strata and render-distance semantics
 * are untouched; chunk hashes are the exact
 * pre-change values carried from v1.95.0's goldens.
 */
class V196Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun valueNoiseAboveMatchesDirectCompare() {
        // Dense sweep incl. exact-threshold probes:
        // the cached verdict must equal the direct
        // valueNoise compare every time, also after
        // alternating worlds on this thread (owner
        // invalidation must not serve stale corners).
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f),
            World(777L, 4, true, 0.3f)
        )
        for (round in 0..1) {
            for (w in worlds) {
                var x = -300f
                while (x < 300f) {
                    var z = -300f
                    while (z < 300f) {
                        val v = w.valueNoise(x, z)
                        for (t in floatArrayOf(
                            0.5f, 0.76f, 0.82f, 0.86f,
                            0.9f, v
                        )) {
                            assertEquals(
                                "round$round x=$x z=$z t=$t",
                                v > t,
                                w.valueNoiseAbove(x, z, t)
                            )
                        }
                        z += 7.31f
                    }
                    x += 6.17f
                }
            }
        }
    }

    @Test
    fun aboveCacheHitRateOnGeneration() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        w.spawnBlock()
        val before = w.valueNoiseAboveStats()
        val noiseBefore = w.noiseCacheStats()
        w.generateChunkData(5, -7)
        w.generateChunkData(6, -7)
        w.generateChunkData(-60, 44)
        val deep = World(20261215L, 14, true, 0.3f, 0, 312)
        deep.generateChunkData(3, -2)
        val after = w.valueNoiseAboveStats()
        val noiseAfter = w.noiseCacheStats()
        val hits = after[0] - before[0]
        val total = after[1] - before[1]
        val nHits = noiseAfter[0] - noiseBefore[0]
        val nMiss = noiseAfter[1] - noiseBefore[1]
        println(
            "v196 aboveHits=$hits/$total " +
                "noiseHits=$nHits/${nHits + nMiss}"
        )
        assertTrue("above counted", total > 10000)
        // Cave calls revisit the same lattice cells
        // over a hundred times per chunk; pin a
        // floor well under the measured rate.
        assertTrue(
            "above hit rate $hits/$total",
            hits * 2 > total
        )
        // valueNoise hit rate must not regress
        // below the v1.94 floor with the bigger
        // table.
        assertTrue(
            "noise hit rate $nHits/${nHits + nMiss}",
            nHits * 2 > nHits + nMiss
        )
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        // Same snapshot hashes as v1.95.0 pinned
        // (pre-v1.95 values): shallow caves, deep
        // strata/ores/caves and old generators all
        // unchanged by the cache and flag tables.
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
        // Caves and ores still present deep.
        val a = World(20261215L, 14, true, 0.3f, 0, 312)
            .generateChunkData(3, -2)
        var ores = 0
        var air = 0
        for (y in 2..296) {
            for (lz in 0 until 16) {
                for (lx in 0 until 16) {
                    when (a.getLocal(lx, y, lz)) {
                        Blocks.CRYSTAL, Blocks.EMBER_ORE,
                        Blocks.GOLD, Blocks.IRON_ORE,
                        Blocks.COAL -> ores++
                        Blocks.AIR -> air++
                    }
                }
            }
        }
        println("v196 depth312 ores=$ores caveAir=$air")
        assertEquals(2026, ores)
        assertEquals(8830, air)
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        assertTrue(world.contains("valueNoiseAboveStats"))
        assertTrue(world.contains("cache.aboveHits++"))
        assertTrue(world.contains("LongArray(512)"))
        assertTrue(world.contains("slotHash and 511"))
        assertTrue(world.contains("noiseCacheFor()"))
        assertTrue(world.contains("scratch.deepFlagsByY"))
        assertTrue(world.contains("flags and 1 != 0"))
        assertTrue(world.contains("flags and 2 != 0"))
        assertTrue(world.contains("scratch.caveTerms"))
        assertTrue(world.contains("caveTerms[termAt]"))
        assertTrue(world.contains("val cut82 ="))
        assertTrue(world.contains("val lavaPoolTop ="))
        // The per-cell loops must not read the layer
        // list or compare its name any more (the two
        // remaining name reads are the per-y table
        // fill and the per-layer base precompute).
        assertTrue(!world.contains("layers[layerByY"))
        assertEquals(
            2,
            world.split("layer.name ==").size - 1
        )
    }
}
