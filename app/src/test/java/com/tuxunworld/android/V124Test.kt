package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.24.0 gameplay batch: swimming, flowing water triggers,
 * hardness/cracks, exaggeration slider, rainforest, MSAA and
 * lighting tiers, minimap span and fullscreen-map math.
 */
class V124Test {

    private class Grid {
        val map = HashMap<Triple<Int, Int, Int>, Int>()
        fun set(x: Int, y: Int, z: Int, b: Int) {
            map[Triple(x, y, z)] = b
        }
        fun get(x: Int, y: Int, z: Int): Int =
            map[Triple(x, y, z)] ?: Blocks.AIR
        fun floor(y: Int, range: IntRange = -4..4) {
            for (x in range) for (z in range) set(x, y, z, Blocks.STONE)
        }
        fun apply(changes: List<IntArray>) {
            for (c in changes) set(c[0], c[1], c[2], c[3])
        }
    }

    @Test
    fun swimThreeStates() {
        assertTrue(Swim.targetVy(true, false, true) < 0f)
        assertTrue(Swim.targetVy(false, true, true) > 3f)
        assertTrue(Swim.targetVy(false, false, true) > 0f)
        assertTrue(
            Swim.targetVy(false, false, false) <
                Swim.targetVy(false, false, true)
        )
    }

    @Test
    fun waterLevelsAndSurface() {
        assertEquals(8, WaterFlow.level(Blocks.WATER))
        assertEquals(8, WaterFlow.level(Blocks.WATERFALL))
        assertEquals(1, WaterFlow.level(Blocks.FLOW_WATER_1))
        assertEquals(7, WaterFlow.level(Blocks.FLOW_WATER_7))
        assertEquals(0, WaterFlow.level(Blocks.STONE))
        assertTrue(WaterFlow.isWater(WaterFlow.blockForLevel(3)))
        assertEquals(110, WaterFlow.blockForLevel(5))
        assertEquals(Blocks.AIR, WaterFlow.blockForLevel(0))
        assertTrue(
            WaterFlow.surfaceHeight(Blocks.WATER) in 0.8f..0.95f
        )
        assertTrue(
            WaterFlow.surfaceHeight(WaterFlow.blockForLevel(1)) <
                WaterFlow.surfaceHeight(WaterFlow.blockForLevel(7))
        )
        // Flow cells are terrain-only: never bag items, drop source.
        assertFalse(WaterFlow.blockForLevel(3).toInt() in Blocks.PLACEABLE)
        assertEquals(
            Blocks.WATER.toInt(), Blocks.baseItem(WaterFlow.blockForLevel(3))
        )
        assertFalse(Blocks.isSolid(WaterFlow.blockForLevel(3)))
        assertTrue(Blocks.isTransparent(WaterFlow.blockForLevel(3)))
    }

