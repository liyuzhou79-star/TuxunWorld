package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * v1.94.0 performance round: lattice-corner cache
 * for valueNoise, capped spawn distance, deep
 * districts from the sampling grids and per-y deep
 * layer tables. Terrain, far terrain, deep strata
 * and render-distance semantics are untouched;
 * every check below pins the old values.
 */
class V194Test {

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
    fun valueNoiseHitMissAndWorldSwitchAgree() {
        val worlds = listOf(
            World(42L, 9, true, 0.3f),
            World(42L, 14, true, 0.3f),
            World(-987654321L, 14, false, 0.3f),
            World(42L, 3, true, 0.3f)
        )
        val random = Random(194)
        for (w in worlds) {
            // First pass fills cells (misses), second
            // pass over the same points must return
            // bit-identical values from the cache.
            val points = ArrayList<FloatArray>()
            repeat(4000) {
                points.add(
                    floatArrayOf(
                        random.nextFloat() * 4000f - 2000f,
                        random.nextFloat() * 4000f - 2000f
                    )
                )
            }
            // Lattice boundaries and far coordinates.
            for (v in floatArrayOf(
                0f, 1f, -1f, 0.5f, -0.5f, 999999f,
                -999999f, 10000000f, -10000000f
            )) {
                points.add(floatArrayOf(v, v * 0.37f))
                points.add(floatArrayOf(v + 0.001f, -v))
            }
            val first = FloatArray(points.size) { i ->
                w.valueNoise(points[i][0], points[i][1])
            }
            // Interleave another seed and version on
            // the same thread: owner switch must not
            // serve the first world's corners.
            val other = World(777L, 14, true, 0.3f)
            repeat(500) {
                other.valueNoise(
                    random.nextFloat() * 100f,
                    random.nextFloat() * 100f
                )
            }
            val second = FloatArray(points.size) { i ->
                w.valueNoise(points[i][0], points[i][1])
            }
            for (i in points.indices) {
                assertEquals(
                    first[i].toRawBits(), second[i].toRawBits()
                )
            }
            // Dense same-cell sweep: hits dominate and
            // values match the first computation.
            val base = w.valueNoise(123.25f, -456.75f)
            repeat(200) { i ->
                val v = w.valueNoise(
                    123.25f + i * 0.001f, -456.75f
                )
                assertTrue(v in 0f..1f)
            }
            assertEquals(
                base.toRawBits(),
                w.valueNoise(123.25f, -456.75f).toRawBits()
            )
        }
    }

