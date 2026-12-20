package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v5.6.0 ecology big version + frame/map fusion
 * (generator v28, new saves only): 28 tree
 * families, glowing understory, stumps/fallen
 * logs/saplings, snow share down, elevation
 * discipline, 200k/30k map, mansion findable,
 * highlight hit/overlay/immediate, p95 slice.
 */
class V560Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun twentyEightFamiliesDiverse() {
        val fams = Nature28.FAMILIES
        assertEquals(28, fams.size)
        assertEquals(28, fams.map { it.biome }.toSet().size)
        assertTrue(
            fams.map { it.shape }.toSet().size >= 10
        )
        assertTrue(
            fams.map { it.understory }.toSet().size >= 10
        )
        assertTrue(fams.count { it.glow > 0f } >= 5)
        assertTrue(fams.count { it.vine } >= 3)
        assertTrue(fams.count { it.snowCap } >= 3)
        // Underground/reef keep their own flora.
        for (b in listOf(
            Survival.Biome.CAVE,
            Survival.Biome.STALACTITE,
            Survival.Biome.CRYSTAL_CAVE,
            Survival.Biome.REEF
        )) {
            assertTrue(fams.none { it.biome == b })
        }
        // Every other biome has exactly one family.
        for (b in Survival.Biome.values()) {
            if (b == Survival.Biome.CAVE ||
                b == Survival.Biome.STALACTITE ||
                b == Survival.Biome.CRYSTAL_CAVE ||
                b == Survival.Biome.REEF
            ) {
                continue
            }
            assertEquals(b, Nature28.familyOf(b).biome)
        }
    }

    @Test
    fun morphologyCausedByAgeAndClimate() {
        val oak = Nature28.familyOf(
            Survival.Biome.OAK_FOREST
        )
        assertEquals(0, Nature28.ageClass(0.05f))
        assertEquals(1, Nature28.ageClass(0.5f))
        assertEquals(2, Nature28.ageClass(0.95f))
        assertTrue(
            Nature28.trunkHeight(oak, 0, 1f, 1f, 0, 0.5f) <= 2
        )
        assertTrue(
            Nature28.trunkHeight(oak, 2, 0.8f, 0.8f, 0, 0.5f) >=
                Nature28.trunkHeight(oak, 1, 0.8f, 0.8f, 0, 0.5f)
        )
        assertTrue(
            Nature28.trunkHeight(oak, 1, 1f, 1f, 0, 0.5f) >=
                Nature28.trunkHeight(oak, 1, 0f, 0f, 3, 0.5f)
        )
        assertTrue(
            Nature28.canopyRadius(oak, 2, 0.9f) >
                Nature28.canopyRadius(oak, 0, 0.9f)
        )
        // Forest floor causes: wet shade rots, dry
        // sun steep keeps standing; all bounded.
        assertTrue(
            Nature28.fallenChance(1f, 0f, 0) >
                Nature28.fallenChance(0f, 1f, 0)
        )
        assertEquals(0f, Nature28.fallenChance(1f, 0f, 3), 0f)
        assertTrue(Nature28.fallenChance(1f, 0f, 0) <= 0.008f)
        assertTrue(
            Nature28.stumpChance(1f, 0f) >
                Nature28.stumpChance(0f, 1f)
        )
        assertTrue(Nature28.stumpChance(1f, 0f) <= 0.006f)
        assertEquals(0f, Nature28.saplingChance(1f, 0), 0f)
        assertTrue(
            Nature28.saplingChance(1f, 2) >
                Nature28.saplingChance(1f, 1)
        )
    }

    @Test
    fun newBlocksWired() {
        assertEquals("荧光花", Blocks.NAMES[Blocks.GLOW_BLOOM])
        assertEquals(
            "荧光菇", Blocks.NAMES[Blocks.GLOW_MUSHROOM]
        )
        assertEquals("树苗", Blocks.NAMES[Blocks.TREE_SAPLING])
        assertEquals("树桩", Blocks.NAMES[Blocks.STUMP])
        assertEquals(
            Blocks.FLOWER, Blocks.baseItem(Blocks.GLOW_BLOOM)
        )
        assertEquals(
            Blocks.LOG, Blocks.baseItem(Blocks.STUMP)
        )
        assertTrue(Blocks.isGroundCover(Blocks.GLOW_BLOOM))
        assertTrue(Blocks.isGroundCover(Blocks.GLOW_MUSHROOM))
        assertTrue(Blocks.isGroundCover(Blocks.TREE_SAPLING))
        assertTrue(Blocks.isShape(Blocks.STUMP))
        assertFalse(Blocks.isSolid(Blocks.GLOW_BLOOM))
        assertEquals(6, Lighting.emission(Blocks.GLOW_BLOOM))
        assertEquals(
            8, Lighting.emission(Blocks.GLOW_MUSHROOM)
        )
        assertTrue(
            Textures.CUTOUT_TILES.containsAll(
                listOf(139, 140, 141)
            )
        )
        assertEquals(139, Textures.tileFor(Blocks.GLOW_BLOOM, 0))
        assertEquals(
            140, Textures.tileFor(Blocks.GLOW_MUSHROOM, 0)
        )
        assertEquals(
            141, Textures.tileFor(Blocks.TREE_SAPLING, 0)
        )
        val renderer = src("Renderer.kt")
        // LUT era (v6.499.0): only fallback shaders
        // still compare cutTile == 141 (3 left).
        assertEquals(
            3,
            renderer.split("cutTile == 141").size - 1
        )
        assertTrue(src("World.kt").contains("plantFamilyTree("))
        assertTrue(src("World.kt").contains("stampEcology28("))
    }

    @Test
    fun snowDownAndElevationDiscipline() {
        assertTrue(
            Ecology32.v28Adjust(Survival.Biome.SNOW) > 0f
        )
        assertTrue(
            Ecology32.v28Adjust(Survival.Biome.GLACIER) > 0f
        )
        val flower = Ecology32.LAND.first {
            it.biome == Survival.Biome.FLOWER_PLAINS
        }
        val meadow = Ecology32.LAND.maxByOrNull {
            if (it.biome == Survival.Biome.MEADOW) {
                it.elevC
            } else {
                0f
            }
        }!!
        assertTrue(
            Ecology32.v28ElevAdjust(flower, 0.95f) >
                Ecology32.v28ElevAdjust(flower, 0.5f) + 0.8f
        )
        assertTrue(
            Ecology32.v28ElevAdjust(meadow, 0.3f) >
                Ecology32.v28ElevAdjust(meadow, 0.9f)
        )
        assertTrue(Ecology32.isLowland(Survival.Biome.RAINFOREST))
        assertTrue(Ecology32.isHighland(Survival.Biome.MEADOW))
        // Sampling: snow+glacier share down, high
        // flower/rainforest down, same seeds.
        var land = 0
        var snowOld = 0
        var snowNew = 0
        var highLowOld = 0
        var highLowNew = 0
        var incompatible = 0
        for (seed in longArrayOf(
            560560L, 12345L, 777L, 20261215L,
            31415926L, 42L
        )) {
            val old = World(
                seed, generatorVersion = 27,
                exaggerated = true
            )
            val fresh = World(
                seed, generatorVersion = 28,
                exaggerated = true
            )
            var prev: Survival.Biome? = null
            for (gz in 0 until 192) {
                // Adjacency means the immediate left
                // sampled cell: row wraps and sea
                // skips are not neighbours.
                prev = null
                for (gx in 0 until 192) {
                    val x = gx * 32 - 2560
                    val z = gz * 32 - 2560
                    val h = fresh.terrainHeight(x, z)
                    if (h < fresh.seaLevel) {
                        prev = null
                        continue
                    }
                    land++
                    val bo = old.displayBiomeAt(x, z)
                    val bn = fresh.displayBiomeAt(x, z)
                    if (bo == Survival.Biome.SNOW ||
                        bo == Survival.Biome.GLACIER
                    ) {
                        snowOld++
                    }
                    if (bn == Survival.Biome.SNOW ||
                        bn == Survival.Biome.GLACIER
                    ) {
                        snowNew++
                    }
                    if (h >= fresh.seaLevel + 55) {
                        if (bo == Survival.Biome.FLOWER_PLAINS ||
                            bo == Survival.Biome.RAINFOREST
                        ) {
                            highLowOld++
                        }
                        if (bn == Survival.Biome.FLOWER_PLAINS ||
                            bn == Survival.Biome.RAINFOREST
                        ) {
                            highLowNew++
                        }
                    }
                    if (prev != null &&
                        Ecology32.INCOMPATIBLE.any {
                            (it.first == prev &&
                                it.second == bn) ||
                                (it.second == prev &&
                                    it.first == bn)
                        }
                    ) {
                        incompatible++
                    }
                    prev = bn
                }
            }
        }
        println(
            "V560 land=$land snow $snowOld->$snowNew " +
                "highLow $highLowOld->$highLowNew " +
                "incompat=$incompatible"
        )
        assertTrue(land > 5000)
        assertTrue(
            "snow $snowOld->$snowNew", snowNew < snowOld
        )
        assertTrue(
            "highLow $highLowOld->$highLowNew",
            highLowNew < highLowOld
        )
        assertEquals(0, incompatible)
    }

    @Test
    fun mapSpanBuildingsMansionHighlight() {
        assertTrue(
            MapView.spanBlocks(1080, MapView.MIN_SCALE) >=
                190000
        )
        assertEquals(200000f, MapView.MAX_SPAN_BLOCKS, 0f)
        assertTrue(MapMarkers.buildingsVisible(30000f))
        assertFalse(MapMarkers.buildingsVisible(30001f))
        // Far, unexplored mansion still shows.
        assertTrue(
            MapMarkers.mansionVisible(
                true, 28, false, 25000.0, false
            )
        )
        assertFalse(
            MapMarkers.mansionVisible(
                false, 28, false, 10.0, true
            )
        )
        // Finer cells + legend sampling.
        assertTrue(MapView.cellBlocks(0.55f) <= 8)
        assertEquals(72, MapLegend.SAMPLE_COLS)
        assertEquals(48, MapLegend.SAMPLE_ROWS)
        // Highlight hit: display or parent.
        assertTrue(
            MapHighlight.matches(
                Survival.Biome.FLOWER_PLAINS,
                Survival.Biome.MEADOW,
                Survival.Biome.FLOWER_PLAINS
            )
        )
        assertTrue(
            MapHighlight.matches(
                Survival.Biome.FLOWER_PLAINS,
                Survival.Biome.MEADOW,
                Survival.Biome.MEADOW
            )
        )
        assertFalse(
            MapHighlight.matches(
                Survival.Biome.FLOWER_PLAINS,
                Survival.Biome.MEADOW,
                Survival.Biome.SNOW
            )
        )
        val map = src("MapView.kt")
        assertFalse(map.contains("maybeScanMarkers"))
        // v6.4.0: overlay mask replaces baked
        // highlight; display-or-parent rule lives in
        // MapEngine.highlightMask (V640Test guards it).
        assertTrue(map.contains("highlightBitmap")) // overlay v6.85.0
        assertTrue(
            src("MapEngine.kt").contains("fun highlightMask(")
        )
        // v6.139.0: bounded stride sampling is the
        // fix for villages vanishing zoomed out;
        // the old span cap must stay gone.
        assertTrue(map.contains("fun scanStride("))
        assertFalse(map.contains("span <= 8000f"))
        // Contrast pushes channels apart.
        val raw = 0xFFF082B4.toInt()
        val boosted = Ecology32.contrast(raw)
        fun spread(c: Int): Int {
            val v = listOf(
                (c shr 16) and 0xFF,
                (c shr 8) and 0xFF, c and 0xFF
            )
            return v.max() - v.min()
        }
        assertTrue(spread(boosted) > spread(raw))
    }

    @Test
    fun mapColourIsActualSurface() {
        val w = World(
            560560L, generatorVersion = 28,
            exaggerated = true
        )
        // High above the snow line a flower label
        // must paint snow, not solid pink.
        val high = w.mapSurfaceColor(
            0, 0, w.seaLevel + 220,
            Survival.Biome.FLOWER_PLAINS
        )
        val snow = Ecology32.mapColor(Survival.Biome.SNOW)
        assertEquals(snow, high)
        // Low ground keeps the biome colour.
        val low = w.mapSurfaceColor(
            0, 0, w.seaLevel + 2,
            Survival.Biome.FLOWER_PLAINS
        )
        assertEquals(
            Ecology32.mapColor(Survival.Biome.FLOWER_PLAINS),
            low
        )
        // Region name agrees: high lowland = plateau.
        assertEquals(
            "高原",
            RegionLabel.name(
                Survival.Biome.FLOWER_PLAINS,
                World.SEA + 80, World.SEA
            )
        )
        assertTrue(src("Renderer.kt").contains("mapSurfaceColor"))
        // v6.4.0: minimap + big map share the engine
        // sampler, which reads the actual surface.
        assertTrue(src("HudView.kt").contains("MapEngine.colorAt("))
        assertTrue(src("MapEngine.kt").contains("mapSurfaceColor"))
    }

    @Test
    fun frameSliceTightenedCountsKept() {
        assertTrue(ChunkPipeline.BUDGET_FULL.sliceMs < 2.0f)
        assertTrue(
            ChunkPipeline.BUDGET_FULL.sliceMs >
                ChunkPipeline.BUDGET_MEDIUM.sliceMs
        )
        assertTrue(
            ChunkPipeline.BUDGET_MEDIUM.sliceMs >
                ChunkPipeline.BUDGET_LOW.sliceMs
        )
        assertTrue(
            ChunkPipeline.BUDGET_LOW.sliceMs >
                ChunkPipeline.BUDGET_MIN.sliceMs
        )
        assertTrue(ChunkPipeline.BUDGET_MIN.sliceMs > 0f)
        // Radius tiers keep the same slice (p95),
        // only count ceilings rise.
        for (fps in listOf(144f, 100f, 60f, 30f)) {
            assertEquals(
                ChunkPipeline.budgetFor(fps, 144).sliceMs,
                ChunkPipeline.budgetForRadius(fps, 144, 32)
                    .sliceMs,
                0f
            )
        }
    }

    @Test
    fun chunkDeterministicAndEcologyPresent() {
        val a = World(560560L, generatorVersion = 28)
        val b = World(560560L, generatorVersion = 28)
        val spawn = a.spawnBlock()
        val cx = a.chunkXOf(spawn[0])
        val cz = a.chunkZOf(spawn[2])
        var logs = 0
        var plants = 0
        for (dz in -2..2) for (dx in -2..2) {
            a.ensureChunk(cx + dx, cz + dz)
            b.ensureChunk(cx + dx, cz + dz)
        }
        for (dz in -2..2) for (dx in -2..2) {
            for (lx in 0 until 16 step 2) {
                for (lz in 0 until 16 step 2) {
                    val x = (cx + dx) * 16 + lx
                    val z = (cz + dz) * 16 + lz
                    val h = a.terrainHeight(x, z)
                    for (y in h - 1..h + 12) {
                        if (y !in 0 until World.HEIGHT) continue
                        val block = a.get(x, y, z)
                        assertEquals(block, b.get(x, y, z))
                        if (block == Blocks.LOG) logs++
                        if (Blocks.isGroundCover(block) ||
                            block == Blocks.STUMP
                        ) {
                            plants++
                        }
                    }
                }
            }
        }
        println("V560 spawn logs=$logs plants=$plants")
        assertTrue(logs > 0)
        assertTrue(plants > 0)
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 65")
        )
        assertTrue(
            src("SaveStore.kt").contains("coerceIn(1, 65)")
        )
        assertTrue(src("Lan.kt").contains("coerceIn(1, 65)"))
        assertEquals(
            27,
            SaveStore.decodeMeta("generatorVersion=27\n")
                .generatorVersion
        )
        assertEquals(
65,
            SaveStore.decodeMeta("generatorVersion=99\n")
                .generatorVersion
        )
    }

    @Test
    fun hotChunkInstantTreatment() {
        // Hot definition: near any direction, or
        // ahead within five rings; behind/side far
        // work stays normal.
        assertTrue(ChunkPipeline.isHot(2, -1f))
        assertTrue(ChunkPipeline.isHot(5, 0.25f))
        assertTrue(ChunkPipeline.isHot(4, 1f))
        assertFalse(ChunkPipeline.isHot(5, 0.24f))
        assertFalse(ChunkPipeline.isHot(6, 1f))
        assertFalse(ChunkPipeline.isHot(4, -1f))
        // No neighbour wait, no coalesce delay.
        assertFalse(
            ChunkPipeline.meshShouldWait(
                4, false, 0, 0xF, -1L, hot = true
            )
        )
        assertTrue(
            ChunkPipeline.meshShouldWait(
                4, false, 0, 0xF, -1L, hot = false
            )
        )
        assertEquals(
            0L,
            ChunkPipeline.neighbourRemeshDue(
                1000L, 4, hot = true
            )
        )
        // Bounded backpressure headroom only.
        val cap = ChunkPipeline.pendingMeshCap(9)
        assertFalse(
            ChunkPipeline.canSubmitMesh(cap, 0, false, 9)
        )
        assertTrue(
            ChunkPipeline.canSubmitMesh(
                cap, 0, false, 9, hot = true
            )
        )
        assertFalse(
            ChunkPipeline.canSubmitMesh(
                cap + ChunkPipeline.HOT_PENDING_EXTRA,
                0, false, 9, hot = true
            )
        )
        // Queue band with urgent/near, edits first.
        assertEquals(
            4, ChunkPipeline.priority(4, false, 1f)
        )
        assertTrue(
            ChunkPipeline.priority(1, true, 0f) <
                ChunkPipeline.priority(5, false, 1f)
        )
        assertTrue(
            ChunkPipeline.priority(5, false, 1f) <
                ChunkPipeline.priority(3, false, -1f)
        )
        // Upload order: urgent, hot, normal.
        assertTrue(
            ChunkPipeline.pendingOrderKey(true, 5) <
                ChunkPipeline.pendingOrderKey(
                    false, 5, hot = true
                )
        )
        assertTrue(
            ChunkPipeline.pendingOrderKey(
                false, 5, hot = true
            ) <
                ChunkPipeline.pendingOrderKey(false, 0)
        )
        // Gate reserve: normal work cannot take the
        // reserved slots, hot work can.
        val gate = ChunkTaskGate(
            4, ChunkPipeline.HOT_GATE_RESERVE
        )
        assertTrue(gate.tryAcquire(1L, 0L))
        assertTrue(gate.tryAcquire(2L, 0L))
        assertFalse(gate.tryAcquire(3L, 0L))
        assertTrue(gate.tryAcquire(3L, 0L, hotSlot = true))
        assertTrue(gate.tryAcquire(4L, 0L, hotSlot = true))
        assertFalse(gate.tryAcquire(5L, 0L, hotSlot = true))
        // Heading swing threshold.
        assertTrue(ChunkPipeline.headingSwung(0.69f))
        assertFalse(ChunkPipeline.headingSwung(0.7f))
        assertFalse(ChunkPipeline.headingSwung(1f))
        // Exemptions stay bounded.
        assertTrue(ChunkPipeline.HOT_EXTRA_SUBMITS in 1..8)
        assertTrue(ChunkPipeline.HOT_EXTRA_INSTALLS in 1..6)
        assertTrue(
            ChunkPipeline.HOT_UPLOAD_EXTRA_FLOATS in
                1..262144
        )
        // Wiring: hot paths reach every gate.
        val renderer = src("Renderer.kt")
        for (pin in listOf(
            "fun hotAt(",
            "headingSwungNow",
            "genScratch",
            "hotSlot = candHot",
            "hotSlot = hot",
            "HOT_UPLOAD_EXTRA_FLOATS",
            "cntHotSub",
            "cntHotUp",
            "hotSub="
        )) {
            assertTrue(pin, renderer.contains(pin))
        }
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 658"))
        assertTrue(gradle.contains("versionName = \"6.507.0\""))
    }
}
