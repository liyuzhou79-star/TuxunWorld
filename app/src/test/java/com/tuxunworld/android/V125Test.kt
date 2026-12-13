package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.25.0 ecosystem batch: fifteen new biomes with planned shares,
 * snow accumulation, 3D plants, wider falls, slope banding,
 * brightness calibration and denser fauna.
 */
class V125Test {

    private fun v9(
        temp: Float, hum: Float, height: Int = 60,
        nEco: Float = 0.5f, nEco2: Float = 0.2f, nRare: Float = 0.5f,
        exK: Float = 1f
    ): Survival.Biome = Survival.biomeForV9(
        temp, hum, height, World.SEA, 88, nEco, nEco2, nRare, exK
    )

    @Test
    fun eachEcosystemReachable() {
        assertEquals(
            Survival.Biome.VOLCANO,
            v9(0.6f, 0.5f, nRare = 0.95f)
        )
        assertEquals(
            Survival.Biome.GLACIER,
            v9(0.2f, 0.5f, height = 120, nEco = 0.8f)
        )
        assertEquals(
            Survival.Biome.MUSHROOM_ISLE,
            v9(0.55f, 0.75f, height = World.SEA, nRare = 0.95f)
        )
        assertEquals(
            Survival.Biome.REEF,
            v9(0.65f, 0.65f, height = World.SEA, nEco = 0.8f)
        )
        assertEquals(
            Survival.Biome.MANGROVE,
            v9(0.65f, 0.7f, height = World.SEA, nEco = 0.2f, nEco2 = 0.8f)
        )
        assertEquals(
            Survival.Biome.CANYON,
            v9(0.55f, 0.5f, height = 70, nEco2 = 0.5f)
        )
        assertEquals(
            Survival.Biome.STONE_FOREST,
            v9(0.55f, 0.5f, nEco = 0.95f)
        )
        assertEquals(
            Survival.Biome.OASIS,
            v9(0.8f, 0.5f, nEco2 = 0.9f)
        )
        assertEquals(
            Survival.Biome.BAMBOO,
            v9(0.6f, 0.65f, nEco = 0.7f)
        )
        assertEquals(
            Survival.Biome.MEADOW,
            v9(0.5f, 0.5f, height = 75, nEco = 0.7f, nEco2 = 0.2f)
        )
        assertEquals(
            Survival.Biome.WETLAND,
            v9(0.5f, 0.8f, height = World.SEA + 4, nEco = 0.45f)
        )
        assertEquals(
            Survival.Biome.CHERRY,
            v9(0.5f, 0.55f, nEco = 0.2f, nEco2 = 0.2f)
        )
        assertEquals(
            Survival.Biome.MAPLE,
            v9(0.46f, 0.55f, nEco = 0.45f, nEco2 = 0.8f)
        )
        // Cave/stalactite are underground overlays, never surface.
        for (temp in listOf(0.1f, 0.5f, 0.9f)) {
            for (hum in listOf(0.1f, 0.5f, 0.9f)) {
                val b = v9(temp, hum, nEco = 0.9f, nEco2 = 0.5f, nRare = 0.99f)
                assertTrue(b != Survival.Biome.CAVE)
                assertTrue(b != Survival.Biome.STALACTITE)
            }
        }
    }

    @Test
    fun compatibilityMatrix() {
        assertFalse(
            Survival.biomesCompatible(
                Survival.Biome.GLACIER, Survival.Biome.RAINFOREST
            )
        )
        assertFalse(
            Survival.biomesCompatible(
                Survival.Biome.DESERT, Survival.Biome.WETLAND
            )
        )
        assertFalse(
            Survival.biomesCompatible(
                Survival.Biome.GLACIER, Survival.Biome.VOLCANO
            )
        )
        assertTrue(
            Survival.biomesCompatible(
                Survival.Biome.CHERRY, Survival.Biome.MAPLE
            )
        )
        assertTrue(
            Survival.biomesCompatible(
                Survival.Biome.PLAINS, Survival.Biome.PLAINS
            )
        )
    }