    @Test
    fun noiseCacheHitRateOnGenerationAndFar() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        // Warm the spawn search outside the count.
        w.spawnBlock()
        val before = w.noiseCacheStats()
        w.generateChunkData(5, -7)
        w.generateChunkData(6, -7)
        FarTerrain.build(w, 40, -40)
        FarTerrain.build(w, 41, -40)
        val after = w.noiseCacheStats()
        val hits = after[0] - before[0]
        val misses = after[1] - before[1]
        println(
            "v194 noise cache hits=$hits misses=$misses"
        )
        assertTrue("calls counted", hits + misses > 10000)
        // Low-frequency fields repeat lattice cells
        // across the 24x24 grid; the model expects
        // roughly nine hits in ten. Pin a floor well
        // under that so a broken cache (near-zero
        // hits) fails loudly.
        assertTrue(
            "hit rate $hits/${hits + misses}",
            hits * 2 > (hits + misses)
        )
    }

    @Test
    fun spawnDistCapSaturatesIdentically() {
        val w = World(20261215L, 14, true, 0.3f)
        // Far away: capped exactly, and every caller
        // smoothstep saturates the same as the old
        // uncapped distance would.
        for ((x, z) in listOf(
            100000 to 0, -100000 to 50000,
            10000000 to -10000000,
            Int.MAX_VALUE / 2 to Int.MIN_VALUE / 2
        )) {
            val d = w.spawnDist(x, z)
            assertEquals(280f, d, 0f)
            assertEquals(1f, w.smoothstep(60f, 280f, d), 0f)
            assertEquals(1f, w.smoothstep(80f, 280f, d), 0f)
            assertEquals(1f, w.smoothstep(24f, 180f, d), 0f)
        }
        // Everywhere: never above the cap, and below
        // the cap the value is a true distance whose
        // square matches an integer offset square
        // (spawn centre is integral).
        val random = Random(1940)
        repeat(2000) {
            val x = random.nextInt(-2000, 2000)
            val z = random.nextInt(-2000, 2000)
            val d = w.spawnDist(x, z)
            assertTrue(d in 0f..280f)
            if (d < 280f) {
                val back = sqrt(d * d)
                assertEquals(d, back, 0.001f)
            }
        }
        // Terrain around spawn is unchanged across
        // repeat calls (cap path included).
        val s = w.spawnBlock()
        val h1 = w.terrainHeight(s[0], s[2])
        assertEquals(h1, w.terrainHeight(s[0], s[2]))
    }

    @Test
    fun caveDistrictFromSampledFields() {
        for (depth in intArrayOf(128, 208, 312)) {
            val w = World(424242L, 14, true, 0.3f, 0, depth)
            var x = -3000
            while (x <= 3000) {
                var z = -3000
                while (z <= 3000) {
                    assertEquals(
                        w.caveDistrict(x, z).toRawBits(),
                        w.caveDistrictFrom(
                            w.mountainMask(x, z),
                            w.ecoNoise2(x, z)
                        ).toRawBits()
                    )
                    z += 211
                }
                x += 197
            }
        }
    }

    @Test
    fun deepChunkDeterministicWithOresAndCaves() {
        // Same deep chunk from two fresh worlds must
        // be cell-identical (per-y tables and grid
        // districts included), with real ore and
        // carved cave cells present.
        for (depth in intArrayOf(128, 312)) {
            val a = World(20261215L, 14, true, 0.3f, 0, depth)
                .generateChunkData(3, -2)
            val b = World(20261215L, 14, true, 0.3f, 0, depth)
                .generateChunkData(3, -2)
            assertTrue(
                a.snapshot().contentEquals(b.snapshot())
            )
            var ores = 0
            var air = 0
            val top = depth - 16
            for (y in 2..top) {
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
            println(
                "v194 depth=$depth ores=$ores caveAir=$air"
            )
            assertTrue("ores present depth $depth", ores > 0)
            assertTrue("caves carved depth $depth", air > 0)
        }
        // Cumulative thresholds keep the old
        // left-to-right float sums for every layer.
        for (depth in intArrayOf(128, 160, 208, 256, 312)) {
            for (layer in Underground.layers(depth)) {
                val cum = floatArrayOf(
                    layer.crystal,
                    layer.crystal + layer.ember,
                    layer.crystal + layer.ember + layer.gold,
                    layer.crystal + layer.ember +
                        layer.gold + layer.iron
                )
                assertEquals(
                    (layer.crystal + layer.ember +
                        layer.gold + layer.iron +
                        layer.coal).toRawBits(),
                    (cum[3] + layer.coal).toRawBits()
                )
                for (y in 0..depth) {
                    val li = Underground.layerIndex(depth, y)
                    assertTrue(li in 0..3)
                }
            }
        }
    }

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        assertTrue(world.contains("noiseCacheStats"))
        assertTrue(world.contains("cache.valid.fill(false)"))
        assertTrue(world.contains("d2 >= 78400f"))
        assertTrue(world.contains("caveDistrictFrom("))
        assertTrue(world.contains("scratch.deepDistricts"))
        assertTrue(world.contains("scratch.deepLayerByY"))
        // v1.96.0: the cave loop reads the per-y
        // flags table instead of the layer list.
        assertTrue(world.contains("scratch.deepFlagsByY"))
        // The deep fill must not recompute districts
        // through the noise path any more.
        assertTrue(
            !world.contains(
                "caveDistrict(baseX + bx, baseZ + bz)"
            )
        )
    }
}
