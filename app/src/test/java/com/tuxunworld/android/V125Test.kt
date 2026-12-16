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
        // v9 boost: gentle low end, wild top end; v8 frozen.
        assertEquals(1f, TerrainScale.factorV9(0.3f), 0.001f)
        assertTrue(TerrainScale.factorV9(10f) > 5f)
        assertTrue(TerrainScale.factor(10f) <= 3.21f)
        assertTrue(
            TerrainScale.factorV9(0.1f) < TerrainScale.factorV9(0.3f)
        )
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
        // Save clamp now allows v13, still floors at v1.
        val meta = SaveStore.decodeMeta("generatorVersion=99\n")
        assertEquals(51, meta.generatorVersion)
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
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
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
    fun digUiVanishRegressionAndDigSpeed() {
        // Crack buffer capacity: 24 edges + 2 verts per segment
        // must fit the (24+48)*6 highlight buffer at full progress.
        val maxCracks = DigCracks.segmentCount(1f)
        assertTrue(maxCracks in 20..24)
        assertTrue(24 + maxCracks * 2 <= 24 + 48)
        assertEquals(0, DigCracks.segmentCount(0f))
        // Creative dig speed: normal rhythm default, instant opt-in.
        assertEquals(0, Perf.DEFAULT_DIG_SPEED_INDEX)
        assertTrue(Perf.creativeDigSeconds(0) in 0.2f..0.4f)
        assertTrue(Perf.creativeDigSeconds(1) < 0.05f)
        assertTrue(Perf.digCooldownSeconds(0, true) >= 0.15f)
        assertTrue(Perf.digCooldownSeconds(1, true) < 0.1f)
        assertTrue(Perf.digCooldownSeconds(0, false) > 0f)
        assertEquals(1, Perf.nextDigSpeedIndex(0))
        assertEquals(0, Perf.nextDigSpeedIndex(1))
    }

    @Test
    fun mapGridBoundedAndMarkerSave() {
        // 4127-block span on a 2400px screen: bounded sample grid.
        val scale = 2400f / 4127f
        // v5.6.0 finer cells (4px floor): render
        // cols still coerce to MAX_GRID.
        assertTrue(
            MapView.gridCells(2400, scale) <=
                MapView.MAX_GRID + 8
        )
        assertTrue(MapView.cellBlocks(scale) >= 8)
        assertTrue(MapView.MAX_VILLAGE_MARKERS <= 160)
        assertEquals("樱花林", MapView.biomeName(
            Survival.Biome.CHERRY, World.SEA + 5
        ))
        assertEquals("深海", MapView.biomeName(
            Survival.Biome.PLAINS, World.SEA - 10
        ))
        // Marker persists in save meta; old saves load unmarked.
        val meta = SaveMeta(
            name = "t", seed = 1L, updatedAt = 0L,
            px = 0f, py = 0f, pz = 0f, yaw = 0f, pitch = 0f,
            timeOfDay = 0f, fly = false, selected = 0,
            inventory = "", creative = false, hotbar = "",
            hasMapMarker = true, mapMarkerX = 123f, mapMarkerZ = -456f
        )
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertTrue(decoded.hasMapMarker)
        assertEquals(123f, decoded.mapMarkerX, 0.01f)
        assertEquals(-456f, decoded.mapMarkerZ, 0.01f)
        assertFalse(
            SaveStore.decodeMeta("name=old\n").hasMapMarker
        )
    }

    @Test
    fun faunaDensityAndBiomeTable() {
        assertTrue(Animals.MAX_ANIMALS >= 12)
        assertTrue(Survival.MAX_MONSTERS >= 8)
        assertTrue(Animals.SPAWN_CANDIDATES >= 4)
        assertEquals(
            Animals.MANGROVE_MUDSKIPPER, // v1.61.0 mudskipper took <0.35
            Animals.kindFor(Survival.Biome.MANGROVE, 0.2f)
        )
        assertEquals(
            Animals.DUNE_FENNEC, // v1.67.0 camel took <0.35
            Animals.kindFor(Survival.Biome.DESERT, 0.55f)
        )
        assertEquals(
            Animals.MARMOT,
            Animals.kindFor(Survival.Biome.MEADOW, 0.5f) // marmot, pika took <0.35 in v1.63.0
        )
        assertEquals(
            Animals.MOSS_SLOTH, // v1.67.0 toucan took <0.35
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.6f)
        )
        assertTrue(Animals.canSpawnIn(Survival.Biome.VOLCANO)) // v1.38.0 lava beast
        assertTrue(Animals.canSpawnIn(Survival.Biome.DESERT))
        assertTrue(Animals.canSpawnIn(Survival.Biome.SNOW))
        assertTrue(Animals.herdSize(Animals.SHEEP, 0.1f) >= 3)
        assertTrue(Animals.spawnsPerMinute(0.5f) > 20f)
    }
}