    @Test
    fun sampledSharesAndAdjacency() {
        // Calibrated against BIOME_PLAN_SHARE with wide tolerance:
        // plains carries the forest share (trees, not a biome),
        // snow+glacier+meadow carry the mountain share.
        val counts = HashMap<Survival.Biome, Int>()
        var total = 0
        var incompatible = 0
        var pairs = 0
        for (seed in listOf(42L, 777L)) {
            val w = World(seed, 9, true, 0.3f)
            var prev: Survival.Biome? = null
            for (x in -1200..1200 step 24) {
                for (z in -1200..1200 step 24) {
                    val b = w.biomeAt(x, z)
                    counts[b] = (counts[b] ?: 0) + 1
                    total++
                    if (prev != null) {
                        pairs++
                        if (!Survival.biomesCompatible(prev, b)) {
                            incompatible++
                        }
                    }
                    prev = b
                }
            }
        }
        fun share(b: Survival.Biome): Double =
            (counts[b] ?: 0) * 100.0 / total
        assertTrue("plains ${share(Survival.Biome.PLAINS)}",
            share(Survival.Biome.PLAINS) in 24.0..46.0)
        assertTrue("desert", share(Survival.Biome.DESERT) in 4.0..14.0)
        assertTrue("rainforest",
            share(Survival.Biome.RAINFOREST) in 1.5..8.0)
        assertTrue("volcano rare",
            share(Survival.Biome.VOLCANO) in 0.5..4.0)
        assertTrue("mushroom rarest",
            share(Survival.Biome.MUSHROOM_ISLE) < 1.0)
        assertTrue("cherry present", share(Survival.Biome.CHERRY) > 0.8)
        assertTrue("maple present", share(Survival.Biome.MAPLE) > 0.8)
        assertTrue("bamboo present", share(Survival.Biome.BAMBOO) > 0.8)
        assertTrue("canyon present", share(Survival.Biome.CANYON) > 0.8)
        assertTrue("stone present",
            share(Survival.Biome.STONE_FOREST) > 0.3)
        assertTrue("incompatible adjacency rare",
            incompatible * 100.0 / pairs < 1.0)
    }

    @Test
    fun exaggerationScalesHeightAndRareBiomes() {
        fun stats(level: Float): Pair<Int, Double> {
            var maxH = 0
            var rare = 0
            var total = 0
            val w = World(42L, 9, true, level)
            for (x in -1200..1200 step 24) {
                for (z in -1200..1200 step 24) {
                    val h = w.terrainHeight(x, z)
                    if (h > maxH) maxH = h
                    val b = w.biomeAt(x, z)
                    if (b == Survival.Biome.CANYON ||
                        b == Survival.Biome.VOLCANO ||
                        b == Survival.Biome.STONE_FOREST
                    ) {
                        rare++
                    }
                    total++
                }
            }
            return maxH to rare * 100.0 / total
        }
        val gentle = stats(0.1f)
        val normal = stats(0.3f)
        val wild = stats(10f)
        assertTrue(gentle.first < normal.first)
        assertTrue(normal.first < wild.first)
        assertTrue("canyon/volcano/stone grow with level",
            wild.second > gentle.second)
    }

    @Test
    fun oldGeneratorFormulasFrozen() {
        // v8 world keeps rainforest rule and no v9 biomes.
        val w8 = World(42L, 8, true, 0.3f)
        for (x in -600..600 step 40) {
            for (z in -600..600 step 40) {
                val b = w8.biomeAt(x, z)
                assertTrue(
                    b == Survival.Biome.PLAINS ||
                        b == Survival.Biome.DESERT ||
                        b == Survival.Biome.SNOW ||
                        b == Survival.Biome.JUNGLE ||
                        b == Survival.Biome.RAINFOREST
                )
            }
        }
        // Save clamp now allows v9, still floors at v1.
        val meta = SaveStore.decodeMeta("generatorVersion=99\n")
        assertEquals(9, meta.generatorVersion)
    }