    @Test
    fun damBreakSpreadsAndThins() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, Blocks.WATER)
        val changes = WaterFlow.step(0, 10, 0, g::get)
        assertEquals(4, changes.size)
        for (c in changes) {
            assertEquals(WaterFlow.blockForLevel(7).toInt(), c[3])
        }
        g.apply(changes)
        // The new ring spreads one level thinner.
        val next = WaterFlow.step(1, 10, 0, g::get)
        assertTrue(next.isNotEmpty())
        assertTrue(next.all { it[3] == WaterFlow.blockForLevel(6).toInt() })
    }

    @Test
    fun blockedStreamRetreats() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, WaterFlow.blockForLevel(4))
        // No supply anywhere: retreats one level per step to air.
        var lvl = 4
        while (lvl > 0) {
            val changes = WaterFlow.step(0, 10, 0, g::get)
            assertEquals(1, changes.size)
            g.apply(changes)
            lvl--
            assertEquals(lvl, WaterFlow.level(g.get(0, 10, 0)))
        }
    }

    @Test
    fun waterFallsBeforeSpreading() {
        val g = Grid()
        g.set(0, 20, 0, Blocks.WATER)
        val changes = WaterFlow.step(0, 20, 0, g::get)
        assertEquals(1, changes.size)
        assertEquals(19, changes[0][1])
        assertEquals(WaterFlow.blockForLevel(7).toInt(), changes[0][3])
    }

    @Test
    fun waterfallCutCollapses() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, Blocks.WATERFALL)
        val changes = WaterFlow.step(0, 10, 0, g::get)
        assertEquals(1, changes.size)
        assertEquals(WaterFlow.blockForLevel(7).toInt(), changes[0][3])
        // Fed from above: curtain stays.
        val g2 = Grid()
        g2.floor(9)
        g2.set(0, 10, 0, Blocks.WATERFALL)
        g2.set(0, 11, 0, Blocks.WATERFALL)
        val fed = WaterFlow.step(0, 10, 0, g2::get)
        assertTrue(fed.none { it[0] == 0 && it[1] == 10 && it[2] == 0 })
    }

    @Test
    fun trickleStopsAndBudgetCaps() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, WaterFlow.blockForLevel(2))
        g.set(1, 10, 0, Blocks.FLOW_WATER_1)
        // Level 1 at the end of a gradient does not
        // spread further (v3.7.0 levelling: a level-1
        // cell beside a source fills up instead).
        assertTrue(WaterFlow.step(1, 10, 0, g::get).isEmpty())
        assertTrue(WaterFlow.EVENT_BUDGET in 128..4096)
        assertTrue(WaterFlow.TICK_CELLS in 16..512)
    }

    @Test
    fun hardnessAndTools() {
        assertTrue(Blocks.hardness(Blocks.FLOWER) < 0.5f)
        assertTrue(Blocks.hardness(Blocks.DIRT) in 0.5f..1.2f)
        assertTrue(Blocks.hardness(Blocks.LOG) > Blocks.hardness(Blocks.DIRT))
        assertTrue(Blocks.hardness(Blocks.STONE) > Blocks.hardness(Blocks.LOG))
        assertTrue(
            Blocks.hardness(Blocks.CRYSTAL) >
                Blocks.hardness(Blocks.STONE)
        )
        assertTrue(Blocks.hardness(Blocks.BEDROCK) > 100f)
        // Right tool fast, wrong tool near bare hands, tiers ascend.
        assertTrue(Items.digMultiplier(Items.STONE_PICK, Blocks.STONE) > 3f)
        assertEquals(
            1f, Items.digMultiplier(Items.STONE_AXE, Blocks.STONE), 0.001f
        )
        assertTrue(
            Items.digMultiplier(Items.IRON_PICK, Blocks.STONE) >
                Items.digMultiplier(Items.STONE_PICK, Blocks.STONE)
        )
        assertTrue(Items.describe(Items.STONE_PICK).isNotEmpty())
        assertTrue(Items.describe(Blocks.STONE.toInt()).isNotEmpty())
    }

    @Test
    fun cracksGrowWithProgress() {
        assertEquals(24, DigCracks.segmentTotal())
        var prevStage = -1
        var prevCount = -1
        for (i in 0..20) {
            val p = i / 20f
            val stage = DigCracks.stage(p)
            val count = DigCracks.segmentCount(p)
            assertTrue(stage >= prevStage)
            assertTrue(count >= prevCount)
            prevStage = stage
            prevCount = count
        }
        assertEquals(0, DigCracks.segmentCount(0f))
        assertEquals(24, DigCracks.segmentCount(1f))
        assertTrue(DigCracks.stage(0.99f) >= 8)
    }

    @Test
    fun exaggerationSliderAndFactors() {
        assertEquals(0.3f, TerrainScale.DEFAULT_LEVEL, 0.001f)
        assertEquals(0.1f, TerrainScale.clampLevel(0.01f), 0.001f)
        assertEquals(10f, TerrainScale.clampLevel(99f), 0.001f)
        assertEquals(
            TerrainScale.DEFAULT_LEVEL,
            TerrainScale.clampLevel(Float.NaN), 0.001f
        )
        val levels = floatArrayOf(0.1f, 0.3f, 1f, 3f, 10f)
        var prev = -1f
        for (level in levels) {
            val f = TerrainScale.factor(level)
            assertTrue(f > prev)
            prev = f
            val round = TerrainScale.sliderToLevel(
                TerrainScale.levelToSlider(level)
            )
            assertEquals(level, round, level * 0.02f + 0.01f)
        }
        assertEquals(1f, TerrainScale.factor(0.3f), 0.001f)
        assertTrue(TerrainScale.factor(0.1f) > 0.2f)
        assertTrue(TerrainScale.factor(10f) <= 3.21f)
    }

    @Test
    fun exaggerationHeightsGrowWithLevel() {
        fun sampledMax(level: Float): Int {
            var best = Int.MIN_VALUE
            for (seed in longArrayOf(20261213L, 424242L, 777L)) {
                val w = World(seed, 8, true, level)
                var x = -640
                while (x <= 640) {
                    var z = -640
                    while (z <= 640) {
                        val h = w.terrainHeight(x, z)
                        if (h > best) best = h
                        z += 16
                    }
                    x += 16
                }
            }
            return best
        }
        val low = sampledMax(0.1f)
        val mid = sampledMax(0.3f)
        val high = sampledMax(10f)
        assertTrue("low=$low mid=$mid", mid > low)
        assertTrue("mid=$mid high=$high", high > mid)
    }

    @Test
    fun rainforestBiomeRules() {
        assertEquals(
            Survival.Biome.RAINFOREST,
            Survival.biomeForV8(0.8f, 0.9f, 40, World.SEA, 90)
        )
        assertEquals(
            Survival.Biome.JUNGLE,
            Survival.biomeForV8(0.6f, 0.6f, 40, World.SEA, 90)
        )
        assertEquals(
            Survival.Biome.DESERT,
            Survival.biomeForV8(0.9f, 0.2f, 40, World.SEA, 90)
        )
        // Old formula unchanged for old saves (no rainforest).
        assertTrue(
            Survival.biomeFor(0.8f, 0.9f, 40, World.SEA) !=
                Survival.Biome.RAINFOREST
        )
        // New blocks are real bag items with names and tiles.
        for (b in listOf(
            Blocks.VINE, Blocks.RAIN_GRASS,
            Blocks.BIG_LEAF, Blocks.RAIN_FLOWER
        )) {
            assertTrue(b.toInt() in Blocks.PLACEABLE)
            assertTrue(Blocks.NAMES.containsKey(b))
        }
        assertEquals(19, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
    }

    @Test
    fun rainforestSurfaceMaterials() {
        // Find rainforest columns in a v8 world and check the
        // surface never uses sand/snow/cactus there.
        val w = World(20261213L, 8, true, 0.3f)
        var found = 0
        var x = -1200
        while (x <= 1200 && found < 24) {
            var z = -1200
            while (z <= 1200 && found < 24) {
                if (w.biomeAt(x, z) == Survival.Biome.RAINFOREST) {
                    val h = w.terrainHeight(x, z)
                    if (h > World.SEA + 1) {
                        w.ensureChunk(w.chunkXOf(x), w.chunkZOf(z))
                        val top = w.topBlockAt(x, z)
                        assertTrue(
                            "top=$top at $x,$z",
                            top != Blocks.SAND && top != Blocks.SNOW &&
                                top != Blocks.CACTUS
                        )
                        found++
                    }
                }
                z += 24
            }
            x += 24
        }
        assertTrue("rainforest columns found=$found", found > 0)
    }

    @Test
    fun msaaAndLightingTiers() {
        assertEquals(2, Perf.msaaSamples(Perf.DEFAULT_MSAA_INDEX))
        assertEquals(0, Perf.msaaSamples(0))
        assertEquals(4, Perf.msaaSamples(2))
        assertEquals(0, Perf.nextMsaaIndex(2))
        assertEquals(1, Perf.DEFAULT_LIGHTING_INDEX)
        assertEquals(0f, Perf.lightingAo(0), 0.001f)
        assertTrue(Perf.lightingAo(1) > 0f)
        assertTrue(Perf.lightingAo(2) > Perf.lightingAo(1))
        assertEquals(0, Perf.nextLightingIndex(2))
        // AO factor: open corner full, crowded corner darkest.
        val saved = ChunkMesher.aoStrength
        try {
            ChunkMesher.aoStrength = Perf.lightingAo(1)
            assertEquals(1f, ChunkMesher.aoFactor(false, false, false), 0.001f)
            assertTrue(ChunkMesher.aoFactor(true, false, false) < 1f)
            assertTrue(
                ChunkMesher.aoFactor(true, true, true) <
                    ChunkMesher.aoFactor(true, false, false)
            )
            ChunkMesher.aoStrength = 0f
            assertEquals(1f, ChunkMesher.aoFactor(true, true, true), 0.001f)
        } finally {
            ChunkMesher.aoStrength = saved
        }
    }

    @Test
    fun minimapSpanAndMapMath() {
        assertEquals(3, Minimap.STEP)
        assertEquals(96, Minimap.WORLD_RADIUS)
        assertEquals(
            Minimap.RADIUS, Minimap.cellForOffset(0)
        )
        assertEquals(
            Minimap.SIZE - 1, Minimap.cellForOffset(Minimap.WORLD_RADIUS)
        )
        assertEquals(
            0, Minimap.markerCell(-100000, 0)
        )
        assertEquals(
            MapView.MIN_SCALE, MapView.clampScale(0.001f), 0.001f
        )
        assertEquals(
            MapView.MAX_SCALE, MapView.clampScale(99f), 0.001f
        )
        assertTrue(MapView.cellBlocks(MapView.MIN_SCALE) >= 32)
        assertEquals(2, MapView.cellBlocks(3f)) // 5px floor v1.73.0
        assertTrue(MapView.spanBlocks(1080, MapView.MIN_SCALE) > 10000)
    }

    @Test
    fun saveMetaLevelRoundTrip() {
        val meta = SaveMeta()
        meta.exaggeratedLevel = 2.5f
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(2.5f, decoded.exaggeratedLevel, 0.001f)
        // Old meta without the field defaults to 0.3.
        val old = SaveStore.decodeMeta("name=old\nseed=1\n")
        assertEquals(0.3f, old.exaggeratedLevel, 0.001f)
    }
}
