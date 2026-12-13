package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.3.0 exaggerated terrain, giant trees, custom seeds. */
class V13Test {

    @Test
    fun exaggeratedHeightsFarExceedNormal() {
        val normal = World(20261213L, generatorVersion = 2)
        val exaggerated = World(
            20261213L, generatorVersion = 2, exaggerated = true
        )
        var normalMax = 0
        var exaggeratedMax = 0
        var normalSum = 0L
        var exaggeratedSum = 0L
        var count = 0
        for (z in -800..800 step 8) {
            for (x in -800..800 step 8) {
                val n = normal.terrainHeight(x, z)
                val e = exaggerated.terrainHeight(x, z)
                if (n > normalMax) normalMax = n
                if (e > exaggeratedMax) exaggeratedMax = e
                normalSum += n
                exaggeratedSum += e
                count++
            }
        }
        assertTrue("exaggeratedMax=$exaggeratedMax", exaggeratedMax > 90)
        assertTrue(
            "exaggeratedMax=$exaggeratedMax normalMax=$normalMax",
            exaggeratedMax > normalMax + 40
        )
        assertTrue(
            "mean exaggerated=${exaggeratedSum / count} " +
                "normal=${normalSum / count}",
            exaggeratedSum > normalSum + count * 10L
        )
    }

    @Test
    fun legacyFormulaGoldenHeightsUnchanged() {
        // Old saves (generator v1) must keep exact pre-v1.3 terrain.
        val world = World(20261213L)
        assertEquals(18, world.terrainHeight(0, 0))
        assertEquals(17, world.terrainHeight(100, 50))
        assertEquals(18, world.terrainHeight(500, -500))
        assertEquals(13, world.terrainHeight(-789, 12))
    }

    @Test
    fun giantTreesExistAndAreTall() {
        assertTrue(World.giantTrunkHeight(10, 20, exaggerated = true) >= 16)
        assertTrue(World.giantTrunkHeight(10, 20, exaggerated = false) >= 11)
        val world = World(20261213L, generatorVersion = 2, exaggerated = true)
        var tallestLogColumn = 0
        for (cz in -6..6) {
            for (cx in -6..6) {
                world.ensureChunk(cx, cz)
                for (lz in 0 until 16) {
                    for (lx in 0 until 16) {
                        val x = cx * 16 + lx
                        val z = cz * 16 + lz
                        var run = 0
                        for (y in 0..world.chunkTopY(cx, cz)) {
                            if (world.get(x, y, z) == Blocks.LOG) {
                                run++
                                if (run > tallestLogColumn) {
                                    tallestLogColumn = run
                                }
                            } else {
                                run = 0
                            }
                        }
                    }
                }
            }
        }
        assertTrue(
            "tallestLogColumn=$tallestLogColumn", tallestLogColumn >= 14
        )
    }

    @Test
    fun materialMatchesLandform() {
        val world = World(20261213L, generatorVersion = 2, exaggerated = true)
        var plateauCols = 0
        var desertCols = 0
        var snowPeakCols = 0
        for (cz in -24..24 step 2) {
            for (cx in -24..24 step 2) {
                world.ensureChunk(cx, cz)
                for (lz in 0 until 16 step 4) {
                    for (lx in 0 until 16 step 4) {
                        val x = cx * 16 + lx
                        val z = cz * 16 + lz
                        val hi = world.terrainHeight(x, z)
                        if (hi <= World.SEA + 1) continue
                        val top = world.get(x, hi, z)
                        val below = world.get(x, hi - 1, z)
                        if (world.isPlateau(x, z)) {
                            plateauCols++
                            assertNotEquals(
                                "plateau sand at $x,$z", Blocks.SAND, top
                            )
                            assertNotEquals(
                                "plateau sand below at $x,$z",
                                Blocks.SAND, below
                            )
                        }
                        if (world.biomeAt(x, z) == Survival.Biome.DESERT) {
                            desertCols++
                            assertNotEquals(Blocks.GRASS, top)
                            assertNotEquals(Blocks.JUNGLE_GRASS, top)
                        }
                        if (hi >= world.snowLine()) {
                            snowPeakCols++
                            assertEquals(
                                "snow peak top at $x,$z hi=$hi",
                                Blocks.SNOW, top
                            )
                            assertTrue(
                                "snow peak below at $x,$z: $below",
                                below == Blocks.STONE || below == Blocks.ICE
                            )
                        }
                    }
                }
            }
        }
        assertTrue("plateauCols=$plateauCols", plateauCols > 0)
        assertTrue("desertCols=$desertCols", desertCols > 0)
        assertTrue("snowPeakCols=$snowPeakCols", snowPeakCols > 0)
    }

    @Test
    fun humidityDecidesBiome() {
        assertEquals(
            Survival.Biome.JUNGLE,
            Survival.biomeFor(0.9f, 0.9f, 20, World.SEA)
        )
        assertEquals(
            Survival.Biome.DESERT,
            Survival.biomeFor(0.9f, 0.1f, 20, World.SEA)
        )
        assertEquals(
            Survival.Biome.SNOW,
            Survival.biomeFor(0.1f, 0.9f, 20, World.SEA)
        )
        assertEquals(
            Survival.Biome.PLAINS,
            Survival.biomeFor(0.5f, 0.5f, 20, World.SEA)
        )
    }

    @Test
    fun seedParsingStable() {
        // Numeric seeds used as-is.
        assertEquals(12345L, SeedParse.parse("12345") { 7L })
        assertEquals(-99L, SeedParse.parse(" -99 ") { 7L })
        // Blank = random (injected), never crashes.
        assertEquals(424242L, SeedParse.parse("") { 424242L })
        assertEquals(424242L, SeedParse.parse("   ") { 424242L })
        assertEquals(424242L, SeedParse.parse(null) { 424242L })
        // Text seeds: fixed FNV-1a 64 golden values, stable forever.
        assertEquals(5277810872542263412L, SeedParse.hashText("图寻世界"))
        assertEquals(-6615550055289275125L, SeedParse.hashText("hello"))
        assertEquals(
            SeedParse.hashText("图寻世界"),
            SeedParse.parse("图寻世界") { 7L }
        )
        // Same seed = same terrain.
        val a = World(SeedParse.parse("我的世界种子") { 1L }, 2, true)
        val b = World(SeedParse.parse("我的世界种子") { 2L }, 2, true)
        for (z in -200..200 step 37) {
            for (x in -200..200 step 41) {
                assertEquals(a.terrainHeight(x, z), b.terrainHeight(x, z))
            }
        }
    }

    @Test
    fun seedAndGeneratorSurviveMetaRoundTrip() {
        val meta = SaveMeta(
            name = "夸张世界", seed = 5277810872542263412L,
            generatorVersion = 2, exaggerated = true
        )
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(meta.seed, decoded.seed)
        assertEquals(2, decoded.generatorVersion)
        assertTrue(decoded.exaggerated)
        // Old meta without the fields defaults to legacy generator.
        val old = SaveStore.decodeMeta("name=老世界\nseed=123\n")
        assertEquals(123L, old.seed)
        assertEquals(1, old.generatorVersion)
        assertEquals(false, old.exaggerated)
    }
}