    @Test
    fun snowSettleAndMelt() {
        assertEquals(
            Blocks.SNOW_LAYER,
            SnowCover.settle(Blocks.AIR, Blocks.GRASS)
        )
        assertEquals(
            Blocks.SNOW_LAYER,
            SnowCover.settle(Blocks.AIR, Blocks.LEAVES)
        )
        assertEquals(
            Blocks.SNOW,
            SnowCover.settle(Blocks.SNOW_LAYER, Blocks.GRASS)
        )
        assertEquals(
            Blocks.SNOW_LAYER,
            SnowCover.settle(Blocks.AIR, Blocks.SNOW)
        )
        assertNull(SnowCover.settle(Blocks.AIR, Blocks.SAND))
        assertEquals(
            Blocks.AIR,
            SnowCover.melt(Blocks.SNOW_LAYER, Blocks.GRASS)
        )
        assertEquals(
            Blocks.SNOW_LAYER,
            SnowCover.melt(Blocks.SNOW, Blocks.LEAVES)
        )
        assertNull(SnowCover.melt(Blocks.SNOW, Blocks.STONE))
        assertFalse(SnowCover.canSettle(Survival.Biome.DESERT))
        assertFalse(SnowCover.canSettle(Survival.Biome.VOLCANO))
        assertTrue(SnowCover.canSettle(Survival.Biome.SNOW))
        assertTrue(SnowCover.SAMPLES_PER_TICK <= 32)
    }

    @Test
    fun plantsAreModelledNotCubes() {
        for (b in listOf(
            Blocks.FLOWER, Blocks.FLOWER_YELLOW, Blocks.FLOWER_BLUE,
            Blocks.GRASS_TUFT, Blocks.MUSHROOM_RED, Blocks.DEAD_BUSH,
            Blocks.BAMBOO, Blocks.CORAL_PINK, Blocks.STALACTITE
        )) {
            assertTrue(Blocks.isShape(b))
            assertFalse(Blocks.isSolid(b))
            assertTrue(Blocks.shapeBoxes(b).size >= 2)
        }
        assertTrue(Blocks.isShape(Blocks.SNOW_LAYER))
        assertFalse(Blocks.isSolid(Blocks.SNOW_LAYER))
        // New terrain-only blocks never enter the bag.
        for (b in listOf(
            Blocks.CORAL_PINK, Blocks.CORAL_ORANGE, Blocks.STALACTITE,
            Blocks.MAPLE_LEAVES, Blocks.MANGROVE_ROOT,
            Blocks.BASALT, Blocks.SNOW_LAYER, Blocks.MUSHROOM_CAP,
            Blocks.MYCELIUM
        )) {
            assertFalse(Blocks.PLACEABLE.contains(b.toInt()))
            assertTrue(Blocks.NAMES.containsKey(b))
        }
        assertTrue(Blocks.PLACEABLE.contains(Blocks.CHERRY_LEAVES.toInt()))
        assertTrue(Blocks.PLACEABLE.contains(Blocks.BAMBOO.toInt()))
        assertEquals(151, NativeUi.LABELS.size)
    }

    @Test
    fun brightnessCalibration() {
        assertEquals(3, Perf.BRIGHTNESS_LABELS.size)
        assertTrue(
            Perf.brightnessFactor(0) < Perf.brightnessFactor(1)
        )
        assertTrue(
            Perf.brightnessFactor(1) < Perf.brightnessFactor(2)
        )
        assertEquals(1, Perf.nextBrightnessIndex(0))
        assertEquals(0, Perf.nextBrightnessIndex(2))
    }

    @Test
    fun faunaDensityAndBiomeTable() {
        assertTrue(Animals.MAX_ANIMALS >= 12)
        assertTrue(Survival.MAX_MONSTERS >= 8)
        assertTrue(Animals.SPAWN_CANDIDATES >= 4)
        assertEquals(
            Animals.CRAB,
            Animals.kindFor(Survival.Biome.MANGROVE, 0.2f)
        )
        assertEquals(
            Animals.RABBIT,
            Animals.kindFor(Survival.Biome.DESERT, 0.2f)
        )
        assertEquals(
            Animals.GOAT,
            Animals.kindFor(Survival.Biome.MEADOW, 0.2f)
        )
        assertEquals(
            Animals.PARROT,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.2f)
        )
        assertFalse(Animals.canSpawnIn(Survival.Biome.VOLCANO))
        assertTrue(Animals.canSpawnIn(Survival.Biome.DESERT))
        assertTrue(Animals.canSpawnIn(Survival.Biome.SNOW))
        assertTrue(Animals.herdSize(Animals.SHEEP, 0.1f) == 3)
        assertTrue(Animals.spawnsPerMinute(0.5f) > 20f)
    }
}
